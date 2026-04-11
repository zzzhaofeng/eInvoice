package com.zhaofeng.einvoice.core.parser.layout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Predicate;

import org.apache.commons.lang3.StringUtils;

import com.zhaofeng.einvoice.core.spec.SpecAssetModels;
import com.zhaofeng.einvoice.core.support.TextNormalizationSupport;

/**
 * 共享布局解释器。
 * 把 LayoutSnapshot 中的页面、行、token 和跨页标记解释成锚点、行区域、表格区域三种统一结果。
 */
public final class LayoutInterpreter {

    // 同一份快照在一次解析内会被重复读取很多次，这里缓存排序结果与锚点去重索引。
    private final Map<LayoutSnapshot, SnapshotIndex> snapshotIndexes = Collections.synchronizedMap(new WeakHashMap<>());
    private final Map<String, ProfileIndex> profileIndexes = Collections.synchronizedMap(new LinkedHashMap<>());

    public AnchorValueResult extractAnchorValue(LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile,
            String anchorId) {
        SnapshotIndex snapshotIndex = snapshotIndex(layoutSnapshot);
        ProfileIndex profileIndex = profileIndex(profile);
        AnchorRuntime anchor = profileIndex.findAnchor(anchorId);
        if (anchor == null) {
            return AnchorValueResult.empty(anchorId);
        }

        for (LayoutSnapshot.Page page : snapshotIndex.orderedPages()) {
            for (LayoutSnapshot.Line line : snapshotIndex.orderedLines(page)) {
                if (!matchesAnchor(line.text, anchor)) {
                    continue;
                }
                recordAnchorMatch(layoutSnapshot, snapshotIndex, page, line, anchor.definition);
                AnchorValueResult result = new AnchorValueResult(anchorId);
                result.matched = true;
                result.pageNumber = page.pageNumber;
                result.lineText = collapseSpaces(line.text);
                result.value = extractValueAfterAnchor(line.text, anchor.definition.text);
                return result;
            }
        }
        return AnchorValueResult.empty(anchorId);
    }

    public LineRegionResult extractLineRegion(LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile,
            String regionId) {
        SnapshotIndex snapshotIndex = snapshotIndex(layoutSnapshot);
        ProfileIndex profileIndex = profileIndex(profile);
        SpecAssetModels.RegionDefinition region = profileIndex.findRegion(regionId);
        if (region == null) {
            return LineRegionResult.empty(regionId);
        }

        List<AnchorRuntime> pageAnchors = profileIndex.findAnchors(region.pageAnchorIds);
        List<AnchorRuntime> headerAnchors = region.startAnchorIds.isEmpty()
                ? pageAnchors
                : profileIndex.findAnchors(region.startAnchorIds);
        List<AnchorRuntime> footerAnchors = profileIndex.findAnchors(region.endAnchorIds);

        LineRegionResult result = new LineRegionResult(regionId);
        boolean regionOpen = false;
        for (LayoutSnapshot.Page page : snapshotIndex.orderedPages()) {
            boolean continuationPage = regionOpen && isContinuationPage(page);
            boolean matchesConfiguredPage = matchesPage(layoutSnapshot, snapshotIndex, page, pageAnchors);
            LayoutSnapshot.Line headerLine = matchesConfiguredPage
                    ? findMatchingLine(layoutSnapshot, snapshotIndex, page, headerAnchors)
                    : null;
            if (headerLine == null && !continuationPage) {
                regionOpen = false;
                continue;
            }

            result.matched = true;
            regionOpen = true;
            boolean afterHeader = continuationPage && headerLine == null;
            for (LayoutSnapshot.Line line : snapshotIndex.orderedLines(page)) {
                if (isPageMarkerLine(page, line)) {
                    continue;
                }
                if (!afterHeader) {
                    afterHeader = line == headerLine;
                    continue;
                }
                if (matchesAnyAnchor(layoutSnapshot, snapshotIndex, page, line, footerAnchors)) {
                    regionOpen = false;
                    break;
                }
                if (matchesAnyAnchor(layoutSnapshot, snapshotIndex, page, line, headerAnchors)) {
                    continue;
                }
                RegionLine regionLine = toRegionLine(page.pageNumber, line);
                if (regionLine != null) {
                    result.lines.add(regionLine);
                }
            }
        }
        return result;
    }

