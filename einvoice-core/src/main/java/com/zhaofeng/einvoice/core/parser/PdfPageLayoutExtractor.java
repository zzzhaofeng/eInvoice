package com.zhaofeng.einvoice.core.parser;

import java.io.IOException;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.apache.commons.lang3.StringUtils;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

import com.zhaofeng.einvoice.core.parser.layout.LayoutSnapshot;
import com.zhaofeng.einvoice.core.support.TextNormalizationSupport;

/**
 * PDF 几何快照提取器。
 * 负责把 PDFBox 的字符坐标整理成 LayoutSnapshot，为后续 LayoutInterpreter 提供统一输入。
 */
final class PdfPageLayoutExtractor {

    private static final float LINE_MERGE_TOLERANCE = 3.0f;

    List<PageSnapshot> extract(PDDocument document) throws IOException {
        return LayoutSnapshotAdapters.toPageSnapshots(extractLayoutSnapshot(document));
    }

    // 主入口：逐页提取文本、页面尺寸和 token/line 几何信息。
    LayoutSnapshot extractLayoutSnapshot(PDDocument document) throws IOException {
        LayoutSnapshot snapshot = new LayoutSnapshot();
        PositionAwareTextStripper textStripper = new PositionAwareTextStripper();
        textStripper.setSortByPosition(true);
        for (int pageNumber = 1; pageNumber <= document.getNumberOfPages(); pageNumber++) {
            String text = normalizePageText(textStripper.extractPageText(document, pageNumber));
            PDPage page = document.getPage(pageNumber - 1);
            LayoutSnapshot.Page layoutPage = new LayoutSnapshot.Page();
            layoutPage.pageNumber = pageNumber;
            layoutPage.text = text;
            layoutPage.width = page.getMediaBox().getWidth();
            layoutPage.height = page.getMediaBox().getHeight();
            layoutPage.rotation = page.getRotation();
            layoutPage.lines = buildLines(textStripper.getTokens());
            snapshot.pages.add(layoutPage);
        }
        snapshot.evidenceFlags.add("layout-pdf-tokenized");
        return snapshot;
    }

    // 按 Y 坐标把 token 合并成行，尽量保留版式相邻关系，而不是单纯按文本顺序拼接。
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
        StringBuilder textBuilder = new StringBuilder();
        for (LayoutSnapshot.Token token : sortedTokens) {
            minX = Math.min(minX, token.x);
            minY = Math.min(minY, token.y);
            maxRight = Math.max(maxRight, token.x + token.width);
            maxBottom = Math.max(maxBottom, token.y + token.height);
            if (textBuilder.length() > 0) {
                textBuilder.append(' ');
            }
            textBuilder.append(token.text);
        }

