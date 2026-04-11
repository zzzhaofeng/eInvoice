package com.zhaofeng.einvoice.core.parser;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.apache.commons.lang3.StringUtils;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import com.zhaofeng.einvoice.core.model.InvoiceParseException;
import com.zhaofeng.einvoice.core.parser.layout.LayoutSnapshot;
import com.zhaofeng.einvoice.core.support.TextNormalizationSupport;

/**
 * OFD 版式快照提取器。
 * 负责从 OFD 页面 XML 中抽取文本对象、图形/图像区域、页尺寸、二维码候选区和续页标记。
 */
final class OfdTextLayoutExtractor {

    private static final float LINE_MERGE_TOLERANCE = 3.0f;
    private static final float QR_CANDIDATE_MIN_SIZE = 20.0f;
    private static final Pattern PAGE_INDEX_PATTERN = Pattern.compile("(?i)(?:^|[/\\\\])Page_(\\d+)(?:[/\\\\])Content\\.xml$");
    private static final Pattern PAGE_MARKER_PATTERN = Pattern.compile(
            "\\u5171\\s*(?<total>\\d+)\\s*\\u9875\\s*.*?\\u7b2c\\s*(?<current>\\d+)\\s*\\u9875");
    private static final ThreadLocal<DocumentBuilder> DOCUMENT_BUILDERS = ThreadLocal.withInitial(
            OfdTextLayoutExtractor::createSecureDocumentBuilder);

    List<PdfPageLayoutExtractor.PageSnapshot> extract(byte[] ofdBytes) {
        return LayoutSnapshotAdapters.toPageSnapshots(extractLayoutSnapshot(ofdBytes));
    }

    // 主入口：把 OFD 页面 XML 转成共享 LayoutSnapshot，供 OFD 版式主链直接消费。
    LayoutSnapshot extractLayoutSnapshot(byte[] ofdBytes) {
        return extractLayoutSnapshot(OfdArchive.read(ofdBytes).layoutXmlEntries);
    }

    LayoutSnapshot extractLayoutSnapshot(List<OfdArchive.EntryPayload> xmlEntries) {
        List<ZipEntryPayload> entries = xmlEntries.stream()
                .map(entry -> new ZipEntryPayload(entry.name, entry.payload))
                .toList();
        List<ZipEntryPayload> pageEntries = entries.stream()
                .filter(entry -> isPageContentEntry(entry.name))
                .sorted(Comparator.comparingInt(entry -> resolvePageIndex(entry.name)))
                .toList();
        if (pageEntries.isEmpty()) {
            pageEntries = entries;
        }
        if (pageEntries.isEmpty()) {
            throw new InvoiceParseException("OFD 文件中未找到可解析的版式 XML");
        }

        LayoutSnapshot snapshot = new LayoutSnapshot();
        for (int index = 0; index < pageEntries.size(); index++) {
            snapshot.pages.add(parsePage(pageEntries.get(index), index + 1));
        }

        boolean hasVisibleText = snapshot.pages.stream().anyMatch(page -> StringUtils.isNotBlank(page.text));
        if (!hasVisibleText) {
            throw new InvoiceParseException("OFD 文件中未提取到可解析文本");
        }

        boolean hasStructuredGraphics = snapshot.pages.stream().anyMatch(page -> !page.graphicRegions.isEmpty());
        if (hasStructuredGraphics) {
            snapshot.evidenceFlags.add("layout-ofd-structured");
        } else {
            snapshot.degradedReasons.add("未命中 OFD 图像或图形对象，当前按 TextObject 文本对象执行退化布局解析");
            snapshot.evidenceFlags.add("layout-ofd-textobject");
        }

        boolean hasQrCandidates = snapshot.pages.stream().anyMatch(page -> !page.qrCandidates.isEmpty());
        if (hasQrCandidates) {
            snapshot.evidenceFlags.add("layout-ofd-qr-candidate");
        }

        boolean hasPageMarker = snapshot.pages.stream().anyMatch(page -> page.pageMarker != null);
        if (hasPageMarker) {
            snapshot.evidenceFlags.add("layout-ofd-page-marker");
        }
        return snapshot;
    }

