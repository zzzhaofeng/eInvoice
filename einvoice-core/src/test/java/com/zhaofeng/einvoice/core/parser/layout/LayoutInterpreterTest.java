package com.zhaofeng.einvoice.core.parser.layout;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.zhaofeng.einvoice.core.spec.SpecAssetModels;
import com.zhaofeng.einvoice.core.spec.SpecCatalog;

class LayoutInterpreterTest {

    private final SpecCatalog specCatalog = new SpecCatalog();
    private final LayoutInterpreter layoutInterpreter = new LayoutInterpreter();

    @Test
    void shouldExtractTollRowsAcrossPagesFromConfiguredRegion() {
        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog
                .findPdfLayoutProfile("digital-toll")
                .orElseThrow();

        LayoutSnapshot layoutSnapshot = new LayoutSnapshot();
        layoutSnapshot.pages.add(page(1,
                line(40, 100, "项目名称", "车牌号", "车辆类型", "通行日期起", "通行日期止", "金额", "税率/征收率", "税额"),
                line(40, 118, "*高速公路通行服务", "粤B12345", "1类客车", "2024-01-06", "2024-01-06", "20.00", "不征税", "*")));
        layoutSnapshot.pages.add(page(2,
                line(40, 100, "项目名称", "车牌号", "车辆类型", "通行日期起", "通行日期止", "金额", "税率/征收率", "税额"),
                line(40, 118, "*高速公路通行服务", "粤B12345", "1类客车", "2024-01-07", "2024-01-07", "30.00", "不征税", "*"),
                line(40, 136, "合计", "50.00")));

        LayoutInterpreter.TableRegionResult result = layoutInterpreter.extractTableRegion(layoutSnapshot, profile,
                "toll-line-items");

        assertThat(result.matched).isTrue();
        assertThat(result.rows).hasSize(2);
        assertThat(result.rows.get(0).leadingText).isEqualTo("*高速公路通行服务");
        assertThat(result.rows.get(0).get("plate_number")).isEqualTo("粤B12345");
        assertThat(result.rows.get(0).get("tax_rate")).isEqualTo("不征税");
        assertThat(result.rows.get(1).get("travel_date_end")).isEqualTo("2024-01-07");
        assertThat(layoutSnapshot.anchorMatches)
                .extracting(match -> match.anchorId)
                .contains("toll-line-items-header", "toll-line-items-footer-total");
    }

    @Test
    void shouldExtractConstructionRowsFromConfiguredRegion() {
        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog
                .findPdfLayoutProfile("digital-construction-service")
                .orElseThrow();

        LayoutSnapshot layoutSnapshot = new LayoutSnapshot();
        layoutSnapshot.pages.add(page(1,
                line(40, 100, "项目名称", "建筑服务发生地", "建筑项目名称", "金额", "税率/征收率", "税额"),
                line(40, 118, "*建筑劳务", "深圳市南山区科技园一期", "保障房一期", "100.00", "9%", "9.00"),
                line(40, 136, "合计", "109.00")));

        LayoutInterpreter.TableRegionResult result = layoutInterpreter.extractTableRegion(layoutSnapshot, profile,
                "construction-service-line-items");

        assertThat(result.matched).isTrue();
        assertThat(result.rows).hasSize(1);
        assertThat(result.rows.get(0).leadingText).isEqualTo("*建筑劳务");
        assertThat(result.rows.get(0).get("occurred_site")).isEqualTo("深圳市南山区科技园一期");
        assertThat(result.rows.get(0).get("item_name")).isEqualTo("保障房一期");
        assertThat(result.rows.get(0).get("tax_amount")).isEqualTo("9.00");
    }