    public TableRegionResult extractTableRegion(LayoutSnapshot layoutSnapshot,
            SpecAssetModels.PdfLayoutProfileDefinition profile,
            String regionId) {
        SnapshotIndex snapshotIndex = snapshotIndex(layoutSnapshot);
        ProfileIndex profileIndex = profileIndex(profile);
        SpecAssetModels.RegionDefinition region = profileIndex.findRegion(regionId);
        if (region == null) {
            return TableRegionResult.empty(regionId);
        }

        List<AnchorRuntime> pageAnchors = profileIndex.findAnchors(region.pageAnchorIds);
        List<AnchorRuntime> headerAnchors = region.startAnchorIds.isEmpty()
                ? pageAnchors
                : profileIndex.findAnchors(region.startAnchorIds);
        List<AnchorRuntime> footerAnchors = profileIndex.findAnchors(region.endAnchorIds);

        TableRegionResult result = new TableRegionResult(regionId);
        boolean regionOpen = false;
        ColumnWindow activeColumnWindow = null;
        for (LayoutSnapshot.Page page : snapshotIndex.orderedPages()) {
            boolean continuationPage = regionOpen && activeColumnWindow != null && isContinuationPage(page);
            boolean matchesConfiguredPage = matchesPage(layoutSnapshot, snapshotIndex, page, pageAnchors);
            LayoutSnapshot.Line headerLine = matchesConfiguredPage
                    ? findMatchingLine(layoutSnapshot, snapshotIndex, page, headerAnchors)
                    : null;

            ColumnWindow columnWindow = activeColumnWindow;
            if (headerLine != null) {
                columnWindow = resolveColumnWindow(snapshotIndex, headerLine, region.columns);
            }
            if (columnWindow == null || (headerLine == null && !continuationPage)) {
                regionOpen = false;
                activeColumnWindow = null;
                continue;
            }

            result.matched = true;
            activeColumnWindow = columnWindow;
            regionOpen = true;
            boolean afterHeader = continuationPage && headerLine == null;
            for (LayoutSnapshot.Line line : snapshotIndex.orderedLines(page)) {
                if (isPageMarkerLine(page, line)) {
                    continue;
                }
                if (!afterHeader) {
                    afterHeader = line == headerLine;
                    continue;
                }
                if (matchesAnyAnchor(layoutSnapshot, snapshotIndex, page, line, footerAnchors)) {
                    regionOpen = false;
                    activeColumnWindow = null;
                    break;
                }
                if (matchesAnyAnchor(layoutSnapshot, snapshotIndex, page, line, headerAnchors)) {
                    continue;
                }
                TableRow row = columnWindow.extract(page.pageNumber, line, snapshotIndex);
                if (row != null) {
                    result.rows.add(row);
                }
            }
        }
        return result;
    }

    private boolean matchesPage(LayoutSnapshot layoutSnapshot, SnapshotIndex snapshotIndex, LayoutSnapshot.Page page,
            List<AnchorRuntime> pageAnchors) {
        if (pageAnchors.isEmpty()) {
            return true;
        }
        return findMatchingLine(layoutSnapshot, snapshotIndex, page, pageAnchors) != null;
    }

    private LayoutSnapshot.Line findMatchingLine(LayoutSnapshot layoutSnapshot, SnapshotIndex snapshotIndex,
            LayoutSnapshot.Page page, List<AnchorRuntime> anchors) {
        if (anchors.isEmpty()) {
            return null;
        }
        for (LayoutSnapshot.Line line : snapshotIndex.orderedLines(page)) {
            if (matchesAnyAnchor(layoutSnapshot, snapshotIndex, page, line, anchors)) {
                return line;
            }
        }
        return null;
    }

