package com.zhaofeng.einvoice.core.parser;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.junit.jupiter.api.Test;

import com.zhaofeng.einvoice.core.parser.layout.LayoutSnapshot;
import com.zhaofeng.einvoice.core.testing.TestFontSupport;

class PdfPageLayoutExtractorTest {

    @Test
    void shouldExtractPositionedTokensByRow() throws Exception {
        PdfPageLayoutExtractor extractor = new PdfPageLayoutExtractor();

        try (PDDocument document = Loader.loadPDF(buildPositionedPdf())) {
            assertThat(extractor.extract(document))
                    .singleElement()
                    .satisfies(page -> {
                        assertThat(page.lines).hasSizeGreaterThanOrEqualTo(2);

                        PdfPageLayoutExtractor.PositionedLine headerLine = page.lines.stream()
                                .filter(line -> line.text.contains("\u8d39\u7528\u660e\u7ec6"))
                                .findFirst()
                                .orElseThrow();
                        assertThat(headerLine.tokens)
                                .extracting(token -> token.text)
                                .contains("\u8d39\u7528\u660e\u7ec6", "\u6570\u91cf", "\u5355\u4f4d",
                                        "\u91d1\u989d\uff08\u5143\uff09", "\u7a0e\u989d", "\u5907\u6ce8");

                        PdfPageLayoutExtractor.PositionedLine detailLine = page.lines.stream()
                                .filter(line -> line.text.contains("\u897f\u836f\u8d39"))
                                .findFirst()
                                .orElseThrow();
                        assertThat(detailLine.tokens)
                                .extracting(token -> token.text)
                                .contains("\u897f\u836f\u8d39", "2", "\u6b21", "50.00", "0.00", "\u4e59\u7c7b");
                    });
        }
    }

    @Test
    void shouldExposeLayoutSnapshotWithGeometryMetadata() throws Exception {
        PdfPageLayoutExtractor extractor = new PdfPageLayoutExtractor();

        try (PDDocument document = Loader.loadPDF(buildPositionedPdf())) {
            LayoutSnapshot snapshot = extractor.extractLayoutSnapshot(document);

            assertThat(snapshot.evidenceFlags).contains("layout-pdf-tokenized");
            assertThat(snapshot.pages).singleElement().satisfies(page -> {
                assertThat(page.width).isPositive();
                assertThat(page.height).isPositive();
                assertThat(page.rotation).isZero();
                assertThat(page.text)
                        .contains("\u8d39\u7528\u660e\u7ec6")
                        .contains("\u897f\u836f\u8d39")
                        .contains("\u7a0e\u989d");
                assertThat(page.lines).isNotEmpty();
                assertThat(page.lines.get(0).tokens).allSatisfy(token -> {
                    assertThat(token.width).isPositive();
                    assertThat(token.height).isPositive();
                    assertThat(token.fontSize).isNotNull();
                });
            });
        }
    }

    private byte[] buildPositionedPdf() throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PDType0Font font = TestFontSupport.loadChineseFont(document);
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                writeText(contentStream, font, 40, 760, "\u8d39\u7528\u660e\u7ec6");
                writeText(contentStream, font, 220, 760, "\u6570\u91cf");
                writeText(contentStream, font, 252, 760, "/");
                writeText(contentStream, font, 262, 760, "\u5355\u4f4d");
                writeText(contentStream, font, 330, 760, "\u91d1\u989d\uff08\u5143\uff09");
                writeText(contentStream, font, 420, 760, "\u7a0e\u989d");
                writeText(contentStream, font, 490, 760, "\u5907\u6ce8");

                writeText(contentStream, font, 40, 742, "\u897f\u836f\u8d39");
                writeText(contentStream, font, 220, 742, "2");
                writeText(contentStream, font, 262, 742, "\u6b21");
                writeText(contentStream, font, 340, 742, "50.00");
                writeText(contentStream, font, 430, 742, "0.00");
                writeText(contentStream, font, 500, 742, "\u4e59\u7c7b");
            }

            document.save(outputStream);
            return outputStream.toByteArray();
        }
    }

    private void writeText(PDPageContentStream contentStream, PDType0Font font, float x, float y, String text)
            throws Exception {
        TestFontSupport.writeMixedText(contentStream, font, 12, x, y, text);
    }

}