    @Test
    void shouldContinueStructuredTableRegionAcrossPagesUsingPageMarkerAndOrderIndex() {
        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog
                .findPdfLayoutProfile("digital-toll")
                .orElseThrow();
        SpecAssetModels.RegionDefinition region = profile.regions.stream()
                .filter(candidate -> "toll-line-items".equals(candidate.id))
                .findFirst()
                .orElseThrow();
        SpecAssetModels.AnchorDefinition headerAnchor = profile.anchors.stream()
                .filter(candidate -> "toll-line-items-header".equals(candidate.id))
                .findFirst()
                .orElseThrow();
        SpecAssetModels.AnchorDefinition footerAnchor = profile.anchors.stream()
                .filter(candidate -> "toll-line-items-footer-total".equals(candidate.id))
                .findFirst()
                .orElseThrow();

        java.util.List<String> headerTokens = new java.util.ArrayList<>();
        headerTokens.add(headerAnchor.text);
        region.columns.stream()
                .map(column -> column.keywords.get(0))
                .forEach(headerTokens::add);

        LayoutSnapshot layoutSnapshot = new LayoutSnapshot();
        layoutSnapshot.pages.add(page(1,
                line(40, 100, headerTokens.toArray(String[]::new)),
                line(40, 118, "*????????", "?A12345", "1???", "2024-01-06", "2024-01-06", "20.00", "9%", "1.80")));

        LayoutSnapshot.Page continuationPage = page(2,
                line(40, 118, "*????????", "?A12345", "1???", "2024-01-07", "2024-01-07", "30.00", "9%", "2.70"),
                line(40, 136, footerAnchor.text, "50.00"),
                line(40, 80, "? 2 ? ? 2 ?"));
        continuationPage.pageMarker = pageMarker("? 2 ? ? 2 ?", 2, 2);
        continuationPage.lines.get(0).orderIndex = 10;
        continuationPage.lines.get(1).orderIndex = 20;
        continuationPage.lines.get(2).orderIndex = 30;
        layoutSnapshot.pages.add(continuationPage);

        LayoutInterpreter.TableRegionResult result = layoutInterpreter.extractTableRegion(layoutSnapshot, profile,
                "toll-line-items");

        assertThat(result.matched).isTrue();
        assertThat(result.rows).hasSize(2);
        assertThat(result.rows.get(1).get("travel_date_end")).isEqualTo("2024-01-07");
        assertThat(result.rows.get(1).get("amount")).isEqualTo("30.00");
    }

    @Test
    void shouldSplitBaseDigitalSpecialColumnsByMidpointsWhenHeaderKeywordsAreBrokenAcrossTokens() {
        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog
                .findPdfLayoutProfile("base-digital-special")
                .orElseThrow();

        LayoutSnapshot layoutSnapshot = new LayoutSnapshot();
        layoutSnapshot.pages.add(page(1,
                positionedLine(158.79f,
                        token("项目名称", 45.43f, 60f),
                        token("规格型号", 119.41f, 54f),
                        token("单", 189.99f, 12f),
                        token("位", 207.99f, 12f),
                        token("数", 263.69f, 12f),
                        token("量", 281.69f, 12f),
                        token("单", 334.56f, 12f),
                        token("价", 352.56f, 12f),
                        token("金", 406.84f, 12f),
                        token("额", 424.84f, 12f),
                        token("税率/征收率", 446.52f, 78f),
                        token("税", 551.40f, 12f),
                        token("额", 569.40f, 12f)),
                positionedLine(167.98f,
                        token("*谷物*小麦", 12.76f, 90f),
                        token("吨", 198.17f, 12f),
                        token("400", 277.05f, 18f),
                        token("2573.39449541284", 297.41f, 73f),
                        token("1029357.80", 388.69f, 58f),
                        token("9%", 467.46f, 12f),
                        token("92642.20", 546.51f, 42f)),
                positionedLine(268.24f,
                        token("合", 58.18f, 12f),
                        token("计", 103.54f, 12f),
                        token("¥1029357.80", 383.51f, 60f),
                        token("¥92642.20", 539.91f, 48f))));

        LayoutInterpreter.TableRegionResult result = layoutInterpreter.extractTableRegion(layoutSnapshot, profile,
                "base-special-standard-line-items");

        assertThat(result.matched).isTrue();
        assertThat(result.rows).hasSize(1);
        assertThat(result.rows.get(0).leadingText).isEqualTo("*谷物*小麦");
        assertThat(result.rows.get(0).get("model")).isNull();
        assertThat(result.rows.get(0).get("unit")).isEqualTo("吨");
        assertThat(result.rows.get(0).get("count")).isEqualTo("400");
        assertThat(result.rows.get(0).get("price")).isEqualTo("2573.39449541284");
        assertThat(result.rows.get(0).get("amount")).isEqualTo("1029357.80");
        assertThat(result.rows.get(0).get("tax_rate")).isEqualTo("9%");
        assertThat(result.rows.get(0).get("tax_amount")).isEqualTo("92642.20");
    }

    @Test
    void shouldResolveDuplicateHeaderColumnsByConfiguredOccurrence() {
        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog
                .findPdfLayoutProfile("digital-medical-inpatient")
                .orElseThrow();

        LayoutSnapshot layoutSnapshot = new LayoutSnapshot();
        layoutSnapshot.pages.add(page(1,
                line(40, 100, "项目名称", "金额", "税额", "备注", "项目名称", "金额", "税额", "备注"),
                line(40, 118, "西药费", "50.00", "0.00", "乙类", "床位费", "50.00", "0.00", "甲类"),
                line(40, 136, "省市自定义要素序号", "省市自定义要素名称", "省市自定义要素内容")));

        LayoutInterpreter.TableRegionResult result = layoutInterpreter.extractTableRegion(layoutSnapshot, profile,
                "inpatient-invoice-details");

        assertThat(result.matched).isTrue();
        assertThat(result.rows).hasSize(1);
        assertThat(result.rows.get(0).get("first_item_name")).isEqualTo("西药费");
        assertThat(result.rows.get(0).get("first_amount")).isEqualTo("50.00");
        assertThat(result.rows.get(0).get("first_tax")).isEqualTo("0.00");
        assertThat(result.rows.get(0).get("first_remark")).isEqualTo("乙类");
        assertThat(result.rows.get(0).get("second_item_name")).isEqualTo("床位费");
        assertThat(result.rows.get(0).get("second_amount")).isEqualTo("50.00");
        assertThat(result.rows.get(0).get("second_tax")).isEqualTo("0.00");
        assertThat(result.rows.get(0).get("second_remark")).isEqualTo("甲类");
    }