        LayoutSnapshot.Line line = new LayoutSnapshot.Line();
        line.text = collapseSpaces(textBuilder.toString());
        line.x = minX;
        line.y = minY;
        line.width = maxRight - minX;
        line.height = maxBottom - minY;
        line.tokens = List.copyOf(sortedTokens);
        return line;
    }

    private String normalizePageText(String text) {
        return StringUtils.defaultString(text)
                .replace('\u00A0', ' ')
                .replace('\f', '\n');
    }

    private static String collapseSpaces(String value) {
        return TextNormalizationSupport.collapseWhitespace(value);
    }

    static final class PageSnapshot {
        final int pageNumber;
        final String text;
        final List<PositionedLine> lines;

        PageSnapshot(int pageNumber, String text, List<PositionedLine> lines) {
            this.pageNumber = pageNumber;
            this.text = text;
            this.lines = lines;
        }
    }

    static final class PositionedLine {
        final String text;
        final float x;
        final float y;
        final float width;
        final float height;
        final List<PositionedToken> tokens;

        PositionedLine(String text, float x, float y, float width, float height, List<PositionedToken> tokens) {
            this.text = text;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.tokens = tokens;
        }
    }

    static final class PositionedToken {
        final String text;
        final float x;
        final float y;
        final float width;
        final float height;

        PositionedToken(String text, float x, float y, float width, float height) {
            this.text = text;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        float midX() {
            return x + (width / 2.0f);
        }
    }

    // 自定义 PDFTextStripper，把字符流收敛成带坐标的 token，而不只返回纯文本。
    private static final class PositionAwareTextStripper extends PDFTextStripper {
        private final List<LayoutSnapshot.Token> tokens = new ArrayList<>();
        private final StringBuilder pageTextBuilder = new StringBuilder();

        private PositionAwareTextStripper() throws IOException {
            super();
        }

        private String extractPageText(PDDocument document, int pageNumber) throws IOException {
            clearPageState();
            setStartPage(pageNumber);
            setEndPage(pageNumber);
            writeText(document, Writer.nullWriter());
            return pageTextBuilder.toString();
        }

        @Override
        protected void writeString(String text, List<TextPosition> textPositions) throws IOException {
            appendText(StringUtils.defaultString(text)
                    .replace('\u00A0', ' '));
            if (textPositions == null || textPositions.isEmpty()) {
                return;
            }

            TokenAccumulator tokenAccumulator = new TokenAccumulator();
            TextPosition previousPosition = null;
            for (TextPosition textPosition : textPositions) {
                String unicode = StringUtils.defaultString(textPosition.getUnicode())
                        .replace('\u00A0', ' ');
                if (StringUtils.isBlank(unicode)) {
                    flushToken(tokenAccumulator);
                    previousPosition = null;
                    continue;
                }

                float gap = previousPosition == null ? 0.0f
                        : textPosition.getXDirAdj()
                                - (previousPosition.getXDirAdj() + previousPosition.getWidthDirAdj());
                float gapThreshold = Math.max(textPosition.getWidthOfSpace() * 0.5f, 2.0f);
                if (!tokenAccumulator.isEmpty() && gap > gapThreshold) {
                    flushToken(tokenAccumulator);
                }

                tokenAccumulator.append(textPosition, unicode);
                previousPosition = textPosition;
            }
            flushToken(tokenAccumulator);
        }

        private List<LayoutSnapshot.Token> getTokens() {
            return tokens;
        }

        @Override
        protected void writeWordSeparator() throws IOException {
            appendWordSeparator();
        }

        @Override
        protected void writeLineSeparator() throws IOException {
            appendLineSeparator();
        }

        @Override
        protected void writeParagraphSeparator() throws IOException {
            appendLineSeparator();
        }

        @Override
        protected void writeParagraphEnd() throws IOException {
            appendLineSeparator();
        }

        private void clearPageState() {
            tokens.clear();
            pageTextBuilder.setLength(0);
        }

        private void flushToken(TokenAccumulator tokenAccumulator) {
            if (tokenAccumulator.isEmpty()) {
                return;
            }
            tokens.add(tokenAccumulator.toToken());
            tokenAccumulator.clear();
        }

        private void appendText(String value) {
            if (StringUtils.isEmpty(value)) {
                return;
            }
            pageTextBuilder.append(value);
        }

        private void appendWordSeparator() {
            if (pageTextBuilder.isEmpty()) {
                return;
            }
            char lastChar = pageTextBuilder.charAt(pageTextBuilder.length() - 1);
            if (!Character.isWhitespace(lastChar)) {
                pageTextBuilder.append(' ');
            }
        }

        private void appendLineSeparator() {
            while (!pageTextBuilder.isEmpty()) {
                char lastChar = pageTextBuilder.charAt(pageTextBuilder.length() - 1);
                if (lastChar != ' ' && lastChar != '\t') {
                    break;
                }
                pageTextBuilder.setLength(pageTextBuilder.length() - 1);
            }
            if (pageTextBuilder.isEmpty() || pageTextBuilder.charAt(pageTextBuilder.length() - 1) != '\n') {
                pageTextBuilder.append('\n');
            }
        }
    }

    private static final class TokenAccumulator {
        private final StringBuilder textBuilder = new StringBuilder();
        private float minX = Float.MAX_VALUE;
        private float minY = Float.MAX_VALUE;
        private float maxRight = 0.0f;
        private float maxBottom = 0.0f;

        private void append(TextPosition textPosition, String unicode) {
            textBuilder.append(unicode);
            minX = Math.min(minX, textPosition.getXDirAdj());
            minY = Math.min(minY, textPosition.getYDirAdj());
            maxRight = Math.max(maxRight, textPosition.getXDirAdj() + textPosition.getWidthDirAdj());
            maxBottom = Math.max(maxBottom, textPosition.getYDirAdj() + textPosition.getHeightDir());
            if (fontName == null) {
                fontName = textPosition.getFont().getName();
            }
            if (fontSize == null) {
                fontSize = textPosition.getFontSizeInPt();
            }
        }

        private boolean isEmpty() {
            return textBuilder.isEmpty();
        }

        private LayoutSnapshot.Token toToken() {
            LayoutSnapshot.Token token = new LayoutSnapshot.Token();
            token.text = collapseSpaces(textBuilder.toString());
            token.x = minX;
            token.y = minY;
            token.width = maxRight - minX;
            token.height = maxBottom - minY;
            token.fontName = fontName;
            token.fontSize = fontSize;
            return token;
        }

        private void clear() {
            textBuilder.setLength(0);
            minX = Float.MAX_VALUE;
            minY = Float.MAX_VALUE;
            maxRight = 0.0f;
            maxBottom = 0.0f;
            fontName = null;
            fontSize = null;
        }

        private String fontName;
        private Float fontSize;
    }
}