    // 单页解析同时提文本块和图形区块，后续由共享解释器决定走锚点、行区域还是表格区域。
    private LayoutSnapshot.Page parsePage(ZipEntryPayload entry, int pageNumber) {
        Document document = parseXml(entry.payload);
        List<TextBlock> textBlocks = new ArrayList<>();
        List<LayoutSnapshot.ImageRegion> graphicRegions = new ArrayList<>();
        int[] objectOrder = new int[] {0};
        collectTextBlocks(document.getDocumentElement(), textBlocks, objectOrder);
        collectGraphicRegions(document.getDocumentElement(), graphicRegions, objectOrder);

        if (textBlocks.isEmpty()) {
            String fallbackText = collapseSpaces(document.getDocumentElement().getTextContent());
            if (StringUtils.isBlank(fallbackText)) {
                LayoutSnapshot.Page page = new LayoutSnapshot.Page();
                page.pageNumber = pageNumber;
                page.rotation = 0;
                page.text = "";
                page.lines = List.of();
                page.images = List.of();
                page.graphicRegions = List.copyOf(graphicRegions);
                return page;
            }
            textBlocks.add(new TextBlock(fallbackText, 0.0f, 0.0f, fallbackText.length() * 10.0f, 10.0f, objectOrder[0]++));
        }

        List<LayoutSnapshot.Token> tokens = textBlocks.stream()
                .filter(block -> StringUtils.isNotBlank(block.text))
                .sorted(Comparator.comparingDouble((TextBlock block) -> block.y)
                        .thenComparingDouble(block -> block.x))
                .map(block -> {
                    LayoutSnapshot.Token token = new LayoutSnapshot.Token();
                    token.text = block.text;
                    token.x = block.x;
                    token.y = block.y;
                    token.width = block.width;
                    token.height = block.height;
                    token.orderIndex = block.orderIndex;
                    return token;
                })
                .toList();
        List<LayoutSnapshot.Line> lines = buildLines(tokens);
        String text = lines.stream()
                .map(line -> line.text)
                .filter(StringUtils::isNotBlank)
                .reduce((left, right) -> left + "\n" + right)
                .orElse("");

        LayoutSnapshot.Page page = new LayoutSnapshot.Page();
        page.pageNumber = pageNumber;
        page.rotation = 0;
        page.text = text;
        page.lines = lines;
        float[] physicalBox = parsePhysicalBox(document);
        page.width = physicalBox == null ? resolvePageWidth(tokens, graphicRegions) : physicalBox[2];
        page.height = physicalBox == null ? resolvePageHeight(tokens, graphicRegions) : physicalBox[3];
        page.images = graphicRegions.stream()
                .filter(region -> StringUtils.startsWith(region.kind, "ofd-image")
                        || StringUtils.startsWith(region.kind, "ofd-path"))
                .toList();
        page.graphicRegions = List.copyOf(graphicRegions);
        page.qrCandidates = detectQrCandidates(graphicRegions);
        page.pageMarker = resolvePageMarker(lines);
        return page;
    }

    private Float resolvePageWidth(List<LayoutSnapshot.Token> tokens, List<LayoutSnapshot.ImageRegion> imageRegions) {
        float tokenWidth = tokens.stream()
                .map(token -> token.x + token.width)
                .max(Float::compare)
                .orElse(0.0f);
        float imageWidth = imageRegions.stream()
                .map(region -> region.x + region.width)
                .max(Float::compare)
                .orElse(0.0f);
        return Math.max(tokenWidth, imageWidth);
    }

    private Float resolvePageHeight(List<LayoutSnapshot.Token> tokens, List<LayoutSnapshot.ImageRegion> imageRegions) {
        float tokenHeight = tokens.stream()
                .map(token -> token.y + token.height)
                .max(Float::compare)
                .orElse(0.0f);
        float imageHeight = imageRegions.stream()
                .map(region -> region.y + region.height)
                .max(Float::compare)
                .orElse(0.0f);
        return Math.max(tokenHeight, imageHeight);
    }

