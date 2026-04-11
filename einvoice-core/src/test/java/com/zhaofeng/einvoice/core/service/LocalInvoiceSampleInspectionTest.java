package com.zhaofeng.einvoice.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhaofeng.einvoice.core.model.ParseRequestContext;
import com.zhaofeng.einvoice.core.model.ParseResult;
import com.zhaofeng.einvoice.core.model.SourceFormat;
import com.zhaofeng.einvoice.core.parser.layout.LayoutSnapshot;

class LocalInvoiceSampleInspectionTest {

    private static final String GOLD_SAMPLE_ID = "digital-special-gold";

    private final InvoiceParsingService service = new InvoiceParsingService();
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @Test
    void shouldInspectLocalInvoiceSample() throws IOException {
        // 这是开发机手工巡检入口，只有显式传入本地样本路径时才执行。
        String samplePathValue = System.getProperty("invoice.sample.path");
        assumeTrue(samplePathValue != null && !samplePathValue.isBlank(), "未指定本地样本路径");

        Path samplePath = Path.of(samplePathValue);
        assumeTrue(Files.exists(samplePath), "本地样本文件不存在");

        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = samplePath.getFileName().toString();
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(Files.readAllBytes(samplePath), requestContext);
        assertKnownSampleExpectations(samplePath, result);

        Path outputDir = Path.of("target", "sample-inspection");
        Files.createDirectories(outputDir);
        Path outputFile = outputDir.resolve(samplePath.getFileName().toString() + ".parse-result.json");
        objectMapper.writerWithDefaultPrettyPrinter().writeValue(outputFile.toFile(), result);
        dumpPdfTextIfNeeded(samplePath, outputDir);
        int findingCount = result.validation == null || result.validation.findings == null ? 0
                : result.validation.findings.size();

        System.out.println("样本路径: " + samplePath.toAbsolutePath());
        System.out.println("结果文件: " + outputFile.toAbsolutePath());
        System.out.println("识别来源: " + result.metadata.detectedSourceFormat);
        System.out.println("解析模式: " + result.metadata.extractionMode);
        System.out.println("版式模板: " + result.metadata.layoutProfileId);
        System.out.println("命中模板: " + result.metadata.matchedTemplateId);
        System.out.println("降级原因: " + result.metadata.degradedReasons);
        System.out.println("校验问题数: " + findingCount);
    }

    private void dumpPdfTextIfNeeded(Path samplePath, Path outputDir) throws IOException {
        if (!samplePath.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".pdf")) {
            return;
        }