    private boolean matchesAnyAnchor(LayoutSnapshot layoutSnapshot, SnapshotIndex snapshotIndex,
            LayoutSnapshot.Page page, LayoutSnapshot.Line line, List<AnchorRuntime> anchors) {
        if (anchors.isEmpty()) {
            return false;
        }
        for (AnchorRuntime anchor : anchors) {
            if (matchesAnchor(line.text, anchor)) {
                recordAnchorMatch(layoutSnapshot, snapshotIndex, page, line, anchor.definition);
                return true;
            }
        }
        return false;
    }

    private void recordAnchorMatch(LayoutSnapshot layoutSnapshot, SnapshotIndex snapshotIndex, LayoutSnapshot.Page page,
            LayoutSnapshot.Line line, SpecAssetModels.AnchorDefinition anchor) {
        String matchKey = anchor.id + "|" + page.pageNumber + "|" + Math.round(line.x * 10) + "|" + Math.round(line.y * 10);
        if (!snapshotIndex.anchorMatchKeys.add(matchKey)) {
            return;
        }
        LayoutSnapshot.AnchorMatch anchorMatch = new LayoutSnapshot.AnchorMatch();
        anchorMatch.anchorId = anchor.id;
        anchorMatch.pageNumber = page.pageNumber;
        anchorMatch.text = line.text;
        anchorMatch.x = line.x;
        anchorMatch.y = line.y;
        anchorMatch.width = line.width;
        anchorMatch.height = line.height;
        layoutSnapshot.anchorMatches.add(anchorMatch);
    }

    private boolean matchesAnchor(String line, AnchorRuntime anchor) {
        String compactLine = compactSegment(line);
        if (anchor.prefix) {
            return compactLine.startsWith(anchor.compactText);
        }
        if (anchor.equalsMatch) {
            return compactLine.equals(anchor.compactText);
        }
        return compactLine.contains(anchor.compactText);
    }

    private RegionLine toRegionLine(int pageNumber, LayoutSnapshot.Line line) {
        String text = collapseSpaces(line.text);
        if (StringUtils.isBlank(text)) {
            return null;
        }
        RegionLine regionLine = new RegionLine();
        regionLine.pageNumber = pageNumber;
        regionLine.text = text;
        regionLine.x = line.x;
        regionLine.y = line.y;
        regionLine.width = line.width;
        regionLine.height = line.height;
        return regionLine;
    }

    private ColumnWindow resolveColumnWindow(SnapshotIndex snapshotIndex, LayoutSnapshot.Line headerLine,
            List<SpecAssetModels.RegionColumnDefinition> columns) {
        if (columns == null || columns.isEmpty()) {
            return null;
        }

        List<ColumnBoundary> boundaries = new ArrayList<>();
        Float previousStart = null;
        for (SpecAssetModels.RegionColumnDefinition column : columns) {
            Float start = findColumnStart(snapshotIndex, headerLine, column);
            if (start == null) {
                return null;
            }
            if (previousStart != null && start <= previousStart) {
                return null;
            }
            boundaries.add(new ColumnBoundary(column.id, start));
            previousStart = start;
        }
        return new ColumnWindow(boundaries);
    }

    private Float findColumnStart(SnapshotIndex snapshotIndex, LayoutSnapshot.Line line,
            SpecAssetModels.RegionColumnDefinition column) {
        int occurrence = resolveColumnOccurrence(column);
        List<String> compactKeywords = compactKeywords(column.keywords);
        Float tokenStart = snapshotIndex.orderedTokens(line).stream()
                .filter(token -> matchesAnyKeyword(token.text, compactKeywords))
                .map(token -> token.x)
                .distinct()
                .skip(Math.max(occurrence - 1, 0))
                .findFirst()
                .orElse(null);
        if (tokenStart != null) {
            return tokenStart;
        }
        return findKeywordSequenceStart(snapshotIndex.orderedTokens(line), compactKeywords, occurrence);
    }