    @Test
    void shouldExtractRealEstateSaleAnchorValueFromLine() {
        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog
                .findPdfLayoutProfile("digital-real-estate-sale")
                .orElseThrow();

        LayoutSnapshot layoutSnapshot = new LayoutSnapshot();
        layoutSnapshot.pages.add(page(1,
                line(40, 100, "不动产地址", "深圳市南山区科技园 1 号"),
                line(40, 118, "项目名称")));

        LayoutInterpreter.AnchorValueResult result = layoutInterpreter.extractAnchorValue(layoutSnapshot, profile,
                "real-estate-sale-address");

        assertThat(result.matched).isTrue();
        assertThat(result.value).isEqualTo("深圳市南山区科技园 1 号");
        assertThat(layoutSnapshot.anchorMatches)
                .extracting(match -> match.anchorId)
                .contains("real-estate-sale-address");
    }

    @Test
    void shouldExtractRealEstateLeaseAnchorValueFromSameLinePrefix() {
        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog
                .findPdfLayoutProfile("digital-real-estate-lease")
                .orElseThrow();

        LayoutSnapshot layoutSnapshot = new LayoutSnapshot();
        layoutSnapshot.pages.add(page(1,
                line(40, 100, "租赁期起止:2024-01-01至2024-12-31"),
                line(40, 118, "项目名称")));

        LayoutInterpreter.AnchorValueResult result = layoutInterpreter.extractAnchorValue(layoutSnapshot, profile,
                "real-estate-lease-term");

        assertThat(result.matched).isTrue();
        assertThat(result.value).isEqualTo("2024-01-01至2024-12-31");
        assertThat(layoutSnapshot.anchorMatches)
                .extracting(match -> match.anchorId)
                .contains("real-estate-lease-term");
    }

    private LayoutSnapshot.Page page(int pageNumber, LayoutSnapshot.Line... lines) {
        LayoutSnapshot.Page page = new LayoutSnapshot.Page();
        page.pageNumber = pageNumber;
        page.width = 595f;
        page.height = 842f;
        page.rotation = 0;
        page.lines = List.of(lines);
        page.text = page.lines.stream()
                .map(line -> line.text)
                .reduce((left, right) -> left + "\n" + right)
                .orElse("");
        return page;
    }

    private LayoutSnapshot.Line line(float startX, float y, String... tokenTexts) {
        LayoutSnapshot.Line line = new LayoutSnapshot.Line();
        float currentX = startX;
        for (String tokenText : tokenTexts) {
            LayoutSnapshot.Token token = new LayoutSnapshot.Token();
            token.text = tokenText;
            token.x = currentX;
            token.y = y;
            token.width = 56f;
            token.height = 12f;
            line.tokens.add(token);
            currentX += 90f;
        }
        line.x = line.tokens.get(0).x;
        line.y = y;
        line.width = currentX - startX;
        line.height = 12f;
        line.text = String.join(" ", tokenTexts);
        return line;
    }

    private LayoutSnapshot.Line positionedLine(float y, LayoutSnapshot.Token... tokens) {
        LayoutSnapshot.Line line = new LayoutSnapshot.Line();
        line.y = y;
        line.tokens = List.of(tokens);
        line.x = line.tokens.get(0).x;
        line.width = line.tokens.get(line.tokens.size() - 1).x + line.tokens.get(line.tokens.size() - 1).width - line.x;
        line.height = 12f;
        line.text = line.tokens.stream()
                .map(token -> token.text)
                .reduce((left, right) -> left + " " + right)
                .orElse("");
        return line;
    }

    private LayoutSnapshot.Token token(String text, float x, float width) {
        LayoutSnapshot.Token token = new LayoutSnapshot.Token();
        token.text = text;
        token.x = x;
        token.y = 0f;
        token.width = width;
        token.height = 12f;
        return token;
    }

    private LayoutSnapshot.PageMarker pageMarker(String rawText, int currentPage, int totalPages) {
        LayoutSnapshot.PageMarker marker = new LayoutSnapshot.PageMarker();
        marker.rawText = rawText;
        marker.declaredPageNumber = currentPage;
        marker.declaredTotalPages = totalPages;
        marker.continuationPage = currentPage > 1;
        return marker;
    }
}

