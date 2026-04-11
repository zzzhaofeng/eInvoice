package com.zhaofeng.einvoice.core.parser;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;

import com.zhaofeng.einvoice.core.parser.layout.LayoutSnapshot;

class OfdTextLayoutExtractorTest {

    @Test
    void shouldMarkStructuredLayoutAndDetectQrCandidates() throws Exception {
        OfdTextLayoutExtractor extractor = new OfdTextLayoutExtractor();

        LayoutSnapshot snapshot = extractor.extractLayoutSnapshot(buildOfdWithStructuredLayout(
                "电子发票（普通发票）",
                "发票号码:23442000000000130170",
                "开票人:Drawer A"));

        assertThat(snapshot.evidenceFlags).contains("layout-ofd-structured", "layout-ofd-qr-candidate");
        assertThat(snapshot.degradedReasons).isEmpty();
        assertThat(snapshot.flattenText()).contains("电子发票（普通发票）", "发票号码:23442000000000130170");
        assertThat(snapshot.pages).singleElement().satisfies(page -> {
            assertThat(page.lines).hasSize(3);
            assertThat(page.height).isGreaterThan(800.0f);
            assertThat(page.graphicRegions).hasSize(1);
            assertThat(page.images)
                    .singleElement()
                    .satisfies(region -> {
                        assertThat(region.kind).isEqualTo("ofd-path");
                        assertThat(region.width).isEqualTo(120.0f);
                        assertThat(region.height).isEqualTo(120.0f);
                    });
            assertThat(page.qrCandidates)
                    .singleElement()
                    .satisfies(region -> {
                        assertThat(region.kind).isEqualTo("ofd-qr-candidate");
                        assertThat(region.width).isEqualTo(120.0f);
                        assertThat(region.height).isEqualTo(120.0f);
                    });
        });
    }

    @Test
    void shouldFallbackToTextObjectLayoutWhenNoGraphicObjectsExist() throws Exception {
        OfdTextLayoutExtractor extractor = new OfdTextLayoutExtractor();

        LayoutSnapshot snapshot = extractor.extractLayoutSnapshot(buildOfdWithTextContent(
                "电子发票（普通发票）",
                "发票号码:23442000000000130169",
                "开票人:Drawer A"));

        assertThat(snapshot.evidenceFlags).contains("layout-ofd-textobject");
        assertThat(snapshot.evidenceFlags).doesNotContain("layout-ofd-structured", "layout-ofd-qr-candidate");
        assertThat(snapshot.degradedReasons).isNotEmpty();
        assertThat(snapshot.pages).singleElement().satisfies(page -> {
            assertThat(page.images).isEmpty();
            assertThat(page.graphicRegions).isEmpty();
            assertThat(page.qrCandidates).isEmpty();
            assertThat(page.text).contains("电子发票（普通发票）", "发票号码:23442000000000130169");
        });
    }

    @Test
    void shouldExposePageMarkerAndLineGeometryFromStructuredOfd() throws Exception {
        OfdTextLayoutExtractor extractor = new OfdTextLayoutExtractor();

        LayoutSnapshot snapshot = extractor.extractLayoutSnapshot(buildPagedStructuredOfd(
                new String[] {"电子发票（普通发票）", "发票号码:23442000000000130168"},
                new String[] {"收款单位 示例市第一医院 共2页 第2页"}));

        assertThat(snapshot.evidenceFlags).contains("layout-ofd-structured", "layout-ofd-page-marker");
        assertThat(snapshot.pages).hasSize(2);
        assertThat(snapshot.pages.get(0).graphicRegions)
                .extracting(region -> region.kind)
                .contains("ofd-path");
        assertThat(snapshot.pages.get(1).pageMarker).satisfies(marker -> {
            assertThat(marker.declaredTotalPages).isEqualTo(2);
            assertThat(marker.declaredPageNumber).isEqualTo(2);
            assertThat(marker.continuationPage).isTrue();
            assertThat(marker.rawText).contains("共2页", "第2页");
        });
        assertThat(snapshot.pages.get(1).lines)
                .allSatisfy(line -> assertThat(line.orderIndex).isNotNull());
        assertThat(snapshot.pages.get(1).lines.get(0).tokens)
                .allSatisfy(token -> assertThat(token.orderIndex).isNotNull());
    }