    private boolean matchesAnyKeyword(String text, List<String> compactKeywords) {
        String compactText = compactSegment(text);
        return compactKeywords.stream().anyMatch(compactText::contains);
    }

    private int resolveColumnOccurrence(SpecAssetModels.RegionColumnDefinition column) {
        if (column == null || column.attributes == null || column.attributes.isEmpty()) {
            return 1;
        }
        Object occurrence = column.attributes.get("occurrence");
        if (occurrence instanceof Number number && number.intValue() > 0) {
            return number.intValue();
        }
        if (occurrence instanceof String text) {
            try {
                int parsed = Integer.parseInt(text.trim());
                if (parsed > 0) {
                    return parsed;
                }
            } catch (NumberFormatException ignored) {
                return 1;
            }
        }
        return 1;
    }

    private Float findKeywordSequenceStart(List<LayoutSnapshot.Token> orderedTokens, List<String> compactKeywords,
            int occurrence) {
        if (orderedTokens == null || orderedTokens.isEmpty() || compactKeywords == null || compactKeywords.isEmpty()) {
            return null;
        }
        List<Float> matchedStarts = new ArrayList<>();
        for (String compactKeyword : compactKeywords) {
            if (StringUtils.isBlank(compactKeyword)) {
                continue;
            }
            for (int start = 0; start < orderedTokens.size(); start++) {
                StringBuilder builder = new StringBuilder();
                for (int end = start; end < orderedTokens.size(); end++) {
                    builder.append(compactSegment(orderedTokens.get(end).text));
                    String candidate = builder.toString();
                    if (candidate.equals(compactKeyword)) {
                        matchedStarts.add(orderedTokens.get(start).x);
                        break;
                    }
                    if (!compactKeyword.startsWith(candidate)) {
                        break;
                    }
                }
            }
        }
        return matchedStarts.stream()
                .sorted()
                .distinct()
                .skip(Math.max(occurrence - 1, 0))
                .findFirst()
                .orElse(null);
    }

    private String extractValueAfterAnchor(String lineText, String anchorText) {
        String normalizedLine = collapseSpaces(lineText);
        String normalizedAnchorText = collapseSpaces(anchorText);
        if (StringUtils.isBlank(normalizedLine) || StringUtils.isBlank(normalizedAnchorText)) {
            return null;
        }

        if (normalizedLine.startsWith(normalizedAnchorText)) {
            return trimAnchorRemainder(normalizedLine.substring(normalizedAnchorText.length()));
        }

        int normalizedIndex = normalizedLine.indexOf(normalizedAnchorText);
        if (normalizedIndex >= 0) {
            return trimAnchorRemainder(normalizedLine.substring(normalizedIndex + normalizedAnchorText.length()));
        }

        String compactLine = compactSegment(normalizedLine);
        String compactAnchorText = compactSegment(normalizedAnchorText);
        if (compactLine.startsWith(compactAnchorText)) {
            return trimAnchorRemainder(compactLine.substring(compactAnchorText.length()));
        }

        int compactIndex = compactLine.indexOf(compactAnchorText);
        if (compactIndex >= 0) {
            return trimAnchorRemainder(compactLine.substring(compactIndex + compactAnchorText.length()));
        }
        return null;
    }

    private String trimAnchorRemainder(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        trimmed = trimmed.replaceFirst("^[：:;；、，,·\\-_/（）()\\[\\]\\s]+", "");
        return StringUtils.trimToNull(trimmed);
    }

    private String collapseSpaces(String value) {
        return TextNormalizationSupport.collapseWhitespace(value);
    }

    private String compactSegment(String value) {
        return TextNormalizationSupport.removeWhitespace(value);
    }