        try (PDDocument document = Loader.loadPDF(Files.readAllBytes(samplePath))) {
            PDFTextStripper textStripper = new PDFTextStripper();
            String text = textStripper.getText(document);
            Path textOutputFile = outputDir.resolve(samplePath.getFileName().toString() + ".pdfbox-text.txt");
            Files.writeString(textOutputFile, text == null ? "" : text);
            System.out.println("抽文本文件: " + textOutputFile.toAbsolutePath());

            LayoutSnapshot layoutSnapshot = extractLayoutSnapshot(document);
            StringBuilder layoutDump = new StringBuilder();
            for (LayoutSnapshot.Page page : layoutSnapshot.pages) {
                layoutDump.append("=== PAGE ")
                        .append(page.pageNumber)
                        .append(" ===")
                        .append(System.lineSeparator());
                for (LayoutSnapshot.Line line : page.lines) {
                    layoutDump.append(String.format(Locale.ROOT, "y=%7.2f x=%7.2f text=%s%n",
                            line.y, line.x, line.text));
                    if (line.tokens != null && !line.tokens.isEmpty()) {
                        for (LayoutSnapshot.Token token : line.tokens) {
                            layoutDump.append(String.format(Locale.ROOT, "  token x=%7.2f text=%s%n",
                                    token.x, token.text));
                        }
                    }
                }
            }
            Path layoutOutputFile = outputDir.resolve(samplePath.getFileName().toString() + ".layout-lines.txt");
            Files.writeString(layoutOutputFile, layoutDump.toString());
            System.out.println("布局行文件: " + layoutOutputFile.toAbsolutePath());
        }
    }

    private void assertKnownSampleExpectations(Path samplePath, ParseResult result) {
        String sampleId = System.getProperty("invoice.sample.id");
        if (!GOLD_SAMPLE_ID.equalsIgnoreCase(sampleId == null ? "" : sampleId.trim())) {
            return;
        }

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(result.metadata.extractionMode).isEqualTo("pdf-layout");
        assertThat(result.metadata.layoutProfileId).isEqualTo("base-digital-special");
        assertThat(result.metadata.degradedReasons).isEmpty();

        assertThat(result.document.documentInfo.invoiceTypeCode).isEqualTo("01");
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("数字化电子发票（增值税专用发票）");
        assertThat(result.document.documentInfo.eInvoiceTypeCode).isEqualTo("01");
        assertThat(result.document.documentInfo.eInvoiceTypeName).isEqualTo("电子发票");
        assertThat(result.document.documentInfo.generalOrSpecialVatCode).isEqualTo("01");
        assertThat(result.document.documentInfo.generalOrSpecialVatName).isEqualTo("增值税专用发票");
        assertThat(result.document.buyer.name).isNotBlank();
        assertThat(result.document.buyer.taxId).isNotBlank();
        assertThat(result.document.seller.name).isNotBlank();
        assertThat(result.document.seller.taxId).isNotBlank();
        assertThat(result.document.totals.amountExcludingTax).isEqualByComparingTo("1029357.80");
        assertThat(result.document.totals.taxAmount).isEqualByComparingTo("92642.20");
        assertThat(result.document.totals.amountIncludingTax).isEqualByComparingTo("1122000.00");
        assertThat(result.document.totals.amountIncludingTaxUpper).isEqualTo("壹佰壹拾贰万贰仟圆整");

        assertThat(result.document.lineItems).hasSize(1);
        assertThat(result.document.lineItems.get(0).name).isEqualTo("*谷物*小麦");
        assertThat(result.document.lineItems.get(0).model).isNull();
        assertThat(result.document.lineItems.get(0).unit).isEqualTo("吨");
        assertThat(result.document.lineItems.get(0).count).isEqualByComparingTo("400");
        assertThat(result.document.lineItems.get(0).price).isEqualByComparingTo("2573.39449541284");
        assertThat(result.document.lineItems.get(0).amount).isEqualByComparingTo("1029357.80");
        assertThat(result.document.lineItems.get(0).taxRateDisplay).isEqualTo("9%");
        assertThat(result.document.lineItems.get(0).taxAmount).isEqualByComparingTo("92642.20");

        assertThat(result.document.remarks.remark)
                .contains("购方开户银行:")
                .contains("销方开户银行:")
                .contains("合同编号：")
                .contains("收款人:")
                .contains("复核人:");
        assertThat(result.document.buyer.bankName).isNotBlank();
        assertThat(result.document.buyer.bankAccount).isNotBlank();
        assertThat(result.document.seller.bankName).isNotBlank();
        assertThat(result.document.seller.bankAccount).isNotBlank();

        assertThat(result.metadata.fieldSources.get("documentInfo.title").strategy).isEqualTo("layout-anchor");
        assertThat(result.metadata.fieldSources.get("documentInfo.invoiceNumber").strategy).isEqualTo("layout-anchor");
        assertThat(result.metadata.fieldSources.get("documentInfo.issueDate").strategy).isEqualTo("layout-anchor");
        assertThat(result.metadata.fieldSources.get("buyer.name").strategy).isEqualTo("layout-anchor");
        assertThat(result.metadata.fieldSources.get("seller.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(result.metadata.fieldSources.get("totals.amountIncludingTaxUpper").strategy).isEqualTo("layout-anchor");
        assertThat(result.metadata.fieldSources.get("lineItems").strategy).isEqualTo("layout-table");
        assertThat(result.metadata.fieldSources.get("remarks.remark").strategy).isEqualTo("remark-section");

        assertThat(completenessStatus(result, "documentInfo.qrInfo.invoiceCode")).isEqualTo("NOT_VISIBLE");
        assertThat(completenessStatus(result, "remarks.paymentChannel")).isEqualTo("NOT_VISIBLE");
        assertThat(completenessStatus(result, "remarks.transactionNumber")).isEqualTo("NOT_VISIBLE");
        assertThat(result.validation.findings)
                .filteredOn(finding -> "required-common".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey)
                .doesNotContain("seller.name", "seller.taxId", "buyer.name", "buyer.taxId",
                        "totals.amountExcludingTax", "totals.taxAmount", "totals.amountIncludingTax");
        assertThat(result.validation.findings)
                .filteredOn(finding -> "remark-layout-order-rule".equals(finding.ruleId))
                .isEmpty();
        assertThat(result.validation.findings).hasSize(1);
        assertThat(result.validation.findings)
                .filteredOn(finding -> "qr-crc-format".equals(finding.ruleId))
                .singleElement()
                .satisfies(finding -> assertThat(finding.message).contains("证据待补"));
    }

    private LayoutSnapshot extractLayoutSnapshot(PDDocument document) {
        try {
            Class<?> extractorClass = Class.forName("com.zhaofeng.einvoice.core.parser.PdfPageLayoutExtractor");
            var constructor = extractorClass.getDeclaredConstructor();
            constructor.setAccessible(true);
            Object extractor = constructor.newInstance();
            Method method = extractorClass.getDeclaredMethod("extractLayoutSnapshot", PDDocument.class);
            method.setAccessible(true);
            return (LayoutSnapshot) method.invoke(extractor, document);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("调用 PdfPageLayoutExtractor 提取布局失败", ex);
        }
    }

    private String completenessStatus(ParseResult result, String fieldKey) {
        return result.completeness.items.stream()
                .filter(item -> fieldKey.equals(item.fieldKey))
                .map(item -> item.status)
                .findFirst()
                .orElse(null);
    }
}