    private byte[] buildOfdWithTextContent(String... lines) throws Exception {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        try (ZipOutputStream zipOutputStream = new ZipOutputStream(outputStream, StandardCharsets.UTF_8)) {
            zipOutputStream.putNextEntry(new ZipEntry("Doc_0/Pages/Page_0/Content.xml"));
            zipOutputStream.write(buildOfdContentXml(lines).getBytes(StandardCharsets.UTF_8));
            zipOutputStream.closeEntry();
        }
        return outputStream.toByteArray();
    }

    private byte[] buildOfdWithStructuredLayout(String... lines) throws Exception {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        try (ZipOutputStream zipOutputStream = new ZipOutputStream(outputStream, StandardCharsets.UTF_8)) {
            zipOutputStream.putNextEntry(new ZipEntry("Doc_0/Pages/Page_0/Content.xml"));
            zipOutputStream.write(buildStructuredOfdContentXml(lines).getBytes(StandardCharsets.UTF_8));
            zipOutputStream.closeEntry();
        }
        return outputStream.toByteArray();
    }

    private byte[] buildPagedStructuredOfd(String[]... pages) throws Exception {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        try (ZipOutputStream zipOutputStream = new ZipOutputStream(outputStream, StandardCharsets.UTF_8)) {
            for (int index = 0; index < pages.length; index++) {
                zipOutputStream.putNextEntry(new ZipEntry("Doc_0/Pages/Page_" + index + "/Content.xml"));
                zipOutputStream.write(buildStructuredOfdContentXml(pages[index]).getBytes(StandardCharsets.UTF_8));
                zipOutputStream.closeEntry();
            }
        }
        return outputStream.toByteArray();
    }

    private String buildOfdContentXml(String... lines) {
        StringBuilder builder = new StringBuilder();
        builder.append("""
                <?xml version="1.0" encoding="UTF-8"?>
                <ofd:Page xmlns:ofd="http://www.ofdspec.org/2016">
                  <ofd:Content>
                    <ofd:Layer ID="0">
                """);
        for (int index = 0; index < lines.length; index++) {
            float y = 40 + (index * 18);
            builder.append("      <ofd:TextObject ID=\"")
                    .append(index + 1)
                    .append("\" Boundary=\"20 ")
                    .append(y)
                    .append(" 520 12\">")
                    .append("<ofd:TextCode X=\"0\" Y=\"0\">")
                    .append(escapeXml(lines[index]))
                    .append("</ofd:TextCode></ofd:TextObject>\n");
        }
        builder.append("""
                    </ofd:Layer>
                  </ofd:Content>
                </ofd:Page>
                """);
        return builder.toString();
    }

    private String buildStructuredOfdContentXml(String... lines) {
        StringBuilder builder = new StringBuilder();
        builder.append("""
                <?xml version="1.0" encoding="UTF-8"?>
                <ofd:Page xmlns:ofd="http://www.ofdspec.org/2016">
                  <ofd:Content>
                    <ofd:Layer ID="0">
                      <ofd:PathObject ID="900" Boundary="18 690 120 120"/>
                """);
        for (int index = 0; index < lines.length; index++) {
            float y = 40 + (index * 18);
            builder.append("      <ofd:TextObject ID=\"")
                    .append(index + 1)
                    .append("\" Boundary=\"20 ")
                    .append(y)
                    .append(" 520 12\">")
                    .append("<ofd:TextCode X=\"0\" Y=\"0\">")
                    .append(escapeXml(lines[index]))
                    .append("</ofd:TextCode></ofd:TextObject>\n");
        }
        builder.append("""
                    </ofd:Layer>
                  </ofd:Content>
                </ofd:Page>
                """);
        return builder.toString();
    }

    private String escapeXml(String value) {
        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}