    private List<String> compactKeywords(List<String> keywords) {
        if (keywords == null || keywords.isEmpty()) {
            return List.of();
        }
        return keywords.stream()
                .map(this::compactSegment)
                .filter(StringUtils::isNotBlank)
                .toList();
    }

    private SnapshotIndex snapshotIndex(LayoutSnapshot layoutSnapshot) {
        synchronized (snapshotIndexes) {
            return snapshotIndexes.computeIfAbsent(layoutSnapshot, SnapshotIndex::new);
        }
    }

    private ProfileIndex profileIndex(SpecAssetModels.PdfLayoutProfileDefinition profile) {
        String profileId = profile == null ? "__NULL__" : StringUtils.defaultString(profile.id, "__NULL__");
        synchronized (profileIndexes) {
            return profileIndexes.computeIfAbsent(profileId, ignored -> new ProfileIndex(profile));
        }
    }

    private int pageOrder(LayoutSnapshot.Page page) {
        if (page.pageMarker != null && page.pageMarker.declaredPageNumber != null) {
            return page.pageMarker.declaredPageNumber;
        }
        return page.pageNumber;
    }

    private boolean isContinuationPage(LayoutSnapshot.Page page) {
        return page.pageMarker != null && page.pageMarker.continuationPage;
    }

    private boolean isPageMarkerLine(LayoutSnapshot.Page page, LayoutSnapshot.Line line) {
        return page.pageMarker != null
                && StringUtils.equals(compactSegment(page.pageMarker.rawText), compactSegment(line.text));
    }

    public static final class TableRegionResult {
        public final String regionId;
        public final List<TableRow> rows = new ArrayList<>();
        public boolean matched;

        private TableRegionResult(String regionId) {
            this.regionId = regionId;
        }

        public static TableRegionResult empty(String regionId) {
            return new TableRegionResult(regionId);
        }
    }

    public static final class LineRegionResult {
        public final String regionId;
        public final List<RegionLine> lines = new ArrayList<>();
        public boolean matched;

        private LineRegionResult(String regionId) {
            this.regionId = regionId;
        }

        public static LineRegionResult empty(String regionId) {
            return new LineRegionResult(regionId);
        }
    }

    public static final class RegionLine {
        public int pageNumber;
        public String text;
        public float x;
        public float y;
        public float width;
        public float height;
    }

    public static final class AnchorValueResult {
        public final String anchorId;
        public boolean matched;
        public int pageNumber;
        public String lineText;
        public String value;

        private AnchorValueResult(String anchorId) {
            this.anchorId = anchorId;
        }

        public static AnchorValueResult empty(String anchorId) {
            return new AnchorValueResult(anchorId);
        }
    }

    public static final class TableRow {
        public int pageNumber;
        public String text;
        public String leadingText;
        public Map<String, String> columnValues = new LinkedHashMap<>();

        public String get(String columnId) {
            return columnValues.get(columnId);
        }

        public boolean hasValue() {
            return StringUtils.isNotBlank(leadingText)
                    || columnValues.values().stream().anyMatch(StringUtils::isNotBlank);
        }
    }

    private static final class ColumnBoundary {
        private final String id;
        private final float start;
        private Float leftEdge;
        private Float rightEdge;

        private ColumnBoundary(String id, float start) {
            this.id = id;
            this.start = start;
        }
    }

    private final class ColumnWindow {
        private final List<ColumnBoundary> boundaries;

        private ColumnWindow(List<ColumnBoundary> boundaries) {
            this.boundaries = boundaries.stream()
                    .sorted(Comparator.comparing(boundary -> boundary.start))
                    .toList();
            for (int index = 0; index < this.boundaries.size(); index++) {
                ColumnBoundary current = this.boundaries.get(index);
                ColumnBoundary previous = index > 0 ? this.boundaries.get(index - 1) : null;
                ColumnBoundary next = index + 1 < this.boundaries.size() ? this.boundaries.get(index + 1) : null;
                current.leftEdge = previous == null ? current.start : midpoint(previous.start, current.start);
                current.rightEdge = next == null ? Float.POSITIVE_INFINITY : midpoint(current.start, next.start);
            }
        }