    private Document parseXml(byte[] payload) {
        try {
            return documentBuilder().parse(new ByteArrayInputStream(payload));
        } catch (Exception ex) {
            throw new InvoiceParseException("解析 OFD 版式 XML 失败", ex);
        }
    }

    private DocumentBuilder documentBuilder() {
        try {
            DocumentBuilder builder = DOCUMENT_BUILDERS.get();
            builder.reset();
            return builder;
        } catch (UnsupportedOperationException ex) {
            DOCUMENT_BUILDERS.remove();
            return DOCUMENT_BUILDERS.get();
        }
    }

    private static DocumentBuilder createSecureDocumentBuilder() {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(false);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            return factory.newDocumentBuilder();
        } catch (Exception ex) {
            throw new IllegalStateException("创建 OFD XML 解析器失败", ex);
        }
    }

    private void collectTextBlocks(Node node, List<TextBlock> textBlocks, int[] objectOrder) {
        if (node == null) {
            return;
        }
        if (node instanceof Element element && isTextObjectElement(element)) {
            TextBlock block = toTextBlock(element, objectOrder[0]++);
            if (block != null) {
                textBlocks.add(block);
            }
            return;
        }

        NodeList children = node.getChildNodes();
        for (int index = 0; index < children.getLength(); index++) {
            collectTextBlocks(children.item(index), textBlocks, objectOrder);
        }
    }

    private void collectGraphicRegions(Node node, List<LayoutSnapshot.ImageRegion> imageRegions, int[] objectOrder) {
        if (node == null) {
            return;
        }
        if (node instanceof Element element) {
            if (isImageObjectElement(element)) {
                appendGraphicRegion(imageRegions, element, "ofd-image", objectOrder[0]++);
                return;
            }
            if (isPathObjectElement(element)) {
                appendGraphicRegion(imageRegions, element, resolvePathKind(element), objectOrder[0]++);
                return;
            }
        }

        NodeList children = node.getChildNodes();
        for (int index = 0; index < children.getLength(); index++) {
            collectGraphicRegions(children.item(index), imageRegions, objectOrder);
        }
    }

    private void appendGraphicRegion(List<LayoutSnapshot.ImageRegion> imageRegions, Element element, String kind, int orderIndex) {
        float[] boundary = parseBoundary(element.getAttribute("Boundary"));
        if (boundary[2] <= 0.0f || boundary[3] <= 0.0f) {
            return;
        }

        LayoutSnapshot.ImageRegion imageRegion = new LayoutSnapshot.ImageRegion();
        imageRegion.x = boundary[0];
        imageRegion.y = boundary[1];
        imageRegion.width = boundary[2];
        imageRegion.height = boundary[3];
        imageRegion.kind = kind;
        imageRegion.objectId = StringUtils.trimToNull(element.getAttribute("ID"));
        imageRegion.orderIndex = orderIndex;
        imageRegions.add(imageRegion);
    }

    private List<LayoutSnapshot.ImageRegion> detectQrCandidates(List<LayoutSnapshot.ImageRegion> imageRegions) {
        if (imageRegions == null || imageRegions.isEmpty()) {
            return List.of();
        }
        return imageRegions.stream()
                .filter(region -> region.width >= QR_CANDIDATE_MIN_SIZE && region.height >= QR_CANDIDATE_MIN_SIZE)
                .filter(region -> {
                    float ratio = region.aspectRatio();
                    return ratio >= 0.75f && ratio <= 1.35f;
                })
                .sorted(Comparator.comparing(LayoutSnapshot.ImageRegion::area).reversed())
                .limit(3)
                .map(this::copyAsQrCandidate)
                .toList();
    }

    private LayoutSnapshot.ImageRegion copyAsQrCandidate(LayoutSnapshot.ImageRegion region) {
        LayoutSnapshot.ImageRegion candidate = new LayoutSnapshot.ImageRegion();
        candidate.x = region.x;
        candidate.y = region.y;
        candidate.width = region.width;
        candidate.height = region.height;
        candidate.kind = "ofd-qr-candidate";
        candidate.objectId = region.objectId;
        candidate.orderIndex = region.orderIndex;
        return candidate;
    }

    private TextBlock toTextBlock(Element element, int orderIndex) {
        float[] boundary = parseBoundary(element.getAttribute("Boundary"));
        String text = extractTextObjectText(element);
        if (StringUtils.isBlank(text)) {
            return null;
        }
        return new TextBlock(text, boundary[0], boundary[1], boundary[2], boundary[3], orderIndex);
    }

    private String extractTextObjectText(Element element) {
        List<String> pieces = new ArrayList<>();
        collectTextCodeTexts(element, pieces);
        if (pieces.isEmpty()) {
            return collapseSpaces(element.getTextContent());
        }
        return collapseSpaces(String.join("", pieces));
    }

    private void collectTextCodeTexts(Node node, List<String> pieces) {
        if (node == null) {
            return;
        }
        if (node instanceof Element element && isTextCodeElement(element)) {
            String text = collapseSpaces(element.getTextContent());
            if (StringUtils.isNotBlank(text)) {
                pieces.add(text);
            }
            return;
        }

        NodeList children = node.getChildNodes();
        for (int index = 0; index < children.getLength(); index++) {
            collectTextCodeTexts(children.item(index), pieces);
        }
    }

    private List<LayoutSnapshot.Line> buildLines(List<LayoutSnapshot.Token> tokens) {
        if (tokens.isEmpty()) {
            return List.of();
        }

        List<LayoutSnapshot.Token> sortedTokens = new ArrayList<>(tokens);
        sortedTokens.sort(Comparator.comparingDouble((LayoutSnapshot.Token token) -> token.y)
                .thenComparingDouble(token -> token.x));

        List<LayoutSnapshot.Line> lines = new ArrayList<>();
        List<LayoutSnapshot.Token> currentLineTokens = new ArrayList<>();
        float currentY = sortedTokens.get(0).y;
        for (LayoutSnapshot.Token token : sortedTokens) {
            if (!currentLineTokens.isEmpty() && Math.abs(token.y - currentY) > LINE_MERGE_TOLERANCE) {
                lines.add(toPositionedLine(currentLineTokens));
                currentLineTokens = new ArrayList<>();
                currentY = token.y;
            }
            currentLineTokens.add(token);
            currentY = ((currentY * (currentLineTokens.size() - 1)) + token.y) / currentLineTokens.size();
        }
        if (!currentLineTokens.isEmpty()) {
            lines.add(toPositionedLine(currentLineTokens));
        }
        return lines;
    }

    private LayoutSnapshot.Line toPositionedLine(List<LayoutSnapshot.Token> tokens) {
        List<LayoutSnapshot.Token> sortedTokens = new ArrayList<>(tokens);
        sortedTokens.sort(Comparator.comparingDouble((LayoutSnapshot.Token token) -> token.x));

        float minX = Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxRight = 0.0f;
        float maxBottom = 0.0f;
        float previousRight = Float.NaN;
        StringBuilder textBuilder = new StringBuilder();
        for (LayoutSnapshot.Token token : sortedTokens) {
            minX = Math.min(minX, token.x);
            minY = Math.min(minY, token.y);
            maxRight = Math.max(maxRight, token.x + token.width);
            maxBottom = Math.max(maxBottom, token.y + token.height);
            if (textBuilder.length() > 0 && (!Float.isFinite(previousRight) || token.x - previousRight > 1.0f)) {
                textBuilder.append(' ');
            }
            textBuilder.append(token.text);
            previousRight = token.x + token.width;
        }

        LayoutSnapshot.Line line = new LayoutSnapshot.Line();
        line.text = collapseSpaces(textBuilder.toString());
        line.x = minX;
        line.y = minY;
        line.width = maxRight - minX;
        line.height = maxBottom - minY;
        line.orderIndex = sortedTokens.stream()
                .map(token -> token.orderIndex)
                .filter(Objects::nonNull)
                .min(Integer::compareTo)
                .orElse(null);
        line.tokens = List.copyOf(sortedTokens);
        return line;
    }

    private String resolvePathKind(Element element) {
        float[] boundary = parseBoundary(element.getAttribute("Boundary"));
        if (boundary[2] <= 2.0f || boundary[3] <= 2.0f) {
            return "ofd-line";
        }
        return "ofd-path";
    }

    private LayoutSnapshot.PageMarker resolvePageMarker(List<LayoutSnapshot.Line> lines) {
        if (lines == null || lines.isEmpty()) {
            return null;
        }
        for (LayoutSnapshot.Line line : lines) {
            Matcher matcher = PAGE_MARKER_PATTERN.matcher(StringUtils.defaultString(line.text));
            if (!matcher.find()) {
                continue;
            }
            LayoutSnapshot.PageMarker marker = new LayoutSnapshot.PageMarker();
            marker.rawText = line.text;
            marker.declaredTotalPages = Integer.parseInt(matcher.group("total"));
            marker.declaredPageNumber = Integer.parseInt(matcher.group("current"));
            marker.continuationPage = marker.declaredPageNumber > 1;
            return marker;
        }
        return null;
    }

    private boolean isPageContentEntry(String entryName) {
        String normalized = normalizeEntryName(entryName).toLowerCase(Locale.ROOT);
        return normalized.contains("/pages/") && normalized.endsWith("/content.xml");
    }

    private int resolvePageIndex(String entryName) {
        Matcher matcher = PAGE_INDEX_PATTERN.matcher(normalizeEntryName(entryName));
        if (matcher.find()) {
            return Integer.parseInt(matcher.group(1));
        }
        return Integer.MAX_VALUE;
    }

    private boolean isTextObjectElement(Element element) {
        return elementName(element).endsWith("TextObject");
    }

    private boolean isImageObjectElement(Element element) {
        return elementName(element).endsWith("ImageObject");
    }

    private boolean isPathObjectElement(Element element) {
        return elementName(element).endsWith("PathObject");
    }

    private boolean isTextCodeElement(Element element) {
        return elementName(element).endsWith("TextCode");
    }

    private String elementName(Element element) {
        String localName = element.getLocalName();
        if (StringUtils.isNotBlank(localName)) {
            return localName;
        }
        return element.getTagName();
    }

    private float[] parseBoundary(String boundaryText) {
        String normalized = collapseSpaces(boundaryText);
        if (StringUtils.isBlank(normalized)) {
            return new float[] {0.0f, 0.0f, 0.0f, 0.0f};
        }
        String[] parts = normalized.split(" ");
        if (parts.length < 4) {
            return new float[] {0.0f, 0.0f, 0.0f, 0.0f};
        }
        return new float[] {
                parseFloat(parts[0]),
                parseFloat(parts[1]),
                Math.max(parseFloat(parts[2]), 1.0f),
                Math.max(parseFloat(parts[3]), 1.0f)
        };
    }

    private float[] parsePhysicalBox(Document document) {
        if (document == null) {
            return null;
        }
        Element root = document.getDocumentElement();
        if (root == null) {
            return null;
        }
        Element physicalBox = findFirstElementBySuffix(root, "PhysicalBox");
        if (physicalBox == null) {
            return null;
        }
        float[] boundary = parseBoundary(physicalBox.getTextContent());
        return boundary[2] <= 0.0f || boundary[3] <= 0.0f ? null : boundary;
    }

    private Element findFirstElementBySuffix(Node node, String suffix) {
        if (node == null) {
            return null;
        }
        if (node instanceof Element element && elementName(element).endsWith(suffix)) {
            return element;
        }

        NodeList children = node.getChildNodes();
        for (int index = 0; index < children.getLength(); index++) {
            Element found = findFirstElementBySuffix(children.item(index), suffix);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private float parseFloat(String rawValue) {
        try {
            return Float.parseFloat(rawValue);
        } catch (NumberFormatException ex) {
            return 0.0f;
        }
    }

    private String normalizeEntryName(String entryName) {
        return StringUtils.defaultString(entryName).replace('\\', '/');
    }

    private String collapseSpaces(String value) {
        return TextNormalizationSupport.collapseWhitespace(value);
    }

    private record ZipEntryPayload(String name, byte[] payload) {
    }

    private record TextBlock(String text, float x, float y, float width, float height, int orderIndex) {
    }
}
