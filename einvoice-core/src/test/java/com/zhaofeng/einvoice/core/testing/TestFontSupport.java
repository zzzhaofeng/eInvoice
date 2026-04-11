package com.zhaofeng.einvoice.core.testing;

import java.io.IOException;
import java.io.InputStream;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

public final class TestFontSupport {

    private static final String TEST_FONT_RESOURCE = "fonts/DroidSansFallbackFull.ttf";
    private static final PDFont ASCII_FONT = new PDType1Font(Standard14Fonts.FontName.HELVETICA);

    private TestFontSupport() {
    }

    public static PDType0Font loadChineseFont(PDDocument document) throws IOException {
        InputStream fontStream = Thread.currentThread().getContextClassLoader()
                .getResourceAsStream(TEST_FONT_RESOURCE);
        if (fontStream == null) {
            throw new IllegalStateException("Missing test font resource: " + TEST_FONT_RESOURCE);
        }
        try (InputStream inputStream = fontStream) {
            // 测试夹具统一使用仓库内字体，避免依赖开发机本地字体目录。
            return PDType0Font.load(document, inputStream);
        }
    }

    public static void writeMixedText(PDPageContentStream contentStream, PDType0Font chineseFont, float fontSize,
            float x, float y, String text) throws IOException {
        contentStream.beginText();
        contentStream.newLineAtOffset(x, y);

        int index = 0;
        while (index < text.length()) {
            boolean asciiSegment = isAscii(text.charAt(index));
            int end = index + 1;
            while (end < text.length() && isAscii(text.charAt(end)) == asciiSegment) {
                end++;
            }

            String segment = text.substring(index, end);
            PDFont activeFont = asciiSegment ? ASCII_FONT : chineseFont;
            contentStream.setFont(activeFont, fontSize);
            contentStream.showText(segment);
            contentStream.newLineAtOffset(activeFont.getStringWidth(segment) / 1000f * fontSize, 0);
            index = end;
        }

        contentStream.endText();
    }

    private static boolean isAscii(char value) {
        return value <= 0x7F;
    }
}