        private TableRow extract(int pageNumber, LayoutSnapshot.Line line, SnapshotIndex snapshotIndex) {
            if (line.tokens == null || line.tokens.isEmpty()) {
                return null;
            }

            List<LayoutSnapshot.Token> orderedTokens = snapshotIndex.orderedTokens(line);
            TableRow row = new TableRow();
            row.pageNumber = pageNumber;
            row.text = collapseSpaces(line.text);
            row.leadingText = joinTokens(orderedTokens, token -> token.midX() < boundaries.get(0).leftEdge);
            for (ColumnBoundary current : boundaries) {
                String value = joinTokens(orderedTokens,
                        token -> token.midX() >= current.leftEdge && token.midX() < current.rightEdge);
                row.columnValues.put(current.id, value);
            }
            return row.hasValue() ? row : null;
        }

        private String joinTokens(List<LayoutSnapshot.Token> tokens, Predicate<LayoutSnapshot.Token> predicate) {
            return tokens.stream()
                    .filter(predicate)
                    .sorted(Comparator.comparing(token -> token.x))
                    .map(token -> token.text)
                    .filter(StringUtils::isNotBlank)
                    .reduce((left, right) -> left + " " + right)
                    .map(LayoutInterpreter.this::collapseSpaces)
                    .orElse(null);
        }

        private float midpoint(float left, float right) {
            return left + ((right - left) / 2.0f);
        }
    }

    private final class SnapshotIndex {
        private final List<LayoutSnapshot.Page> orderedPages;
        private final Map<LayoutSnapshot.Page, List<LayoutSnapshot.Line>> orderedLines = new IdentityHashMap<>();
        private final Map<LayoutSnapshot.Line, List<LayoutSnapshot.Token>> orderedTokens = new IdentityHashMap<>();
        private final Set<String> anchorMatchKeys = Collections.newSetFromMap(new LinkedHashMap<String, Boolean>());

        private SnapshotIndex(LayoutSnapshot layoutSnapshot) {
            this.orderedPages = buildOrderedPages(layoutSnapshot);
            for (LayoutSnapshot.AnchorMatch anchorMatch : layoutSnapshot.anchorMatches) {
                anchorMatchKeys.add(anchorMatch.anchorId + "|" + anchorMatch.pageNumber
                        + "|" + Math.round(anchorMatch.x * 10)
                        + "|" + Math.round(anchorMatch.y * 10));
            }
        }

        private List<LayoutSnapshot.Page> orderedPages() {
            return orderedPages;
        }

        private List<LayoutSnapshot.Line> orderedLines(LayoutSnapshot.Page page) {
            return orderedLines.computeIfAbsent(page, this::buildOrderedLines);
        }

        private List<LayoutSnapshot.Token> orderedTokens(LayoutSnapshot.Line line) {
            return orderedTokens.computeIfAbsent(line, this::buildOrderedTokens);
        }

        private List<LayoutSnapshot.Page> buildOrderedPages(LayoutSnapshot layoutSnapshot) {
            List<LayoutSnapshot.Page> pages = new ArrayList<>(layoutSnapshot.pages);
            pages.sort(Comparator.comparingInt(LayoutInterpreter.this::pageOrder)
                    .thenComparingInt(page -> page.pageNumber));
            return pages;
        }

        private List<LayoutSnapshot.Line> buildOrderedLines(LayoutSnapshot.Page page) {
            List<LayoutSnapshot.Line> lines = new ArrayList<>(page.lines);
            boolean hasOrderIndex = lines.stream().anyMatch(line -> line.orderIndex != null);
            Comparator<LayoutSnapshot.Line> comparator = hasOrderIndex
                    ? Comparator.comparingInt((LayoutSnapshot.Line line) -> line.orderIndex == null
                            ? Integer.MAX_VALUE
                            : line.orderIndex)
                            .thenComparingDouble((LayoutSnapshot.Line line) -> line.y)
                            .thenComparingDouble((LayoutSnapshot.Line line) -> line.x)
                    : Comparator.comparingDouble((LayoutSnapshot.Line line) -> line.y)
                            .thenComparingDouble(line -> line.x);
            lines.sort(comparator);
            return lines;
        }

        private List<LayoutSnapshot.Token> buildOrderedTokens(LayoutSnapshot.Line line) {
            if (line.tokens == null || line.tokens.isEmpty()) {
                return List.of();
            }
            List<LayoutSnapshot.Token> tokens = new ArrayList<>(line.tokens);
            boolean hasOrderIndex = tokens.stream().anyMatch(token -> token.orderIndex != null);
            Comparator<LayoutSnapshot.Token> comparator = hasOrderIndex
                    ? Comparator.comparingInt((LayoutSnapshot.Token token) -> token.orderIndex == null
                            ? Integer.MAX_VALUE
                            : token.orderIndex)
                            .thenComparingDouble((LayoutSnapshot.Token token) -> token.x)
                            .thenComparingDouble((LayoutSnapshot.Token token) -> token.y)
                    : Comparator.comparingDouble((LayoutSnapshot.Token token) -> token.x)
                            .thenComparingDouble(token -> token.y);
            tokens.sort(comparator);
            return tokens;
        }
    }

    private static final class ProfileIndex {
        private final Map<String, AnchorRuntime> anchorsById;
        private final Map<String, SpecAssetModels.RegionDefinition> regionsById;

        private ProfileIndex(SpecAssetModels.PdfLayoutProfileDefinition profile) {
            Map<String, AnchorRuntime> anchorMap = new LinkedHashMap<>();
            Map<String, SpecAssetModels.RegionDefinition> regionMap = new LinkedHashMap<>();
            if (profile != null) {
                for (SpecAssetModels.AnchorDefinition anchor : profile.anchors) {
                    anchorMap.put(anchor.id, new AnchorRuntime(anchor));
                }
                for (SpecAssetModels.RegionDefinition region : profile.regions) {
                    regionMap.put(region.id, region);
                }
            }
            this.anchorsById = Map.copyOf(anchorMap);
            this.regionsById = Map.copyOf(regionMap);
        }

        private AnchorRuntime findAnchor(String anchorId) {
            return anchorsById.get(anchorId);
        }

        private SpecAssetModels.RegionDefinition findRegion(String regionId) {
            return regionsById.get(regionId);
        }

        private List<AnchorRuntime> findAnchors(List<String> anchorIds) {
            if (anchorIds == null || anchorIds.isEmpty()) {
                return List.of();
            }
            List<AnchorRuntime> anchors = new ArrayList<>(anchorIds.size());
            for (String anchorId : anchorIds) {
                AnchorRuntime anchor = anchorsById.get(anchorId);
                if (anchor != null) {
                    anchors.add(anchor);
                }
            }
            return anchors;
        }
    }

    private static final class AnchorRuntime {
        private final SpecAssetModels.AnchorDefinition definition;
        private final String compactText;
        private final boolean prefix;
        private final boolean equalsMatch;

        private AnchorRuntime(SpecAssetModels.AnchorDefinition definition) {
            this.definition = definition;
            String type = StringUtils.defaultString(definition.type);
            this.compactText = compact(definition.text);
            this.prefix = "text-prefix".equals(type) || "prefix".equals(type);
            this.equalsMatch = "text-equals".equals(type) || "equals".equals(type);
        }

        private static String compact(String value) {
            return value == null ? "" : value.trim().replaceAll("\\s+", "");
        }
    }
}
