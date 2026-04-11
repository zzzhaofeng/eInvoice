package com.zhaofeng.einvoice.core.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.junit.jupiter.api.Test;

import com.zhaofeng.einvoice.core.model.ParseRequestContext;
import com.zhaofeng.einvoice.core.model.ParseResult;
import com.zhaofeng.einvoice.core.model.SourceFormat;
import com.zhaofeng.einvoice.core.testing.TestFontSupport;

class PdfRemarkParsingTest {

    private final InvoiceParsingService service = new InvoiceParsingService();

    @Test
    void shouldParseStructuredRemarkFieldsFromPdfRemarkSection() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "remark-structured.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;
        requestContext.templateId = "base-digital-normal";

        ParseResult result = service.parse(buildRemarkStructuredPdf(), requestContext);

        assertThat(result.document.remarks.remark)
                .contains("\u8d2d\u65b9\u5f00\u6237\u94f6\u884c:BUYER BANK; \u94f6\u884c\u8d26\u53f7:6217000000000000000;");
        assertThat(result.document.remarks.payee).isEqualTo("Payee A");
        assertThat(result.document.remarks.reviewer).isEqualTo("Reviewer A");
        assertThat(result.document.remarks.drawer).isEqualTo("Drawer A");
        assertThat(result.document.parseMetadata.fieldSources.get("remarks.payee").strategy).isEqualTo("remark-section");
        assertThat(result.document.parseMetadata.fieldSources.get("remarks.reviewer").strategy).isEqualTo("remark-section");
        assertThat(result.document.remarks.paymentChannel).isEqualTo("BANK");
        assertThat(result.document.remarks.transactionNumber).isEqualTo("TXN-001");
        assertThat(result.document.additionalInfo.transactionRecords).hasSize(1);
        assertThat(result.document.additionalInfo.transactionRecords.get(0).paymentChannel).isEqualTo("BANK");
        assertThat(result.document.additionalInfo.transactionRecords.get(0).transactionNumber).isEqualTo("TXN-001");
        assertThat(result.document.remarks.bankInfos)
                .extracting(bankInfo -> bankInfo.party, bankInfo -> bankInfo.bankName, bankInfo -> bankInfo.bankAccount)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple("buyer", "BUYER BANK", "6217000000000000000"),
                        org.assertj.core.groups.Tuple.tuple("seller", "SELLER BANK", "6222020202020202"));
        assertThat(result.document.buyer.bankName).isEqualTo("BUYER BANK");
        assertThat(result.document.buyer.bankAccount).isEqualTo("6217000000000000000");
        assertThat(result.document.seller.bankName).isEqualTo("SELLER BANK");
        assertThat(result.document.seller.bankAccount).isEqualTo("6222020202020202");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys("buyer.bankName", "buyer.bankAccount", "seller.bankName", "seller.bankAccount");
        assertThat(result.completeness.items.stream()
                .filter(item -> "remarks.paymentChannel".equals(item.fieldKey))
                .map(item -> item.status)
                .findFirst()
                .orElseThrow()).isEqualTo("PRESENT");
        assertThat(result.completeness.items.stream()
                .filter(item -> "remarks.transactionNumber".equals(item.fieldKey))
                .map(item -> item.status)
                .findFirst()
                .orElseThrow()).isEqualTo("PRESENT");
        assertThat(result.validation.findings)
                .filteredOn(finding -> "remark-layout-order-rule".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldPreferRemarkSectionForPayeeReviewerWithoutColonOnDigitalSpecial() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "digital-special-remark-actors.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;
        requestContext.templateId = "base-digital-special";

        ParseResult result = service.parse(buildPdf(
                "电子发票（增值税专用发票） 发票号码:23442000000000130158",
                "开票日期:2024年01月06日",
                "购 名称:BUYER LTD 销 名称:SELLER LTD",
                "信 统一社会信用代码/纳税人识别号:91310000BUYER00001 信 统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "项目名称",
                "*咨询服务 1 100.00 100.00 13% 13.00",
                "合 计 100.00 13.00",
                "价税合计（大写）壹佰壹拾叁元整 （小写）113.00",
                "购方开户银行:BUYER BANK; 银行账号:6217000000000000000;",
                "销方开户银行:SELLER BANK; 银行账号:6222020202020202;",
                "收款人 Payee A 复核人 Reviewer A",
                "开票人:Drawer A"), requestContext);

        assertThat(result.document.remarks.payee).isEqualTo("Payee A");
        assertThat(result.document.remarks.reviewer).isEqualTo("Reviewer A");
        assertThat(result.document.parseMetadata.fieldSources.get("remarks.payee").strategy).isEqualTo("remark-section");
        assertThat(result.document.parseMetadata.fieldSources.get("remarks.reviewer").strategy)
                .isEqualTo("remark-section");
    }

    @Test
    void shouldResolveRefinedOilPdfProfileAndExtractLabel() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "refined-oil.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09",
                "\u6210\u54c1\u6cb9",
                "\u53d1\u7968\u53f7\u7801:23442000000000130159",
                "\u5f00\u7968\u65e5\u671f:2024\u5e7401\u670806\u65e5",
                "\u9500\u552e\u65b9\u540d\u79f0:SELLER LTD",
                "\u9500\u552e\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91440000SELLER0001",
                "\u8d2d\u4e70\u65b9\u540d\u79f0:BUYER LTD",
                "\u8d2d\u4e70\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91310000BUYER00001",
                "\u9879\u76ee\u540d\u79f0",
                "*\u67f4\u6cb9 1 100.00 100.00 13% 13.00",
                "\u5408\u8ba1 100.00",
                "\u7a0e\u989d 13.00",
                "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5927\u5199\uff09\u58f9\u4f70\u58f9\u62fe\u53c1\u5143\u6574",
                "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5c0f\u5199\uff09113.00",
                "\u5f00\u7968\u4eba:Drawer A"), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-refined-oil");
        assertThat(result.document.documentInfo.label).isEqualTo("\u6210\u54c1\u6cb9");
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("\u6210\u54c1\u6cb9\u53d1\u7968");
        assertThat(result.document.lineItems).hasSize(1);
        assertThat(result.document.parseMetadata.fieldSources).containsKey("documentInfo.invoiceTypeName");
        assertSeparatedPublicFieldLayoutMainPath(result);
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy)
                .isEqualTo("layout-table");
    }

    @Test
    void shouldUseLayoutAnchorsForAgriculturalSalePublicFields() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "agricultural-sale.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09",
                "\u81ea\u4ea7\u519c\u4ea7\u7968\u9500\u552e",
                "\u53d1\u7968\u53f7\u7801:23442000000000130163",
                "\u5f00\u7968\u65e5\u671f:2024\u5e7401\u670806\u65e5",
                "\u9500\u552e\u65b9\u540d\u79f0:SELLER LTD",
                "\u9500\u552e\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91440000SELLER0001",
                "\u8d2d\u4e70\u65b9\u540d\u79f0:BUYER LTD",
                "\u8d2d\u4e70\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91310000BUYER00001",
                "\u9879\u76ee\u540d\u79f0",
                "*\u5c0f\u9ea6 \u578b\u53f7A \u5428 1 100.00 100.00 9% 9.00",
                "\u5408\u8ba1 100.00",
                "\u7a0e\u989d 9.00",
                "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5927\u5199\uff09\u58f9\u4f70\u96f6\u7396\u5143\u6574",
                "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5c0f\u5199\uff09109.00",
                "\u5f00\u7968\u4eba:Drawer A"), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-agricultural-sale");
        assertThat(result.document.documentInfo.label).isEqualTo("\u81ea\u4ea7\u519c\u4ea7\u7968\u9500\u552e");
        assertThat(result.document.lineItems).hasSize(1);
        assertSeparatedPublicFieldLayoutMainPath(result);
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy)
                .isEqualTo("layout-table");
    }

    @Test
    void shouldUseLayoutAnchorsForAgriculturalPurchasePublicFields() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "agricultural-purchase.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09",
                "\u519c\u4ea7\u54c1\u6536\u8d2d",
                "\u53d1\u7968\u53f7\u7801:23442000000000130164",
                "\u5f00\u7968\u65e5\u671f:2024\u5e7401\u670806\u65e5",
                "\u9500\u552e\u65b9\u540d\u79f0:SELLER LTD",
                "\u9500\u552e\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91440000SELLER0001",
                "\u8d2d\u4e70\u65b9\u540d\u79f0:BUYER LTD",
                "\u8d2d\u4e70\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91310000BUYER00001",
                "\u9879\u76ee\u540d\u79f0",
                "*\u9c9c\u7389\u7c73 \u578b\u53f7A \u5428 1 100.00 100.00 9% 9.00",
                "\u5907\u6ce8",
                "\u652f\u4ed8\u6e20\u9053:CASH; \u4ea4\u6613\u5355\u53f7:TXN-AGRI-001;",
                "\u5408\u8ba1 100.00",
                "\u7a0e\u989d 9.00",
                "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5927\u5199\uff09\u58f9\u4f70\u96f6\u7396\u5143\u6574",
                "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5c0f\u5199\uff09109.00",
                "\u5f00\u7968\u4eba:Drawer A"), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-agricultural-purchase");
        assertThat(result.document.documentInfo.label).isEqualTo("\u519c\u4ea7\u54c1\u6536\u8d2d");
        assertThat(result.document.remarks.paymentChannel).isEqualTo("CASH");
        assertThat(result.document.remarks.transactionNumber).isEqualTo("TXN-AGRI-001");
        assertSeparatedPublicFieldLayoutMainPath(result);
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy)
                .isEqualTo("layout-table");
    }

    @Test
    void shouldUseLayoutAnchorsForPhotovoltaicPurchasePublicFields() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "photovoltaic-purchase.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09",
                "\u5149\u4f0f\u6536\u8d2d",
                "\u53d1\u7968\u53f7\u7801:23442000000000130165",
                "\u5f00\u7968\u65e5\u671f:2024\u5e7401\u670806\u65e5",
                "\u9500\u552e\u65b9\u540d\u79f0:SELLER LTD",
                "\u9500\u552e\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91440000SELLER0001",
                "\u8d2d\u4e70\u65b9\u540d\u79f0:BUYER LTD",
                "\u8d2d\u4e70\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91310000BUYER00001",
                "\u9879\u76ee\u540d\u79f0",
                "*\u5149\u4f0f\u7535\u529b \u578b\u53f7A \u5ea6 1 100.00 100.00 9% 9.00",
                "\u5408\u8ba1 100.00",
                "\u7a0e\u989d 9.00",
                "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5927\u5199\uff09\u58f9\u4f70\u96f6\u7396\u5143\u6574",
                "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5c0f\u5199\uff09109.00",
                "\u5f00\u7968\u4eba:Drawer A"), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-photovoltaic-purchase");
        assertThat(result.document.documentInfo.label).isEqualTo("\u5149\u4f0f\u6536\u8d2d");
        assertThat(result.document.lineItems).hasSize(1);
        assertSeparatedPublicFieldLayoutMainPath(result);
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy)
                .isEqualTo("layout-table");
    }

    @Test
    void shouldUseLayoutAnchorsForRareEarthPublicFields() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "rare-earth.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09",
                "XT",
                "\u53d1\u7968\u53f7\u7801:23442000000000130166",
                "\u5f00\u7968\u65e5\u671f:2024\u5e7401\u670806\u65e5",
                "\u9500\u552e\u65b9\u540d\u79f0:SELLER LTD",
                "\u9500\u552e\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91440000SELLER0001",
                "\u8d2d\u4e70\u65b9\u540d\u79f0:BUYER LTD",
                "\u8d2d\u4e70\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91310000BUYER00001",
                "\u9879\u76ee\u540d\u79f0",
                "*\u7a00\u571f\u91d1\u5c5e \u578b\u53f7A \u5428 1 100.00 100.00 9% 9.00",
                "\u5408\u8ba1 100.00",
                "\u7a0e\u989d 9.00",
                "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5927\u5199\uff09\u58f9\u4f70\u96f6\u7396\u5143\u6574",
                "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5c0f\u5199\uff09109.00",
                "\u5f00\u7968\u4eba:Drawer A"), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-rare-earth");
        assertThat(result.document.documentInfo.label).isEqualTo("XT");
        assertThat(result.document.lineItems).hasSize(1);
        assertSeparatedPublicFieldLayoutMainPath(result);
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy)
                .isEqualTo("layout-table");
    }

    @Test
    void shouldResolveDigitalSpecialPdfProfile() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "digital-special.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "\u7535\u5b50\u53d1\u7968\uff08\u589e\u503c\u7a0e\u4e13\u7528\u53d1\u7968\uff09",
                "\u53d1\u7968\u53f7\u7801:23442000000000130158",
                "\u5f00\u7968\u65e5\u671f:2024\u5e7401\u670806\u65e5",
                "\u9500\u552e\u65b9\u540d\u79f0:SELLER LTD",
                "\u9500\u552e\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91440000SELLER0001",
                "\u8d2d\u4e70\u65b9\u540d\u79f0:BUYER LTD",
                "\u8d2d\u4e70\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91310000BUYER00001",
                "\u9879\u76ee\u540d\u79f0",
                "*\u54a8\u8be2\u670d\u52a1 1 100.00 100.00 13% 13.00",
                "\u5408\u8ba1 100.00",
                "\u7a0e\u989d 13.00",
                "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5927\u5199\uff09\u58f9\u4f70\u58f9\u62fe\u53c1\u5143\u6574",
                "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5c0f\u5199\uff09113.00",
                "\u5f00\u7968\u4eba:Drawer A"), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("base-digital-special");
        assertThat(result.document.documentInfo.invoiceTypeName)
                .isEqualTo("\u6570\u5b57\u5316\u7535\u5b50\u53d1\u7968\uff08\u589e\u503c\u7a0e\u4e13\u7528\u53d1\u7968\uff09");
        assertThat(result.document.parseMetadata.fieldSources).containsKey("documentInfo.invoiceTypeName");
    }

    void shouldDeriveSpecialTaxRateDescriptionFromPdfLineItems() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "special-tax-rate.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09",
                "\u53d1\u7968\u53f7\u7801:23442000000000130157",
                "\u5f00\u7968\u65e5\u671f:2024\u5e7401\u670806\u65e5",
                "\u9500\u552e\u65b9\u540d\u79f0:SELLER LTD",
                "\u9500\u552e\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91440000SELLER0001",
                "\u8d2d\u4e70\u65b9\u540d\u79f0:BUYER LTD",
                "\u8d2d\u4e70\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91310000BUYER00001",
                "\u9879\u76ee\u540d\u79f0",
                "*\u54a8\u8be2\u670d\u52a1 \u578b\u53f7A \u9879 1 100.00 100.00 \u514d\u7a0e 0.00",
                "\u5408\u8ba1 100.00",
                "\u7a0e\u989d 0.00",
                "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5927\u5199\uff09\u58f9\u4f70\u5143\u6574",
                "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5c0f\u5199\uff09100.00",
                "\u5f00\u7968\u4eba:Drawer A"), requestContext);

        assertThat(result.document.totals.specialTaxRateDescription).isEqualTo("\u514d\u7a0e");
        assertThat(result.document.parseMetadata.fieldSources).containsKey("totals.specialTaxRateDescription");
    }

    @Test
    void shouldDeriveZeroRateDescriptionFromPdfLineItems() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "zero-rate.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09",
                "\u53d1\u7968\u53f7\u7801:23442000000000130156",
                "\u5f00\u7968\u65e5\u671f:2024\u5e7401\u670806\u65e5",
                "\u9500\u552e\u65b9\u540d\u79f0:SELLER LTD",
                "\u9500\u552e\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91440000SELLER0001",
                "\u8d2d\u4e70\u65b9\u540d\u79f0:BUYER LTD",
                "\u8d2d\u4e70\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91310000BUYER00001",
                "\u9879\u76ee\u540d\u79f0",
                "*\u54a8\u8be2\u670d\u52a1 \u578b\u53f7A \u9879 1 100.00 100.00 0% 0.00",
                "\u5408\u8ba1 100.00",
                "\u7a0e\u989d 0.00",
                "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5927\u5199\uff09\u58f9\u4f70\u5143\u6574",
                "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5c0f\u5199\uff09100.00",
                "\u5f00\u7968\u4eba:Drawer A"), requestContext);

        assertThat(result.document.totals.specialTaxRateDescription).isEqualTo("0税率");
        assertThat(result.document.parseMetadata.fieldSources).containsKey("totals.specialTaxRateDescription");
    }

    @Test
    void shouldParseNonTaxStandardPdfLineItemsWithStarTaxAmount() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "non-tax-standard.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;
        requestContext.templateId = "base-digital-normal";

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "发票号码:23442000000000130155",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "项目名称",
                "*咨询服务 型号A 项 1 100.00 100.00 不征税 *",
                "合计 100.00",
                "税额 *",
                "价税合计（大写）壹佰元整",
                "价税合计（小写）100.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("base-digital-normal");
        assertThat(result.document.lineItems).hasSize(1);
        assertThat(result.document.lineItems.get(0).name).isEqualTo("咨询服务");
        assertThat(result.document.lineItems.get(0).taxRateDisplay).isEqualTo("不征税");
        assertThat(result.document.lineItems.get(0).taxAmount).isNull();
        assertThat(result.document.totals.taxAmount).isNull();
        assertThat(result.document.totals.specialTaxRateDescription).isEqualTo("不征税");
    }

    @Test
    void shouldParseFreightTransportPdfProfile() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "freight-transport.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "货物运输服务",
                "发票号码:23442000000000130155",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "项目名称 单位 数量 单价 金额 税率/征收率 税额",
                "*运输服务 吨 1 100.00 100.00 9% 9.00",
                "运输工具种类 运输工具牌号 起运地 到达地 运输货物名称",
                "汽车 粤B12345 深圳 上海 电子产品",
                "合计 100.00",
                "税额 9.00",
                "价税合计（大写）叁佰贰拾柒元整",
                "价税合计（小写）109.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-freight-transport");
        assertThat(result.document.documentInfo.label).isEqualTo("货物运输服务");
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("货物运输服务发票");
        assertThat(result.document.lineItems).hasSize(1);
        assertThat(result.document.lineItems.get(0).name).isEqualTo("运输服务");
        assertThat(result.document.lineItems.get(0).unit).isEqualTo("吨");
        assertThat(result.document.lineItems.get(0).count).isEqualByComparingTo("1");
        assertThat(result.document.lineItems.get(0).price).isEqualByComparingTo("100.00");
        assertThat(result.document.lineItems.get(0).amount).isEqualByComparingTo("100.00");
        assertThat(result.document.specificInfo.freightServices).hasSize(1);
        assertThat(result.document.specificInfo.freightServices.get(0).typeOfTransportationMeans).isEqualTo("汽车");
        assertThat(result.document.specificInfo.freightServices.get(0).transportationMeansNo).isEqualTo("粤B12345");
        assertThat(result.document.specificInfo.freightServices.get(0).departure).isEqualTo("深圳");
        assertThat(result.document.specificInfo.freightServices.get(0).destination).isEqualTo("上海");
        assertThat(result.document.specificInfo.freightServices.get(0).nameOfGoodsTransported).isEqualTo("电子产品");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKey("specificInfo.freightServices");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.freightServices").strategy)
                .isEqualTo("layout-table");
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy)
                .isEqualTo("layout-table");
    }

    @Test
    void shouldParsePassengerTransportPdfProfile() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "passenger-transport.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "旅客运输服务",
                "发票号码:23442000000000130154",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "项目名称 单价 数量 金额 税率/征收率 税额",
                "*客运服务 100.00 1 100.00 9% 9.00",
                "出行人 有效身份证件号 出行日期 出发地 到达地 等级 交通工具类型",
                "张三 130429********0013 2024-01-06 深圳 北京 二等座 高铁",
                "合计 100.00",
                "税额 9.00",
                "价税合计（大写）壹佰零玖元整",
                "价税合计（小写）109.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-passenger-transport");
        assertThat(result.document.documentInfo.label).isEqualTo("旅客运输服务");
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("旅客运输服务发票");
        assertThat(result.document.lineItems).hasSize(1);
        assertThat(result.document.lineItems.get(0).name).isEqualTo("客运服务");
        assertThat(result.document.lineItems.get(0).count).isEqualByComparingTo("1");
        assertThat(result.document.lineItems.get(0).price).isEqualByComparingTo("100.00");
        assertThat(result.document.lineItems.get(0).amount).isEqualByComparingTo("100.00");
        assertThat(result.document.specificInfo.passengerTransportations).hasSize(1);
        assertThat(result.document.specificInfo.passengerTransportations.get(0).traveler).isEqualTo("张三");
        assertThat(result.document.specificInfo.passengerTransportations.get(0).validIdNumber)
                .isEqualTo("130429********0013");
        assertThat(result.document.specificInfo.passengerTransportations.get(0).travelDate).isEqualTo("2024-01-06");
        assertThat(result.document.specificInfo.passengerTransportations.get(0).departure).isEqualTo("深圳");
        assertThat(result.document.specificInfo.passengerTransportations.get(0).destination).isEqualTo("北京");
        assertThat(result.document.specificInfo.passengerTransportations.get(0).grade).isEqualTo("二等座");
        assertThat(result.document.specificInfo.passengerTransportations.get(0).vehicleType).isEqualTo("高铁");
        assertThat(result.document.parseMetadata.fieldSources).containsKey("specificInfo.passengerTransportations");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.passengerTransportations").strategy)
                .isEqualTo("layout-table");
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy)
                .isEqualTo("layout-table");
    }

    @Test
    void shouldParseTollPdfProfile() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "toll.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "通行费",
                "发票号码:23442000000000130153",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "项目名称 车牌号 车辆类型 通行日期起 通行日期止 金额 税率/征收率 税额",
                "*高速公路通行服务 粤B12345 1类客车 2024-01-06 2024-01-06 100.00 9% 9.00",
                "合计 100.00",
                "税额 9.00",
                "价税合计（大写）壹佰零玖元整",
                "价税合计（小写）109.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-toll");
        assertThat(result.document.documentInfo.label).isEqualTo("通行费");
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("通行费发票");
        assertThat(result.document.lineItems).hasSize(1);
        assertThat(result.document.lineItems.get(0).name).isEqualTo("高速公路通行服务");
        assertThat(result.document.lineItems.get(0).plateNumber).isEqualTo("粤B12345");
        assertThat(result.document.lineItems.get(0).vehicleType).isEqualTo("1类客车");
        assertThat(result.document.lineItems.get(0).travelDateStart).isEqualTo("2024-01-06");
        assertThat(result.document.lineItems.get(0).travelDateEnd).isEqualTo("2024-01-06");
        assertThat(result.document.lineItems.get(0).amount).isEqualByComparingTo("100.00");
        assertThat(result.document.lineItems.get(0).taxRateDisplay).isEqualTo("9%");
        assertThat(result.document.lineItems.get(0).taxAmount).isEqualByComparingTo("9.00");
        assertThat(result.document.parseMetadata.degradedReasons).isEmpty();
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy)
                .isEqualTo("layout-table");
    }

    @Test
    void shouldParseVehicleVesselTaxCollectionPdfProfile() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "vehicle-vessel-tax.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "代收车船税",
                "发票号码:23442000000000130152",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "保险单号:POLICY-001",
                "车牌号/船舶登记号:粤B12345",
                "税款所属期:2023-01 2023-03",
                "代收车船税金额:100.00",
                "滞纳金金额:5.00",
                "金额合计:105.00",
                "车架号:LFV2A2150E1234567",
                "项目名称",
                "*保险服务 型号A 项 1 100.00 100.00 0% 0.00",
                "合计 100.00",
                "税额 0.00",
                "价税合计（大写）壹佰元整",
                "价税合计（小写）100.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-vehicle-vessel-tax-collection");
        assertThat(result.document.documentInfo.label).isEqualTo("代收车船税");
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("代收车船税发票");
        assertThat(result.document.specificInfo.taxationOfVehicleAndVesselUseTax.policyNo).isEqualTo("POLICY-001");
        assertThat(result.document.specificInfo.taxationOfVehicleAndVesselUseTax.classNo).isEqualTo("粤B12345");
        assertThat(result.document.specificInfo.taxationOfVehicleAndVesselUseTax.taxPeriod).isEqualTo("2023-01 2023-03");
        assertThat(result.document.specificInfo.taxationOfVehicleAndVesselUseTax.amount).isEqualByComparingTo("100.00");
        assertThat(result.document.specificInfo.taxationOfVehicleAndVesselUseTax.lateFeeAmount).isEqualByComparingTo("5.00");
        assertThat(result.document.specificInfo.taxationOfVehicleAndVesselUseTax.totalAmount).isEqualByComparingTo("105.00");
        assertThat(result.document.specificInfo.taxationOfVehicleAndVesselUseTax.frameNumber).isEqualTo("LFV2A2150E1234567");
        assertThat(result.document.lineItems).hasSize(1);
        assertThat(result.document.lineItems.get(0).name).isEqualTo("保险服务");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.issueDate").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("seller.name").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("seller.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("buyer.name").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("buyer.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountExcludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.taxAmount").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountIncludingTaxUpper").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("remarks.drawer").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKey("specificInfo.taxationOfVehicleAndVesselUseTax");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.taxationOfVehicleAndVesselUseTax").strategy)
                .isEqualTo("pdf-specific-root");
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy)
                .isEqualTo("layout-table");
        assertThat(result.document.parseMetadata.degradedReasons).isEmpty();
    }

    @Test
    void shouldParseVehicleVesselTaxCollectionPdfProfileWithSpecLabelVariants() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "vehicle-vessel-tax-spec-variants.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "代收车船税",
                "发票号码:23442000000000130159",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "保险单号:POLICY-002",
                "车牌号（船舶登记号）:粤B54321",
                "税款所属期:2024-01 2024-03",
                "代收车船税金额:120.00",
                "滞纳金金额:6.00",
                "金额合计:126.00",
                "车辆识别代码（车架号码）:LFV2A2150E7654321",
                "项目名称",
                "*保险服务 型号B 项 1 120.00 120.00 0% 0.00",
                "合计 120.00",
                "税额 0.00",
                "价税合计（大写）壹佰贰拾元整",
                "价税合计（小写）120.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-vehicle-vessel-tax-collection");
        assertThat(result.document.specificInfo.taxationOfVehicleAndVesselUseTax.classNo).isEqualTo("粤B54321");
        assertThat(result.document.specificInfo.taxationOfVehicleAndVesselUseTax.frameNumber)
                .isEqualTo("LFV2A2150E7654321");
        assertThat(result.document.specificInfo.taxationOfVehicleAndVesselUseTax.taxPeriod)
                .isEqualTo("2024-01 2024-03");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "specificInfo.taxationOfVehicleAndVesselUseTax",
                        "specificInfo.taxationOfVehicleAndVesselUseTax.classNo",
                        "specificInfo.taxationOfVehicleAndVesselUseTax.frameNumber");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.issueDate").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("seller.name").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("seller.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("buyer.name").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("buyer.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountExcludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.taxAmount").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountIncludingTaxUpper").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("remarks.drawer").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.taxationOfVehicleAndVesselUseTax").strategy)
                .isEqualTo("pdf-specific-root");
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy)
                .isEqualTo("layout-table");
        assertThat(result.document.parseMetadata.degradedReasons).isEmpty();
    }

    @Test
    void shouldParseRedInvoiceCoreFieldsFromPdfText() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "red-invoice.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "发票号码:23442000000000130160",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "项目名称",
                "*货物销售 型号A 件 1 -100.00 -100.00 13% -13.00",
                "备注",
                "被红冲蓝字数电发票号码（备注）:23442000000000120001",
                "红字发票信息确认单编号:CN202411270001",
                "合计 -100.00",
                "税额 -13.00",
                "价税合计（大写）负壹佰壹拾叁元整",
                "价税合计（小写）-113.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(result.document.specificInfo.redEInvoice.originalInvoiceCode)
                .isEqualTo("23442000000000120001");
        assertThat(result.document.specificInfo.redEInvoice.creditNoteNumber)
                .isEqualTo("CN202411270001");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "specificInfo.redEInvoice",
                        "specificInfo.redEInvoice.originalInvoiceCode",
                        "specificInfo.redEInvoice.creditNoteNumber");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.redEInvoice").strategy)
                .isEqualTo("pdf-specific-root");
    }

    @Test
    void shouldParseTractorHarvesterPdfProfile() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "tractor-harvester.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "发票号码:23442000000000130152",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "发动机号码:ENG-2024-001",
                "底盘号/机架号:CHS-2024-001",
                "项目名称",
                "*拖拉机销售 型号A 台 1 100.00 100.00 13% 13.00",
                "合计 100.00",
                "税额 13.00",
                "价税合计（大写）壹佰壹拾叁元整",
                "价税合计（小写）113.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-tractor-harvester");
        assertThat(result.document.documentInfo.label).isNull();
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("拖拉机和联合收割机发票");
        assertThat(result.document.specificInfo.tractorAndHarvester.engineCode).isEqualTo("ENG-2024-001");
        assertThat(result.document.specificInfo.tractorAndHarvester.chassisCode).isEqualTo("CHS-2024-001");
        assertThat(result.document.lineItems).hasSize(1);
        assertThat(result.document.lineItems.get(0).name).isEqualTo("拖拉机销售");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.issueDate").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("seller.name").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("seller.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("buyer.name").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("buyer.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountExcludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.taxAmount").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountIncludingTaxUpper").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("remarks.drawer").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "specificInfo.tractorAndHarvester",
                        "specificInfo.tractorAndHarvester.engineCode",
                        "specificInfo.tractorAndHarvester.chassisCode");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.tractorAndHarvester").strategy)
                .isEqualTo("pdf-specific-root");
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy)
                .isEqualTo("layout-table");
        assertThat(result.document.parseMetadata.degradedReasons).isEmpty();
    }

    @Test
    void shouldParseRealEstateLeasePdfProfile() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "real-estate-lease.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "不动产经营租赁服务",
                "发票号码:23442000000000130153",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "不动产地址:深圳市南山区科技园1号",
                "租赁期起止:2024-01-01至2024-12-31",
                "跨地（市）标志:Y",
                "产权证书/不动产权证号:粤(2024)深房权证001",
                "车牌号:粤B88888",
                "项目名称",
                "*租赁服务 粤(2024)深房权证001 平方米 1 100.00 100.00 9% 9.00",
                "备注",
                "收款人:Payee A; 复核人:Reviewer A;",
                "支付渠道:BANK; 交易单号:TXN-LEASE-001;",
                "合计 100.00",
                "税额 9.00",
                "价税合计（大写）壹佰零玖元整",
                "价税合计（小写）109.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-real-estate-lease");
        assertThat(result.document.documentInfo.label).isEqualTo("不动产经营租赁服务");
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("不动产经营租赁服务发票");
        assertThat(result.document.specificInfo.realEstateLease.realEstateAddress).isEqualTo("深圳市南山区科技园1号");
        assertThat(result.document.specificInfo.realEstateLease.leaseTermBeginsAndEnds).isEqualTo("2024-01-01至2024-12-31");
        assertThat(result.document.specificInfo.realEstateLease.crossRegionIdentifier).isEqualTo("Y");
        assertThat(result.document.specificInfo.realEstateLease.realEstateWarrantNumber)
                .isEqualTo("粤(2024)深房权证001");
        assertThat(result.document.specificInfo.realEstateLease.plateNumber).isEqualTo("粤B88888");
        assertThat(result.document.remarks.paymentChannel).isEqualTo("BANK");
        assertThat(result.document.remarks.transactionNumber).isEqualTo("TXN-LEASE-001");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "specificInfo.realEstateLease",
                        "specificInfo.realEstateLease.realEstateAddress",
                        "specificInfo.realEstateLease.leaseTermBeginsAndEnds",
                        "specificInfo.realEstateLease.crossRegionIdentifier",
                        "specificInfo.realEstateLease.realEstateWarrantNumber",
                        "specificInfo.realEstateLease.plateNumber");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.realEstateLease").strategy)
                .isEqualTo("pdf-specific-root");
    }

    @Test
    void shouldParseRealEstateLeasePdfProfileWithSpecLabelVariants() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "real-estate-lease-spec-variants.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "不动产经营租赁服务",
                "发票号码:23442000000000130142",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "不动产地址:深圳市南山区科技园2号",
                "租赁期起止:2024-02-01至2025-01-31",
                "跨地（市）标志:N",
                "产权证书（不动产权证号码）:粤(2024)深房权证002",
                "车牌号:粤B66666",
                "项目名称",
                "*租赁服务 粤(2024)深房权证002 平方米 1 200.00 200.00 9% 18.00",
                "合计 200.00",
                "税额 18.00",
                "价税合计（大写）贰佰壹拾捌元整",
                "价税合计（小写）218.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-real-estate-lease");
        assertThat(result.document.specificInfo.realEstateLease.realEstateAddress).isEqualTo("深圳市南山区科技园2号");
        assertThat(result.document.specificInfo.realEstateLease.leaseTermBeginsAndEnds).isEqualTo("2024-02-01至2025-01-31");
        assertThat(result.document.specificInfo.realEstateLease.crossRegionIdentifier).isEqualTo("N");
        assertThat(result.document.specificInfo.realEstateLease.realEstateWarrantNumber)
                .isEqualTo("粤(2024)深房权证002");
        assertThat(result.document.specificInfo.realEstateLease.plateNumber).isEqualTo("粤B66666");
        assertThat(result.document.lineItems).hasSize(1);
        assertThat(result.document.lineItems.get(0).name).isEqualTo("租赁服务");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "specificInfo.realEstateLease",
                        "specificInfo.realEstateLease.realEstateAddress",
                        "specificInfo.realEstateLease.realEstateWarrantNumber");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.realEstateLease").strategy)
                .isEqualTo("pdf-specific-root");
    }

    @Test
    void shouldPreferLayoutAnchorsForPositionedRealEstateLeaseFields() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "real-estate-lease-positioned.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildRealEstateLeasePositionedPdf(), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-real-estate-lease");
        assertThat(result.document.documentInfo.invoiceNumber).isEqualTo("23442000000000130133");
        assertThat(result.document.seller.name).isEqualTo("SELLER LTD");
        assertThat(result.document.seller.taxId).isEqualTo("91440000SELLER0001");
        assertThat(result.document.buyer.name).isEqualTo("BUYER LTD");
        assertThat(result.document.buyer.taxId).isEqualTo("91310000BUYER00001");
        assertThat(result.document.totals.amountExcludingTax).isEqualByComparingTo("300.00");
        assertThat(result.document.totals.taxAmount).isEqualByComparingTo("27.00");
        assertThat(result.document.totals.amountIncludingTax).isEqualByComparingTo("327.00");
        assertThat(result.document.remarks.drawer).isEqualTo("Drawer A");
        assertThat(result.document.specificInfo.realEstateLease.realEstateAddress).isEqualTo("深圳市南山区科技园 3 号");
        assertThat(result.document.specificInfo.realEstateLease.leaseTermBeginsAndEnds)
                .isEqualTo("2024-03-01至2025-02-28");
        assertThat(result.document.specificInfo.realEstateLease.crossRegionIdentifier).isEqualTo("Y");
        assertThat(result.document.specificInfo.realEstateLease.realEstateWarrantNumber)
                .isEqualTo("粤(2024)深房权证003");
        assertThat(result.document.specificInfo.realEstateLease.plateNumber).isEqualTo("粤B33333");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.realEstateLease.realEstateAddress").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.realEstateLease.leaseTermBeginsAndEnds").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.realEstateLease.crossRegionIdentifier").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.realEstateLease.realEstateWarrantNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.realEstateLease.plateNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.issueDate").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("seller.name").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("seller.taxId").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("buyer.name").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("buyer.taxId").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountExcludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.taxAmount").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountIncludingTaxUpper").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("remarks.drawer").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy)
                .isEqualTo("layout-table");
        assertThat(result.document.parseMetadata.degradedReasons)
                .doesNotContain("不动产经营租赁特定字段未命中布局锚点规则，已降级为文本规则解析")
                .doesNotContain("不动产经营租赁标准明细未命中布局表格规则，已降级为布局区域解析")
                .doesNotContain("不动产经营租赁标准明细未命中布局表格和布局区域规则，已降级为文本行解析");
    }

    @Test
    void shouldParseRealEstateSalePdfProfile() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "real-estate-sale.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "不动产销售服务",
                "发票号码:23442000000000130154",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "不动产单元代码/网签合同备案编号:440305001001GB00001",
                "不动产地址:深圳市南山区科技园1号",
                "土地增值税项目编号:LVAT-001",
                "跨地（市）标志:Y",
                "核定计税价格:980000.00",
                "实际成交含税金额:1090000.00",
                "产权证书/不动产权证号:粤(2024)深房权证001",
                "项目名称",
                "*不动产销售 粤(2024)深房权证001 平方米 1 1000000.00 1000000.00 9% 90000.00",
                "备注",
                "收款人:Payee A; 复核人:Reviewer A;",
                "合计 1000000.00",
                "税额 90000.00",
                "价税合计（大写）壹佰零玖万元整",
                "价税合计（小写）1090000.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-real-estate-sale");
        assertThat(result.document.documentInfo.label).isEqualTo("不动产销售服务");
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("不动产销售服务发票");
        assertThat(result.document.specificInfo.realEstateSales.realEstateUnitNumber)
                .isEqualTo("440305001001GB00001");
        assertThat(result.document.specificInfo.realEstateSales.realEstateAddress).isEqualTo("深圳市南山区科技园1号");
        assertThat(result.document.specificInfo.realEstateSales.landValueAddedTaxProjectNumber).isEqualTo("LVAT-001");
        assertThat(result.document.specificInfo.realEstateSales.crossRegionIdentifier).isEqualTo("Y");
        assertThat(result.document.specificInfo.realEstateSales.approvedTaxPrice).isEqualByComparingTo("980000.00");
        assertThat(result.document.specificInfo.realEstateSales.actualTransactionAmountIncludingTax)
                .isEqualByComparingTo("1090000.00");
        assertThat(result.document.specificInfo.realEstateSales.realEstateWarrantNumber)
                .isEqualTo("粤(2024)深房权证001");
        assertThat(result.document.lineItems).hasSize(1);
        assertThat(result.document.lineItems.get(0).name).isEqualTo("不动产销售");
        assertThat(result.document.lineItems.get(0).model).isEqualTo("粤(2024)深房权证001");
        assertThat(result.document.lineItems.get(0).unit).isEqualTo("平方米");
        assertThat(result.document.lineItems.get(0).taxRateDisplay).isEqualTo("9%");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "specificInfo.realEstateSales",
                        "specificInfo.realEstateSales.realEstateUnitNumber",
                        "specificInfo.realEstateSales.realEstateAddress",
                        "specificInfo.realEstateSales.landValueAddedTaxProjectNumber",
                        "specificInfo.realEstateSales.crossRegionIdentifier",
                        "specificInfo.realEstateSales.approvedTaxPrice",
                        "specificInfo.realEstateSales.actualTransactionAmountIncludingTax",
                        "specificInfo.realEstateSales.realEstateWarrantNumber");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.realEstateSales").strategy)
                .isEqualTo("pdf-specific-root");
    }

    @Test
    void shouldParseRealEstateSalePdfProfileWithSpecLabelVariants() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "real-estate-sale-spec-variants.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "不动产销售服务",
                "发票号码:23442000000000130141",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "不动产单元编码（网签合同编号）:440305001001GB00002",
                "不动产地址:深圳市南山区科技园2号",
                "土地增值税项目编号:LVAT-002",
                "跨地（市）标志:N",
                "核定计税价格:1880000.00",
                "房屋实际成交含税金额:2000000.00",
                "产权证书（不动产权证号码）:粤(2024)深房权证002",
                "项目名称",
                "*不动产销售 粤(2024)深房权证002 平方米 1 1834862.39 1834862.39 9% 165137.61",
                "合计 1834862.39",
                "税额 165137.61",
                "价税合计（大写）贰佰万元整",
                "价税合计（小写）2000000.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-real-estate-sale");
        assertThat(result.document.specificInfo.realEstateSales.realEstateUnitNumber)
                .isEqualTo("440305001001GB00002");
        assertThat(result.document.specificInfo.realEstateSales.realEstateAddress).isEqualTo("深圳市南山区科技园2号");
        assertThat(result.document.specificInfo.realEstateSales.landValueAddedTaxProjectNumber).isEqualTo("LVAT-002");
        assertThat(result.document.specificInfo.realEstateSales.crossRegionIdentifier).isEqualTo("N");
        assertThat(result.document.specificInfo.realEstateSales.approvedTaxPrice).isEqualByComparingTo("1880000.00");
        assertThat(result.document.specificInfo.realEstateSales.actualTransactionAmountIncludingTax)
                .isEqualByComparingTo("2000000.00");
        assertThat(result.document.specificInfo.realEstateSales.realEstateWarrantNumber)
                .isEqualTo("粤(2024)深房权证002");
        assertThat(result.document.lineItems).hasSize(1);
        assertThat(result.document.lineItems.get(0).name).isEqualTo("不动产销售");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "specificInfo.realEstateSales",
                        "specificInfo.realEstateSales.realEstateUnitNumber",
                        "specificInfo.realEstateSales.actualTransactionAmountIncludingTax",
                        "specificInfo.realEstateSales.realEstateWarrantNumber");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.realEstateSales").strategy)
                .isEqualTo("pdf-specific-root");
    }

    @Test
    void shouldPreferLayoutAnchorsForPositionedRealEstateSaleFields() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "real-estate-sale-positioned.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildRealEstateSalePositionedPdf(), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-real-estate-sale");
        assertThat(result.document.documentInfo.invoiceNumber).isEqualTo("23442000000000130134");
        assertThat(result.document.seller.name).isEqualTo("SELLER LTD");
        assertThat(result.document.seller.taxId).isEqualTo("91440000SELLER0001");
        assertThat(result.document.buyer.name).isEqualTo("BUYER LTD");
        assertThat(result.document.buyer.taxId).isEqualTo("91310000BUYER00001");
        assertThat(result.document.totals.amountExcludingTax).isEqualByComparingTo("300.00");
        assertThat(result.document.totals.taxAmount).isEqualByComparingTo("27.00");
        assertThat(result.document.totals.amountIncludingTax).isEqualByComparingTo("327.00");
        assertThat(result.document.remarks.drawer).isEqualTo("Drawer A");
        assertThat(result.document.specificInfo.realEstateSales.realEstateUnitNumber)
                .isEqualTo("440305001001GB00003");
        assertThat(result.document.specificInfo.realEstateSales.realEstateAddress).isEqualTo("深圳市南山区科技园 3 号");
        assertThat(result.document.specificInfo.realEstateSales.landValueAddedTaxProjectNumber).isEqualTo("LVAT-003");
        assertThat(result.document.specificInfo.realEstateSales.crossRegionIdentifier).isEqualTo("N");
        assertThat(result.document.specificInfo.realEstateSales.approvedTaxPrice).isEqualByComparingTo("2880000.00");
        assertThat(result.document.specificInfo.realEstateSales.actualTransactionAmountIncludingTax)
                .isEqualByComparingTo("3000000.00");
        assertThat(result.document.specificInfo.realEstateSales.realEstateWarrantNumber)
                .isEqualTo("粤(2024)深房权证003");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.realEstateSales.realEstateUnitNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.realEstateSales.realEstateAddress").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.realEstateSales.landValueAddedTaxProjectNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.realEstateSales.crossRegionIdentifier").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.realEstateSales.approvedTaxPrice").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.realEstateSales.actualTransactionAmountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.realEstateSales.realEstateWarrantNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.issueDate").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("seller.name").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("seller.taxId").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("buyer.name").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("buyer.taxId").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountExcludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.taxAmount").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountIncludingTaxUpper").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("remarks.drawer").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy)
                .isEqualTo("layout-table");
        assertThat(result.document.parseMetadata.degradedReasons)
                .doesNotContain("不动产销售特定字段未命中布局锚点规则，已降级为文本规则解析")
                .doesNotContain("不动产销售标准明细未命中布局表格规则，已降级为布局区域解析")
                .doesNotContain("不动产销售标准明细未命中布局表格和布局区域规则，已降级为文本行解析");
    }

    @Test
    void shouldParseDifferentialTaxationPdfProfileFromRemarkAndDerivedSalesIncludingTax() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "differential-taxation.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "差额征税-差额开票",
                "发票号码:23442000000000130140",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "项目名称",
                "*经纪代理服务 型号A 项 1 91.15 91.15 13% 11.85",
                "备注",
                "差额征税扣除额:10.00。",
                "合计 91.15",
                "税额 11.85",
                "价税合计（大写）壹佰零叁元整",
                "价税合计（小写）103.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-differential-taxation");
        assertThat(result.document.documentInfo.label).isEqualTo("差额征税-差额开票");
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("差额征税发票");
        assertThat(result.document.specificInfo.differentialTaxation.deduction).isEqualByComparingTo("10.00");
        assertThat(result.document.specificInfo.differentialTaxation.salesIncludingTax).isEqualByComparingTo("113.00");
        assertThat(result.document.totals.specialTaxRateDescription).isEqualTo("差额征税-差额开票");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.issueDate").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("seller.name").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("seller.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("buyer.name").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("buyer.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountExcludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.taxAmount").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountIncludingTaxUpper").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("remarks.drawer").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "specificInfo.differentialTaxation",
                        "specificInfo.differentialTaxation.deduction",
                        "specificInfo.differentialTaxation.salesIncludingTax");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.differentialTaxation").strategy)
                .isEqualTo("pdf-specific-root");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.differentialTaxation.salesIncludingTax").strategy)
                .isEqualTo("differential-derived");
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy)
                .isEqualTo("layout-table");
        assertThat(result.document.parseMetadata.degradedReasons).isEmpty();
        assertThat(result.validation.findings)
                .filteredOn(finding -> "differential-tax-line-tax-formula".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldParseMedicalOutpatientPdfProfile() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "medical-outpatient.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "医疗服务（门诊）",
                "发票号码:23442000000000130155",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "业务流水号:BIZ-OP-001",
                "门诊号:OP-001",
                "就诊时间:2024-01-06 10:11:12",
                "医疗机构类型代码:01",
                "医保类型代码:02",
                "医保编号:YB-001",
                "性别:1",
                "医保统筹基金支付金额:10.00",
                "其他支付:20.00",
                "个人账户支付:30.00",
                "个人现金支付:40.00",
                "个人自付:5.00",
                "个人自费:4.00",
                "患者姓名:张三",
                "患者身份证件类型:01",
                "患者身份证件号码:TESTPATIENT-OP-001",
                "项目名称 费用明细 单位 数量 金额 税额 其他",
                "门诊检查 检查费 次 2 100.00 0.00 西药",
                "省市自定义要素序号 省市自定义要素名称 省市自定义要素内容",
                "1 医保统筹区 深圳市南山区",
                "明细序号 其他 费用明细 贯标码",
                "1 西药 西药费 MIIS-OP-001",
                "备注",
                "收款人:Payee A; 复核人:Reviewer A;",
                "合计 100.00",
                "税额 0.00",
                "价税合计（大写）壹佰元整",
                "价税合计（小写）100.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-medical-outpatient");
        assertThat(result.document.documentInfo.label).isEqualTo("医疗服务（门诊）");
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("医疗服务（门诊）发票");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.bizCode).isEqualTo("BIZ-OP-001");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.patientNumber).isEqualTo("OP-001");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.medicalDate).isEqualTo("2024-01-06 10:11:12");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.orgType).isEqualTo("01");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.medicalInsuranceType).isEqualTo("02");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.medicalInsuranceId).isEqualTo("YB-001");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.gender).isEqualTo("1");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.fundPayAmount).isEqualByComparingTo("10.00");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.selfpaymentCost).isEqualByComparingTo("4.00");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.patientName).isEqualTo("张三");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.patientIdType).isEqualTo("01");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.patientIdNumber)
                .isEqualTo("TESTPATIENT-OP-001");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.invoiceDetails).hasSize(1);
        assertThat(result.document.specificInfo.medicalServiceOutpatient.invoiceDetails.get(0).itemName)
                .isEqualTo("门诊检查");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.invoiceDetails.get(0).costDetails)
                .isEqualTo("检查费");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.invoiceDetails.get(0).unit)
                .isEqualTo("次");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.invoiceDetails.get(0).quantityDisplay)
                .isEqualTo("2");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.invoiceDetails.get(0).quantity)
                .isEqualByComparingTo("2");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.invoiceDetails.get(0).amount)
                .isEqualByComparingTo("100.00");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.invoiceDetails.get(0).taxAmount)
                .isEqualByComparingTo("0.00");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.invoiceDetails.get(0).other)
                .isEqualTo("西药");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.provinceCustomElements).hasSize(1);
        assertThat(result.document.specificInfo.medicalServiceOutpatient.provinceCustomElements.get(0).serialNumber)
                .isEqualTo("1");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.provinceCustomElements.get(0).name)
                .isEqualTo("医保统筹区");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.provinceCustomElements.get(0).content)
                .isEqualTo("深圳市南山区");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.otherDetails).hasSize(1);
        assertThat(result.document.specificInfo.medicalServiceOutpatient.otherDetails.get(0).detailSerialNumber)
                .isEqualTo("1");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.otherDetails.get(0).other)
                .isEqualTo("西药");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.otherDetails.get(0).costDetails)
                .isEqualTo("西药费");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.otherDetails.get(0).miisCode)
                .isEqualTo("MIIS-OP-001");
        assertThat(result.document.lineItems).isEmpty();
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "specificInfo.medicalServiceOutpatient",
                        "specificInfo.medicalServiceOutpatient.bizCode",
                        "specificInfo.medicalServiceOutpatient.patientNumber",
                        "specificInfo.medicalServiceOutpatient.medicalDate",
                        "specificInfo.medicalServiceOutpatient.orgType",
                        "specificInfo.medicalServiceOutpatient.medicalInsuranceType",
                        "specificInfo.medicalServiceOutpatient.medicalInsuranceId",
                        "specificInfo.medicalServiceOutpatient.gender",
                        "specificInfo.medicalServiceOutpatient.fundPayAmount",
                        "specificInfo.medicalServiceOutpatient.selfpaymentCost",
                        "specificInfo.medicalServiceOutpatient.patientName",
                        "specificInfo.medicalServiceOutpatient.patientIdType",
                        "specificInfo.medicalServiceOutpatient.patientIdNumber",
                        "specificInfo.medicalServiceOutpatient.invoiceDetails",
                        "specificInfo.medicalServiceOutpatient.provinceCustomElements",
                        "specificInfo.medicalServiceOutpatient.otherDetails");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.medicalServiceOutpatient").strategy)
                .isEqualTo("pdf-specific-root");
        assertThat(result.document.parseMetadata.fieldSources
                .get("specificInfo.medicalServiceOutpatient.invoiceDetails").strategy)
                .isEqualTo("template-lines");
        assertThat(result.document.parseMetadata.fieldSources
                .get("specificInfo.medicalServiceOutpatient.provinceCustomElements").strategy)
                .isEqualTo("template-lines");
        assertThat(result.document.parseMetadata.fieldSources
                .get("specificInfo.medicalServiceOutpatient.otherDetails").strategy)
                .isEqualTo("template-lines");
        assertThat(result.document.parseMetadata.degradedReasons)
                .contains("门诊发票明细未命中共享布局表格规则，已降级为兼容解析")
                .contains("门诊省市自定义要素未命中共享布局表格规则，已降级为兼容解析")
                .contains("门诊其他明细未命中共享布局表格规则，已降级为兼容解析");
    }

    @Test
    void shouldParseMedicalOutpatientPdfProfileWithSpecAmountLabelVariants() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "medical-outpatient-spec-amount-variants.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "医疗服务（门诊）",
                "发票号码:23442000000000130157",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "业务流水号:BIZ-OP-002",
                "门诊号:OP-002",
                "就诊时间:2024-01-06 11:12:13",
                "医疗机构类型:01",
                "医保类型:02",
                "医保编号:YB-OP-002",
                "性别:2",
                "医保统筹基金支付金额:12.34",
                "其他支付金额:23.45",
                "个人账户支付金额:34.56",
                "个人现金支付金额:45.67",
                "个人自付金额:5.67",
                "个人自费金额:4.56",
                "患者姓名:张三",
                "患者身份证件类型:01",
                "患者身份证件号码:TESTPATIENT-OP-002",
                "项目名称 费用明细 单位 数量 金额 税额 其他",
                "门诊检查 检查费 次 1 100.00 0.00 西药",
                "合计 100.00",
                "税额 0.00",
                "价税合计（大写）壹佰元整",
                "价税合计（小写）100.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-medical-outpatient");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.orgType).isEqualTo("01");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.medicalInsuranceType).isEqualTo("02");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.fundPayAmount)
                .isEqualByComparingTo("12.34");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.otherPayAmount)
                .isEqualByComparingTo("23.45");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.accountPayAmount)
                .isEqualByComparingTo("34.56");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.ownPayAmount)
                .isEqualByComparingTo("45.67");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.selfpaymentAmount)
                .isEqualByComparingTo("5.67");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.selfpaymentCost)
                .isEqualByComparingTo("4.56");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "specificInfo.medicalServiceOutpatient.orgType",
                        "specificInfo.medicalServiceOutpatient.medicalInsuranceType",
                        "specificInfo.medicalServiceOutpatient.fundPayAmount",
                        "specificInfo.medicalServiceOutpatient.otherPayAmount",
                        "specificInfo.medicalServiceOutpatient.accountPayAmount",
                        "specificInfo.medicalServiceOutpatient.ownPayAmount",
                        "specificInfo.medicalServiceOutpatient.selfpaymentAmount",
                        "specificInfo.medicalServiceOutpatient.selfpaymentCost");
    }

    @Test
    void shouldParseMedicalOutpatientInvoiceDetailsFromPositionedColumns() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "medical-outpatient-positioned-details.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildMedicalOutpatientPositionedDetailsPdf(), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-medical-outpatient");
        assertThat(result.document.documentInfo.title).isEqualTo("\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09");
        assertThat(result.document.documentInfo.invoiceNumber).isEqualTo("23442000000000130160");
        assertThat(result.document.documentInfo.issueDate).isEqualTo("2024\u5e7401\u670806\u65e5");
        assertThat(result.document.seller.name).isEqualTo("SELLER LTD");
        assertThat(result.document.seller.taxId).isEqualTo("91440000SELLER0001");
        assertThat(result.document.buyer.name).isEqualTo("BUYER LTD");
        assertThat(result.document.buyer.taxId).isEqualTo("91310000BUYER00001");
        assertThat(result.document.totals.amountExcludingTax).isEqualByComparingTo("100.00");
        assertThat(result.document.totals.taxAmount).isEqualByComparingTo("0.00");
        assertThat(result.document.totals.amountIncludingTaxUpper).isEqualTo("\u58f9\u4f70\u5143\u6574");
        assertThat(result.document.totals.amountIncludingTax).isEqualByComparingTo("100.00");
        assertThat(result.document.remarks.drawer).isEqualTo("Drawer A");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.invoiceDetails).hasSize(1);
        assertThat(result.document.specificInfo.medicalServiceOutpatient.invoiceDetails.get(0).itemName)
                .isEqualTo("\u95e8\u8bca\u68c0\u67e5");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.invoiceDetails.get(0).costDetails)
                .isEqualTo("\u68c0\u67e5\u8d39");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.invoiceDetails.get(0).unit)
                .isEqualTo("\u6b21");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.invoiceDetails.get(0).quantityDisplay)
                .isEqualTo("2");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.invoiceDetails.get(0).quantity)
                .isEqualByComparingTo("2");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.invoiceDetails.get(0).amount)
                .isEqualByComparingTo("100.00");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.invoiceDetails.get(0).taxAmount)
                .isEqualByComparingTo("0.00");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.invoiceDetails.get(0).other)
                .isEqualTo("\u897f\u836f");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.provinceCustomElements).hasSize(1);
        assertThat(result.document.specificInfo.medicalServiceOutpatient.provinceCustomElements.get(0).serialNumber)
                .isEqualTo("1");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.provinceCustomElements.get(0).name)
                .isEqualTo("\u533b\u4fdd\u7edf\u7b79\u533a");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.provinceCustomElements.get(0).content)
                .isEqualTo("\u6df1\u5733\u5e02\u5357\u5c71\u533a");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.otherDetails).hasSize(1);
        assertThat(result.document.specificInfo.medicalServiceOutpatient.otherDetails.get(0).detailSerialNumber)
                .isEqualTo("1");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.otherDetails.get(0).other)
                .isEqualTo("\u897f\u836f");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.otherDetails.get(0).costDetails)
                .isEqualTo("\u897f\u836f\u8d39");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.otherDetails.get(0).miisCode)
                .isEqualTo("MIIS-OP-002");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.issueDate").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("seller.name").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("seller.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("buyer.name").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("buyer.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountExcludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.taxAmount").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountIncludingTaxUpper").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("remarks.drawer").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources
                .get("specificInfo.medicalServiceOutpatient.invoiceDetails").strategy)
                .isEqualTo("layout-table");
        assertThat(result.document.parseMetadata.fieldSources
                .get("specificInfo.medicalServiceOutpatient.provinceCustomElements").strategy)
                .isEqualTo("layout-table");
        assertThat(result.document.parseMetadata.fieldSources
                .get("specificInfo.medicalServiceOutpatient.otherDetails").strategy)
                .isEqualTo("layout-table");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.medicalServiceOutpatient").strategy)
                .isEqualTo("pdf-specific-root");
        assertThat(result.document.parseMetadata.degradedReasons)
                .doesNotContain("门诊发票明细未命中共享布局表格规则，已降级为兼容解析")
                .doesNotContain("门诊省市自定义要素未命中共享布局表格规则，已降级为兼容解析")
                .doesNotContain("门诊其他明细未命中共享布局表格规则，已降级为兼容解析");
    }

    @Test
    void shouldParseMedicalInpatientPdfProfile() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "medical-inpatient.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "医疗服务（住院）",
                "发票号码:23442000000000130156",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "业务流水号:BIZ-IP-001",
                "病历号:CASE-001",
                "住院号:IP-001",
                "住院科别:内科",
                "住院时间起:20240101",
                "住院时间止:20240106",
                "预缴金额:10.00",
                "补缴金额:20.00",
                "退费金额:3.00",
                "医疗机构类型代码:01",
                "医保类型代码:02",
                "医保编号:YB-002",
                "性别:1",
                "医保统筹基金支付金额:30.00",
                "其他支付金额:40.00",
                "个人账户支付金额:50.00",
                "个人现金支付金额:60.00",
                "个人自付金额:7.00",
                "个人自费金额:8.00",
                "患者姓名:李四",
                "患者身份证件类型:01",
                "患者身份证件号码:TESTPATIENT-IP-001",
                "交款人:李四",
                "收款单位:示例市第一医院",
                "项目名称 金额 税额 备注 项目名称 金额 税额 备注",
                "西药费 50.00 0.00 乙类 床位费 50.00 0.00 甲类",
                "省市自定义要素序号 省市自定义要素名称 省市自定义要素内容",
                "1 床位等级 单人间",
                "明细序号 备注",
                "1 出院结算说明",
                "住院收费明细序号 住院发票明细序号 费用明细 单位 数量 金额 税额 税率 贯标码 备注",
                "1 1 西药费 次 2 50.00 0.00 0% MIIS-IP-001 乙类",
                "备注",
                "收款人:Payee A; 复核人:Reviewer A;",
                "合计 100.00",
                "税额 0.00",
                "价税合计（大写）壹佰元整",
                "价税合计（小写）100.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-medical-inpatient");
        assertThat(result.document.documentInfo.label).isEqualTo("医疗服务（住院）");
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("医疗服务（住院）发票");
        assertThat(result.document.specificInfo.medicalServicesInpatient.bizCode).isEqualTo("BIZ-IP-001");
        assertThat(result.document.specificInfo.medicalServicesInpatient.caseNumber).isEqualTo("CASE-001");
        assertThat(result.document.specificInfo.medicalServicesInpatient.hospitalizationNumber).isEqualTo("IP-001");
        assertThat(result.document.specificInfo.medicalServicesInpatient.departmentName).isEqualTo("内科");
        assertThat(result.document.specificInfo.medicalServicesInpatient.inHospitalDate).isEqualTo("20240101");
        assertThat(result.document.specificInfo.medicalServicesInpatient.outHospitalDate).isEqualTo("20240106");
        assertThat(result.document.specificInfo.medicalServicesInpatient.prepayAmount).isEqualByComparingTo("10.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.rechargeAmount).isEqualByComparingTo("20.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.refundAmount).isEqualByComparingTo("3.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.orgType).isEqualTo("01");
        assertThat(result.document.specificInfo.medicalServicesInpatient.medicalInsuranceType).isEqualTo("02");
        assertThat(result.document.specificInfo.medicalServicesInpatient.medicalInsuranceId).isEqualTo("YB-002");
        assertThat(result.document.specificInfo.medicalServicesInpatient.gender).isEqualTo("1");
        assertThat(result.document.specificInfo.medicalServicesInpatient.fundPayAmount).isEqualByComparingTo("30.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.otherPayAmount).isEqualByComparingTo("40.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.accountPayAmount).isEqualByComparingTo("50.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.ownPayAmount).isEqualByComparingTo("60.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.selfpaymentAmount).isEqualByComparingTo("7.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.selfpaymentCost).isEqualByComparingTo("8.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.patientName).isEqualTo("李四");
        assertThat(result.document.specificInfo.medicalServicesInpatient.patientIdType).isEqualTo("01");
        assertThat(result.document.specificInfo.medicalServicesInpatient.patientIdNumber)
                .isEqualTo("TESTPATIENT-IP-001");
        assertThat(result.document.specificInfo.medicalServicesInpatient.payerParty).isEqualTo("李四");
        assertThat(result.document.specificInfo.medicalServicesInpatient.payee).isEqualTo("示例市第一医院");
        assertThat(result.document.specificInfo.medicalServicesInpatient.invoiceDetails).hasSize(2);
        assertThat(result.document.specificInfo.medicalServicesInpatient.invoiceDetails.get(0).serialNumber)
                .isEqualTo("1");
        assertThat(result.document.specificInfo.medicalServicesInpatient.invoiceDetails.get(0).itemName)
                .isEqualTo("西药费");
        assertThat(result.document.specificInfo.medicalServicesInpatient.invoiceDetails.get(0).amount)
                .isEqualByComparingTo("50.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.invoiceDetails.get(0).taxAmount)
                .isEqualByComparingTo("0.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.invoiceDetails.get(0).remark)
                .isEqualTo("乙类");
        assertThat(result.document.specificInfo.medicalServicesInpatient.invoiceDetails.get(1).serialNumber)
                .isEqualTo("2");
        assertThat(result.document.specificInfo.medicalServicesInpatient.invoiceDetails.get(1).itemName)
                .isEqualTo("床位费");
        assertThat(result.document.specificInfo.medicalServicesInpatient.invoiceDetails.get(1).amount)
                .isEqualByComparingTo("50.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.invoiceDetails.get(1).taxAmount)
                .isEqualByComparingTo("0.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.invoiceDetails.get(1).remark)
                .isEqualTo("甲类");
        assertThat(result.document.specificInfo.medicalServicesInpatient.provinceCustomElements).hasSize(1);
        assertThat(result.document.specificInfo.medicalServicesInpatient.provinceCustomElements.get(0).content)
                .isEqualTo("单人间");
        assertThat(result.document.specificInfo.medicalServicesInpatient.otherDetails).hasSize(1);
        assertThat(result.document.specificInfo.medicalServicesInpatient.otherDetails.get(0).serialNumber)
                .isEqualTo("1");
        assertThat(result.document.specificInfo.medicalServicesInpatient.otherDetails.get(0).remark)
                .isEqualTo("出院结算说明");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails).hasSize(1);
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).hospitalizationChargesDetailedSerialNumber)
                .isEqualTo("1");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).hospitalInvoiceDetailsSerialNumber)
                .isEqualTo("1");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).costDetails)
                .isEqualTo("西药费");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).meaUnits)
                .isEqualTo("次");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).quantityDisplay)
                .isEqualTo("2");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).quantityValueDisplay)
                .isEqualTo("2");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).quantity)
                .isEqualByComparingTo("2");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).amount)
                .isEqualByComparingTo("50.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).comTaxAm)
                .isEqualByComparingTo("0.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).taxRateDisplay)
                .isEqualTo("0%");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).miisCode)
                .isEqualTo("MIIS-IP-001");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).remark)
                .isEqualTo("乙类");
        assertThat(result.document.lineItems).isEmpty();
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "specificInfo.medicalServicesInpatient",
                        "specificInfo.medicalServicesInpatient.bizCode",
                        "specificInfo.medicalServicesInpatient.caseNumber",
                        "specificInfo.medicalServicesInpatient.hospitalizationNumber",
                        "specificInfo.medicalServicesInpatient.departmentName",
                        "specificInfo.medicalServicesInpatient.inHospitalDate",
                        "specificInfo.medicalServicesInpatient.outHospitalDate",
                        "specificInfo.medicalServicesInpatient.prepayAmount",
                        "specificInfo.medicalServicesInpatient.rechargeAmount",
                        "specificInfo.medicalServicesInpatient.refundAmount",
                        "specificInfo.medicalServicesInpatient.orgType",
                        "specificInfo.medicalServicesInpatient.medicalInsuranceType",
                        "specificInfo.medicalServicesInpatient.medicalInsuranceId",
                        "specificInfo.medicalServicesInpatient.gender",
                        "specificInfo.medicalServicesInpatient.fundPayAmount",
                        "specificInfo.medicalServicesInpatient.otherPayAmount",
                        "specificInfo.medicalServicesInpatient.accountPayAmount",
                        "specificInfo.medicalServicesInpatient.ownPayAmount",
                        "specificInfo.medicalServicesInpatient.selfpaymentAmount",
                        "specificInfo.medicalServicesInpatient.selfpaymentCost",
                        "specificInfo.medicalServicesInpatient.patientName",
                        "specificInfo.medicalServicesInpatient.patientIdType",
                        "specificInfo.medicalServicesInpatient.patientIdNumber",
                        "specificInfo.medicalServicesInpatient.payerParty",
                        "specificInfo.medicalServicesInpatient.payee",
                        "specificInfo.medicalServicesInpatient.invoiceDetails",
                        "specificInfo.medicalServicesInpatient.provinceCustomElements",
                        "specificInfo.medicalServicesInpatient.otherDetails",
                        "specificInfo.medicalServicesInpatient.feeDetails");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.medicalServicesInpatient").strategy)
                .isEqualTo("pdf-specific-root");
        assertThat(result.document.parseMetadata.fieldSources
                .get("specificInfo.medicalServicesInpatient.invoiceDetails").strategy)
                .isEqualTo("layout-table");
        assertThat(result.document.parseMetadata.fieldSources
                .get("specificInfo.medicalServicesInpatient.provinceCustomElements").strategy)
                .isEqualTo("template-lines");
        assertThat(result.document.parseMetadata.fieldSources
                .get("specificInfo.medicalServicesInpatient.otherDetails").strategy)
                .isEqualTo("template-lines");
        assertThat(result.document.parseMetadata.fieldSources
                .get("specificInfo.medicalServicesInpatient.feeDetails").strategy)
                .isEqualTo("template-lines");
        assertThat(result.document.parseMetadata.degradedReasons)
                .contains("住院省市自定义要素未命中共享布局表格规则，已降级为兼容解析")
                .contains("住院其他明细未命中共享布局表格规则，已降级为兼容解析")
                .contains("住院收费清单页未命中共享布局表格规则，已降级为兼容解析")
                .doesNotContain("住院发票明细未命中共享布局表格规则，已降级为兼容解析");
    }

    @Test
    void shouldParseMedicalInpatientPdfProfileWithSpecAmountLabelVariants() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "medical-inpatient-spec-amount-variants.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "医疗服务（住院）",
                "发票号码:23442000000000130158",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "业务流水号:BIZ-IP-002",
                "病历号:CASE-002",
                "住院号:IP-002",
                "住院科别:外科",
                "住院时间起:20240201",
                "住院时间止:20240205",
                "预缴金额:100.00",
                "补缴金额:20.00",
                "退费金额:3.00",
                "医疗机构类型:03",
                "医保类型:05",
                "医保编号:YB-IP-002",
                "性别:2",
                "医保统筹基金支付:30.00",
                "其他支付:40.00",
                "个人账户支付:50.00",
                "个人现金支付:60.00",
                "个人自付:7.00",
                "个人自费:8.00",
                "患者姓名:李四",
                "患者身份证件类型:01",
                "患者身份证件号码:TESTPATIENT-IP-002",
                "交款人:李四",
                "收款单位:示例市第一医院",
                "项目名称 金额 税额 备注 项目名称 金额 税额 备注",
                "西药费 50.00 0.00 乙类 床位费 50.00 0.00 甲类",
                "合计 100.00",
                "税额 0.00",
                "价税合计（大写）壹佰元整",
                "价税合计（小写）100.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-medical-inpatient");
        assertThat(result.document.specificInfo.medicalServicesInpatient.orgType).isEqualTo("03");
        assertThat(result.document.specificInfo.medicalServicesInpatient.medicalInsuranceType).isEqualTo("05");
        assertThat(result.document.specificInfo.medicalServicesInpatient.fundPayAmount)
                .isEqualByComparingTo("30.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.otherPayAmount)
                .isEqualByComparingTo("40.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.accountPayAmount)
                .isEqualByComparingTo("50.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.ownPayAmount)
                .isEqualByComparingTo("60.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.selfpaymentAmount)
                .isEqualByComparingTo("7.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.selfpaymentCost)
                .isEqualByComparingTo("8.00");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "specificInfo.medicalServicesInpatient.orgType",
                        "specificInfo.medicalServicesInpatient.medicalInsuranceType",
                        "specificInfo.medicalServicesInpatient.fundPayAmount");
    }

    @Test
    void shouldParseMedicalInpatientFeeDetailPageAcrossPdfPages() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "medical-inpatient-fee-pages.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPagedPdf(
                new String[] {
                        "电子发票（普通发票）",
                        "医疗服务（住院）",
                        "发票号码:23442000000000130157",
                        "开票日期:2024年01月06日",
                        "销售方名称:SELLER LTD",
                        "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                        "购买方名称:BUYER LTD",
                        "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                        "业务流水号:BIZ-IP-002",
                        "病历号:CASE-002",
                        "住院号:IP-002",
                        "住院时间起:20240101",
                        "住院时间止:20240106",
                        "患者姓名:王五",
                        "收款单位:示例市第一医院",
                        "合计 100.00",
                        "税额 0.00",
                        "价税合计（大写）壹佰元整",
                        "价税合计（小写）100.00",
                        "开票人:Drawer A"
                },
                new String[] {
                        "收款单位 示例市第一医院",
                        "费用明细 数量/单位 金额（元） 税额 备注",
                        "西药费 2/次 50.00 0.00 乙类",
                        "床位费 1 天 50.00 0.00 甲类",
                        "小计 100.00 0.00",
                        "收款单位 示例市第一医院 共2页 第2页"
                }), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-medical-inpatient");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails).hasSize(2);
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).costDetails)
                .isEqualTo("西药费");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).quantityDisplay)
                .isEqualTo("2/次");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).quantityValueDisplay)
                .isEqualTo("2");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).quantity)
                .isEqualByComparingTo("2");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).meaUnits)
                .isEqualTo("次");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).amount)
                .isEqualByComparingTo("50.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).comTaxAm)
                .isEqualByComparingTo("0.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).taxRateDisplay)
                .isNull();
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).miisCode)
                .isNull();
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).remark)
                .isEqualTo("乙类");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(1).costDetails)
                .isEqualTo("床位费");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(1).quantityDisplay)
                .isEqualTo("1 天");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(1).quantityValueDisplay)
                .isEqualTo("1");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(1).quantity)
                .isEqualByComparingTo("1");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(1).meaUnits)
                .isEqualTo("天");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(1).amount)
                .isEqualByComparingTo("50.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(1).remark)
                .isEqualTo("甲类");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKey("specificInfo.medicalServicesInpatient.feeDetails");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.medicalServicesInpatient.feeDetails").strategy)
                .isEqualTo("template-lines");
        assertThat(result.document.parseMetadata.degradedReasons)
                .contains("住院收费清单页未命中共享布局表格规则，已降级为兼容解析");
    }

    @Test
    void shouldParseMedicalInpatientFeeDetailPageFromPositionedColumns() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "medical-inpatient-positioned-fee.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildMedicalInpatientPositionedFeePdf(), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-medical-inpatient");
        assertThat(result.document.documentInfo.title).isEqualTo("\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09");
        assertThat(result.document.documentInfo.invoiceNumber).isEqualTo("23442000000000130159");
        assertThat(result.document.documentInfo.issueDate).isEqualTo("2024\u5e7401\u670806\u65e5");
        assertThat(result.document.seller.name).isEqualTo("SELLER LTD");
        assertThat(result.document.seller.taxId).isEqualTo("91440000SELLER0001");
        assertThat(result.document.buyer.name).isEqualTo("BUYER LTD");
        assertThat(result.document.buyer.taxId).isEqualTo("91310000BUYER00001");
        assertThat(result.document.totals.amountExcludingTax).isEqualByComparingTo("100.00");
        assertThat(result.document.totals.taxAmount).isEqualByComparingTo("0.00");
        assertThat(result.document.totals.amountIncludingTaxUpper).isEqualTo("\u58f9\u4f70\u5143\u6574");
        assertThat(result.document.totals.amountIncludingTax).isEqualByComparingTo("100.00");
        assertThat(result.document.remarks.drawer).isEqualTo("Drawer A");
        assertThat(result.document.specificInfo.medicalServicesInpatient.invoiceDetails).hasSize(2);
        assertThat(result.document.specificInfo.medicalServicesInpatient.invoiceDetails.get(0).serialNumber)
                .isEqualTo("1");
        assertThat(result.document.specificInfo.medicalServicesInpatient.invoiceDetails.get(0).itemName)
                .isEqualTo("\u897f\u836f\u8d39");
        assertThat(result.document.specificInfo.medicalServicesInpatient.invoiceDetails.get(0).amount)
                .isEqualByComparingTo("50.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.invoiceDetails.get(0).taxAmount)
                .isEqualByComparingTo("0.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.invoiceDetails.get(0).remark)
                .isEqualTo("\u4e59\u7c7b");
        assertThat(result.document.specificInfo.medicalServicesInpatient.invoiceDetails.get(1).serialNumber)
                .isEqualTo("2");
        assertThat(result.document.specificInfo.medicalServicesInpatient.invoiceDetails.get(1).itemName)
                .isEqualTo("\u5e8a\u4f4d\u8d39");
        assertThat(result.document.specificInfo.medicalServicesInpatient.invoiceDetails.get(1).amount)
                .isEqualByComparingTo("50.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.invoiceDetails.get(1).taxAmount)
                .isEqualByComparingTo("0.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.invoiceDetails.get(1).remark)
                .isEqualTo("\u7532\u7c7b");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails).hasSize(2);
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).costDetails)
                .isEqualTo("\u897f\u836f\u8d39");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).quantityDisplay)
                .isEqualTo("2 \u6b21");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).quantityValueDisplay)
                .isEqualTo("2");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).quantity)
                .isEqualByComparingTo("2");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).meaUnits)
                .isEqualTo("\u6b21");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).amount)
                .isEqualByComparingTo("50.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).comTaxAm)
                .isEqualByComparingTo("0.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).remark)
                .isEqualTo("\u4e59\u7c7b");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(1).costDetails)
                .isEqualTo("\u5e8a\u4f4d\u8d39");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(1).quantityDisplay)
                .isEqualTo("1/\u5929");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(1).quantityValueDisplay)
                .isEqualTo("1");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(1).quantity)
                .isEqualByComparingTo("1");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(1).meaUnits)
                .isEqualTo("\u5929");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(1).amount)
                .isEqualByComparingTo("50.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(1).comTaxAm)
                .isEqualByComparingTo("0.00");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(1).remark)
                .isEqualTo("\u7532\u7c7b");
        assertThat(result.document.specificInfo.medicalServicesInpatient.provinceCustomElements).hasSize(1);
        assertThat(result.document.specificInfo.medicalServicesInpatient.provinceCustomElements.get(0).serialNumber)
                .isEqualTo("1");
        assertThat(result.document.specificInfo.medicalServicesInpatient.provinceCustomElements.get(0).name)
                .isEqualTo("\u533b\u4fdd\u7edf\u7b79\u533a");
        assertThat(result.document.specificInfo.medicalServicesInpatient.provinceCustomElements.get(0).content)
                .isEqualTo("\u6df1\u5733\u5e02\u5357\u5c71\u533a");
        assertThat(result.document.specificInfo.medicalServicesInpatient.otherDetails).hasSize(1);
        assertThat(result.document.specificInfo.medicalServicesInpatient.otherDetails.get(0).serialNumber)
                .isEqualTo("1");
        assertThat(result.document.specificInfo.medicalServicesInpatient.otherDetails.get(0).remark)
                .isEqualTo("\u51fa\u9662\u7ed3\u7b97\u8bf4\u660e");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.issueDate").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("seller.name").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("seller.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("buyer.name").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("buyer.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountExcludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.taxAmount").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountIncludingTaxUpper").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("remarks.drawer").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources
                .get("specificInfo.medicalServicesInpatient.invoiceDetails").strategy)
                .isEqualTo("layout-table");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.medicalServicesInpatient.feeDetails").strategy)
                .isEqualTo("layout-table");
        assertThat(result.document.parseMetadata.fieldSources
                .get("specificInfo.medicalServicesInpatient.provinceCustomElements").strategy)
                .isEqualTo("layout-table");
        assertThat(result.document.parseMetadata.fieldSources
                .get("specificInfo.medicalServicesInpatient.otherDetails").strategy)
                .isEqualTo("layout-table");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.medicalServicesInpatient").strategy)
                .isEqualTo("pdf-specific-root");
        assertThat(result.document.parseMetadata.degradedReasons)
                .doesNotContain("住院发票明细未命中共享布局表格规则，已降级为兼容解析")
                .doesNotContain("住院省市自定义要素未命中共享布局表格规则，已降级为兼容解析")
                .doesNotContain("住院其他明细未命中共享布局表格规则，已降级为兼容解析")
                .doesNotContain("住院收费清单页未命中共享布局表格规则，已降级为兼容解析");
    }

    @Test
    void shouldParseTobaccoPdfProfileWithoutVisibleLabel() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "tobacco.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "发票号码:23442000000000130157",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "项目名称",
                "*卷烟A 软包 条 1 100.00 100.00 13% 13.00",
                "备注",
                "收款人:Payee A; 复核人:Reviewer A;",
                "合计 100.00",
                "税额 13.00",
                "价税合计（大写）壹佰壹拾叁元整",
                "价税合计（小写）113.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-tobacco");
        assertThat(result.document.documentInfo.label).isNull();
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("卷烟发票");
        assertThat(result.document.lineItems).hasSize(1);
        assertThat(result.document.lineItems.get(0).name).isEqualTo("卷烟A");
        assertThat(result.validation.findings)
                .filteredOn(finding -> "label-rule".equals(finding.ruleId))
                .isEmpty();
        assertThat(result.document.parseMetadata.fieldSources).containsKey("documentInfo.invoiceTypeName");
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy)
                .isEqualTo("layout-table");
        assertSeparatedPublicFieldLayoutMainPath(result);
    }

    @Test
    void shouldAutoResolveTobaccoPdfProfileFromCigarKeyword() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "tobacco-cigar.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "发票号码:23442000000000130139",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "项目名称",
                "*雪茄烟A 木盒 盒 1 100.00 100.00 13% 13.00",
                "备注",
                "收款人:Payee A; 复核人:Reviewer A;",
                "合计 100.00",
                "税额 13.00",
                "价税合计（大写）壹佰壹拾叁元整",
                "价税合计（小写）113.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-tobacco");
        assertThat(result.document.documentInfo.label).isNull();
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("卷烟发票");
        assertThat(result.document.lineItems).hasSize(1);
        assertThat(result.document.lineItems.get(0).name).isEqualTo("雪茄烟A");
    }

    @Test
    void shouldParseElectronicTobaccoPdfProfileWithoutVisibleLabel() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "electronic-tobacco.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "发票号码:23442000000000130158",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "项目名称",
                "*电子烟弹 型号A 盒 1 100.00 100.00 13% 13.00",
                "备注",
                "收款人:Payee A; 复核人:Reviewer A;",
                "合计 100.00",
                "税额 13.00",
                "价税合计（大写）壹佰壹拾叁元整",
                "价税合计（小写）113.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-electronic-tobacco");
        assertThat(result.document.documentInfo.label).isNull();
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("电子烟发票");
        assertThat(result.document.lineItems).hasSize(1);
        assertThat(result.document.lineItems.get(0).name).isEqualTo("电子烟弹");
        assertThat(result.validation.findings)
                .filteredOn(finding -> "label-rule".equals(finding.ruleId))
                .isEmpty();
        assertThat(result.document.parseMetadata.fieldSources).containsKey("documentInfo.invoiceTypeName");
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy)
                .isEqualTo("layout-table");
        assertSeparatedPublicFieldLayoutMainPath(result);
    }

    @Test
    void shouldAutoResolveElectronicTobaccoPdfProfileFromCartridgeKeyword() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "electronic-tobacco-cartridge.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "发票号码:23442000000000130138",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "项目名称",
                "*烟弹A 薄荷味 盒 1 100.00 100.00 13% 13.00",
                "备注",
                "收款人:Payee A; 复核人:Reviewer A;",
                "合计 100.00",
                "税额 13.00",
                "价税合计（大写）壹佰壹拾叁元整",
                "价税合计（小写）113.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-electronic-tobacco");
        assertThat(result.document.documentInfo.label).isNull();
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("电子烟发票");
        assertThat(result.document.lineItems).hasSize(1);
        assertThat(result.document.lineItems.get(0).name).isEqualTo("烟弹A");
    }

    @Test
    void shouldNotAutoResolveTobaccoProfileWithoutVisibleKeywords() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "generic-no-tobacco-keyword.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "发票号码:23442000000000130159",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "项目名称",
                "*普通商品A 型号A 件 1 100.00 100.00 13% 13.00",
                "备注",
                "收款人:Payee A; 复核人:Reviewer A;",
                "合计 100.00",
                "税额 13.00",
                "价税合计（大写）壹佰壹拾叁元整",
                "价税合计（小写）113.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("base-digital-normal");
        assertThat(result.document.documentInfo.invoiceTypeName).isNotEqualTo("卷烟发票");
    }

    @Test
    void shouldAllowExplicitTobaccoTemplateIdWithoutVisibleKeywords() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "generic-explicit-tobacco.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;
        requestContext.templateId = "digital-tobacco";

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "发票号码:23442000000000130160",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "项目名称",
                "*普通商品A 型号A 件 1 100.00 100.00 13% 13.00",
                "备注",
                "收款人:Payee A; 复核人:Reviewer A;",
                "合计 100.00",
                "税额 13.00",
                "价税合计（大写）壹佰壹拾叁元整",
                "价税合计（小写）113.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-tobacco");
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("卷烟发票");
    }

    @Test
    void shouldNotAutoResolveElectronicTobaccoProfileWithoutVisibleKeywords() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "generic-no-electronic-tobacco-keyword.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "发票号码:23442000000000130161",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "项目名称",
                "*普通商品B 型号B 件 1 100.00 100.00 13% 13.00",
                "备注",
                "收款人:Payee A; 复核人:Reviewer A;",
                "合计 100.00",
                "税额 13.00",
                "价税合计（大写）壹佰壹拾叁元整",
                "价税合计（小写）113.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("base-digital-normal");
        assertThat(result.document.documentInfo.invoiceTypeName).isNotEqualTo("电子烟发票");
    }

    @Test
    void shouldAllowExplicitElectronicTobaccoTemplateIdWithoutVisibleKeywords() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "generic-explicit-electronic-tobacco.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;
        requestContext.templateId = "digital-electronic-tobacco";

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "发票号码:23442000000000130162",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "项目名称",
                "*普通商品B 型号B 件 1 100.00 100.00 13% 13.00",
                "备注",
                "收款人:Payee A; 复核人:Reviewer A;",
                "合计 100.00",
                "税额 13.00",
                "价税合计（大写）壹佰壹拾叁元整",
                "价税合计（小写）113.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-electronic-tobacco");
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("电子烟发票");
    }

    @Test
    void shouldNotAutoResolveTobaccoProfileFromSellerOrRemarkKeywordOnly() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "generic-weak-context-tobacco.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "发票号码:23442000000000130163",
                "开票日期:2024年01月06日",
                "销售方名称:卷烟配送中心",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "项目名称",
                "*普通包装箱 型号A 件 1 100.00 100.00 13% 13.00",
                "备注",
                "卷烟配送服务说明，不构成商品标签识别依据",
                "收款人:Payee A; 复核人:Reviewer A;",
                "合计 100.00",
                "税额 13.00",
                "价税合计（大写）壹佰壹拾叁元整",
                "价税合计（小写）113.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("base-digital-normal");
        assertThat(result.document.documentInfo.invoiceTypeName).isNotEqualTo("卷烟发票");
    }

    @Test
    void shouldNotAutoResolveElectronicTobaccoProfileFromSellerOrRemarkKeywordOnly() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "generic-weak-context-electronic-tobacco.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "发票号码:23442000000000130164",
                "开票日期:2024年01月06日",
                "销售方名称:电子烟展示服务中心",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "项目名称",
                "*普通包装盒 型号B 件 1 100.00 100.00 13% 13.00",
                "备注",
                "电子烟陈列道具租赁说明，不构成商品标签识别依据",
                "收款人:Payee A; 复核人:Reviewer A;",
                "合计 100.00",
                "税额 13.00",
                "价税合计（大写）壹佰壹拾叁元整",
                "价税合计（小写）113.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("base-digital-normal");
        assertThat(result.document.documentInfo.invoiceTypeName).isNotEqualTo("电子烟发票");
    }

    @Test
    void shouldParseConstructionServicePdfProfile() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "construction-service.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "建筑服务",
                "发票号码:23442000000000130137",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "土地增值税项目编号:LVAT-003",
                "跨地（市）标志:Y",
                "项目名称 建筑服务发生地 建筑项目名称 金额 税率/征收率 税额",
                "*建筑劳务 深圳市南山区科技园一期 保障房一期 100.00 9% 9.00",
                "*建筑劳务 深圳市福田区安居工程 保障房二期 200.00 9% 18.00",
                "合计 300.00",
                "税额 27.00",
                "价税合计（大写）壹佰零玖元整",
                "价税合计（小写）327.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-construction-service");
        assertThat(result.document.documentInfo.label).isEqualTo("建筑服务");
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("建筑服务发票");
        assertThat(result.document.documentInfo.title).isEqualTo("电子发票（普通发票）");
        assertThat(result.document.documentInfo.invoiceNumber).isEqualTo("23442000000000130137");
        assertThat(result.document.documentInfo.issueDate).isEqualTo("2024年01月06日");
        assertThat(result.document.seller.name).isEqualTo("SELLER LTD");
        assertThat(result.document.seller.taxId).isEqualTo("91440000SELLER0001");
        assertThat(result.document.buyer.name).isEqualTo("BUYER LTD");
        assertThat(result.document.buyer.taxId).isEqualTo("91310000BUYER00001");
        assertThat(result.document.totals.amountExcludingTax).isEqualByComparingTo("300.00");
        assertThat(result.document.totals.taxAmount).isEqualByComparingTo("27.00");
        assertThat(result.document.totals.amountIncludingTaxUpper).isEqualTo("壹佰零玖元整");
        assertThat(result.document.totals.amountIncludingTax).isEqualByComparingTo("327.00");
        assertThat(result.document.remarks.drawer).isEqualTo("Drawer A");
        assertThat(result.document.specificInfo.constructionServices.occurredSite).isEqualTo("深圳市南山区科技园一期");
        assertThat(result.document.specificInfo.constructionServices.itemName).isEqualTo("保障房一期");
        assertThat(result.document.specificInfo.constructionServices.landValueAddedTaxProjectNumber)
                .isEqualTo("LVAT-003");
        assertThat(result.document.specificInfo.constructionServices.crossRegionIdentifier).isEqualTo("Y");
        assertThat(result.document.specificInfo.constructionServices.details).hasSize(2);
        assertThat(result.document.specificInfo.constructionServices.details.get(0).name).isEqualTo("建筑劳务");
        assertThat(result.document.specificInfo.constructionServices.details.get(0).occurredSite)
                .isEqualTo("深圳市南山区科技园一期");
        assertThat(result.document.specificInfo.constructionServices.details.get(0).itemName).isEqualTo("保障房一期");
        assertThat(result.document.specificInfo.constructionServices.details.get(0).amount)
                .isEqualByComparingTo("100.00");
        assertThat(result.document.specificInfo.constructionServices.details.get(1).occurredSite)
                .isEqualTo("深圳市福田区安居工程");
        assertThat(result.document.specificInfo.constructionServices.details.get(1).itemName).isEqualTo("保障房二期");
        assertThat(result.document.specificInfo.constructionServices.details.get(1).amount)
                .isEqualByComparingTo("200.00");
        assertThat(result.document.lineItems).hasSize(2);
        assertThat(result.document.lineItems.get(0).name).isEqualTo("建筑劳务");
        assertThat(result.document.lineItems.get(0).amount).isEqualByComparingTo("100.00");
        assertThat(result.document.lineItems.get(0).taxRateDisplay).isEqualTo("9%");
        assertThat(result.document.lineItems.get(0).taxAmount).isEqualByComparingTo("9.00");
        assertThat(result.document.lineItems.get(1).amount).isEqualByComparingTo("200.00");
        assertThat(result.document.lineItems.get(1).taxAmount).isEqualByComparingTo("18.00");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "specificInfo.constructionServices",
                        "specificInfo.constructionServices.details",
                        "specificInfo.constructionServices.details.name",
                        "specificInfo.constructionServices.details.occurredSite",
                        "specificInfo.constructionServices.details.itemName",
                        "specificInfo.constructionServices.details.amount",
                        "specificInfo.constructionServices.details.taxRate",
                        "specificInfo.constructionServices.details.taxRateDisplay",
                        "specificInfo.constructionServices.details.taxAmount",
                        "specificInfo.constructionServices.occurredSite",
                        "specificInfo.constructionServices.itemName",
                        "specificInfo.constructionServices.landValueAddedTaxProjectNumber",
                        "specificInfo.constructionServices.crossRegionIdentifier");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.issueDate").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("seller.name").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("seller.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("buyer.name").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("buyer.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountExcludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.taxAmount").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountIncludingTaxUpper").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("remarks.drawer").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.constructionServices").strategy)
                .isEqualTo("pdf-specific-root");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.constructionServices.details").strategy)
                .isEqualTo("layout-table");
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy)
                .isEqualTo("layout-table");
        assertThat(result.document.parseMetadata.degradedReasons).isEmpty();
        assertThat(result.completeness.items.stream()
                .filter(item -> "specificInfo.constructionServices.details".equals(item.fieldKey))
                .map(item -> item.status)
                .findFirst()
                .orElseThrow()).isEqualTo("PRESENT");
        assertThat(result.completeness.items.stream()
                .filter(item -> "specificInfo.constructionServices.details.occurredSite".equals(item.fieldKey))
                .map(item -> item.status)
                .findFirst()
                .orElseThrow()).isEqualTo("PRESENT");
        assertThat(result.completeness.items.stream()
                .filter(item -> "specificInfo.constructionServices.details.amount".equals(item.fieldKey))
                .map(item -> item.status)
                .findFirst()
                .orElseThrow()).isEqualTo("PRESENT");
        assertThat(result.validation.findings)
                .filteredOn(finding -> "construction-service-field-format".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldParseRailwayPdfProfileIntoHeaderInvoiceTypeFields() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "railway.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（铁路电子客票）",
                "发票号码:23442000000000130136",
                "开票日期:2024年01月06日",
                "销售方名称:RAILWAY CO",
                "购买方名称:TRAVELER A",
                "价税合计（小写）100.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-railway");
        assertThat(result.document.documentInfo.title).isEqualTo("电子发票（铁路电子客票）");
        assertThat(result.document.documentInfo.eInvoiceTypeCode).isEqualTo("01");
        assertThat(result.document.documentInfo.eInvoiceTypeName).isEqualTo("电子发票");
        assertThat(result.document.documentInfo.generalOrSpecialVatCode).isEqualTo("05");
        assertThat(result.document.documentInfo.generalOrSpecialVatName).isEqualTo("铁路电子客票");
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("铁路电子客票");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "documentInfo.eInvoiceTypeCode",
                        "documentInfo.eInvoiceTypeName",
                        "documentInfo.generalOrSpecialVatCode",
                        "documentInfo.generalOrSpecialVatName",
                        "documentInfo.invoiceTypeName");
        assertThat(result.document.lineItems).isEmpty();
        assertThat(result.document.parseMetadata.fieldSources.keySet())
                .noneMatch(fieldKey -> fieldKey.startsWith("specificInfo."));
        assertThat(result.validation.findings)
                .filteredOn(finding -> "header-invoice-type-dictionary".equals(finding.ruleId)
                        || "specific-element-type-match".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldParseCivilAviationPdfProfileIntoHeaderInvoiceTypeFields() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "civil-aviation.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（航空运输客票电子行程单）",
                "发票号码:23442000000000130135",
                "开票日期:2024年01月06日",
                "销售方名称:AIRLINE CO",
                "购买方名称:TRAVELER B",
                "价税合计（小写）1200.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-civil-aviation");
        assertThat(result.document.documentInfo.title).isEqualTo("电子发票（航空运输客票电子行程单）");
        assertThat(result.document.documentInfo.eInvoiceTypeCode).isEqualTo("01");
        assertThat(result.document.documentInfo.eInvoiceTypeName).isEqualTo("电子发票");
        assertThat(result.document.documentInfo.generalOrSpecialVatCode).isEqualTo("06");
        assertThat(result.document.documentInfo.generalOrSpecialVatName).isEqualTo("航空运输客票电子行程单");
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("航空运输客票电子行程单");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "documentInfo.eInvoiceTypeCode",
                        "documentInfo.eInvoiceTypeName",
                        "documentInfo.generalOrSpecialVatCode",
                        "documentInfo.generalOrSpecialVatName",
                        "documentInfo.invoiceTypeName");
        assertThat(result.document.lineItems).isEmpty();
        assertThat(result.document.parseMetadata.fieldSources.keySet())
                .noneMatch(fieldKey -> fieldKey.startsWith("specificInfo."));
        assertThat(result.validation.findings)
                .filteredOn(finding -> "header-invoice-type-dictionary".equals(finding.ruleId)
                        || "specific-element-type-match".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldKeepRailwayProfileHeaderOnlyWhenDetailLikeTextAppears() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "railway-detail-like.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（铁路电子客票）",
                "发票号码:23442000000000130134",
                "开票日期:2024年01月06日",
                "销售方名称:RAILWAY CO",
                "购买方名称:TRAVELER A",
                "乘车日期:2024年01月07日",
                "出发站:武汉站 到达站:北京西站 车次:G101",
                "席别:二等座",
                "价税合计（小写）100.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-railway");
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("铁路电子客票");
        assertThat(result.document.lineItems).isEmpty();
        assertThat(result.document.parseMetadata.fieldSources.keySet())
                .noneMatch(fieldKey -> fieldKey.startsWith("specificInfo.") || fieldKey.startsWith("lineItems."));
    }

    @Test
    void shouldKeepCivilAviationProfileHeaderOnlyWhenDetailLikeTextAppears() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "civil-aviation-detail-like.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（航空运输客票电子行程单）",
                "发票号码:23442000000000130133",
                "开票日期:2024年01月06日",
                "销售方名称:AIRLINE CO",
                "购买方名称:TRAVELER B",
                "旅客姓名:TRAVELER B 航班号:CA1234",
                "出发地:武汉 到达地:北京 座位等级:经济舱",
                "起飞日期:2024年01月08日",
                "价税合计（小写）1200.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-civil-aviation");
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("航空运输客票电子行程单");
        assertThat(result.document.lineItems).isEmpty();
        assertThat(result.document.parseMetadata.fieldSources.keySet())
                .noneMatch(fieldKey -> fieldKey.startsWith("specificInfo.") || fieldKey.startsWith("lineItems."));
    }

    @Test
    void shouldParseScrapProductPurchasePdfProfile() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "scrap-product-purchase.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPdf(
                "电子发票（普通发票）",
                "报废产品收购",
                "发票号码:23442000000000130152",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "项目名称",
                "*废钢 型号A 吨 1 100.00 100.00 免税 0.00",
                "备注",
                "自然人应在开票次年1月1日-3月31日自行办理经营所得汇算清缴和汇总申报",
                "收款人:Payee A; 复核人:Reviewer A;",
                "支付渠道:CASH; 交易单号:TXN-SCRAP-001;",
                "合计 100.00",
                "税额 0.00",
                "价税合计（大写）壹佰元整",
                "价税合计（小写）100.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-scrap-product-purchase");
        assertThat(result.document.documentInfo.label).isEqualTo("报废产品收购");
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("报废产品收购发票");
        assertThat(result.document.remarks.paymentChannel).isEqualTo("CASH");
        assertThat(result.document.remarks.transactionNumber).isEqualTo("TXN-SCRAP-001");
        assertThat(result.document.totals.specialTaxRateDescription).isEqualTo("免税");
        assertThat(result.document.remarks.remark)
                .contains("自然人应在开票次年1月1日-3月31日自行办理经营所得汇算清缴和汇总申报");
        assertThat(result.document.parseMetadata.fieldSources.keySet())
                .noneMatch(fieldKey -> fieldKey.startsWith("specificInfo."));
        assertThat(result.document.specificInfo.raw).isEmpty();
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy)
                .isEqualTo("layout-table");
        assertSeparatedPublicFieldLayoutMainPath(result);
    }

    @Test
    void shouldParseStandardLineItemsAcrossPdfPages() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "multi-page-standard.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;
        requestContext.templateId = "base-digital-normal";

        ParseResult result = service.parse(buildPagedPdf(
                new String[] {
                        "电子发票（普通发票）",
                        "发票号码:23442000000000130151",
                        "开票日期:2024年01月06日",
                        "销售方名称:SELLER LTD",
                        "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                        "购买方名称:BUYER LTD",
                        "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                        "项目名称",
                        "*咨询服务 型号A 项 1 100.00 100.00 13% 13.00",
                        "备注",
                        "第一页备注",
                        "开票人:Drawer A"
                },
                new String[] {
                        "电子发票（普通发票）",
                        "项目名称",
                        "*培训服务 型号B 项 2 50.00 100.00 13% 13.00",
                        "合计 200.00",
                        "税额 26.00",
                        "价税合计（大写）贰佰贰拾陆元整",
                        "价税合计（小写）226.00",
                        "开票人:Drawer A"
                }), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("base-digital-normal");
        assertThat(result.document.lineItems).hasSize(2);
        assertThat(result.document.lineItems.get(0).serialNumber).isEqualTo("1");
        assertThat(result.document.lineItems.get(0).name).isEqualTo("咨询服务");
        assertThat(result.document.lineItems.get(1).serialNumber).isEqualTo("2");
        assertThat(result.document.lineItems.get(1).name).isEqualTo("培训服务");
        assertThat(result.document.totals.amountIncludingTax).isEqualByComparingTo("226.00");
    }

    @Test
    void shouldUseLayoutMainPathForBaseDigitalNormalWhenLayoutAssetsMatch() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "base-normal-layout.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;
        requestContext.templateId = "base-digital-normal";

        ParseResult result = service.parse(buildBaseNormalPositionedPdf(), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("base-digital-normal");
        assertThat(result.metadata.layoutProfileId).isEqualTo("base-digital-normal");
        assertThat(result.metadata.extractionMode).isEqualTo("pdf-layout");
        assertThat(result.document.parseMetadata.degradedReasons).isEmpty();
        assertThat(result.document.documentInfo.invoiceTypeCode).isEqualTo("02");
        assertThat(result.document.documentInfo.generalOrSpecialVatCode).isEqualTo("02");
        assertThat(result.document.documentInfo.invoiceNumber).isEqualTo("23442000000000130188");
        assertThat(result.document.lineItems).hasSize(1);
        assertThat(result.document.lineItems.get(0).name).isEqualTo("咨询服务");
        assertThat(result.document.lineItems.get(0).model).isEqualTo("型号A");
        assertThat(result.document.remarks.remark).contains("购方开户银行:BUYER BANK");
        assertThat(result.document.remarks.paymentChannel).isEqualTo("BANK");
        assertThat(result.document.remarks.transactionNumber).isEqualTo("TXN-BASE-NORMAL-001");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy)
                .isEqualTo("layout-table");
        assertThat(result.document.parseMetadata.fieldSources.get("remarks.remark").strategy)
                .isEqualTo("remark-section");
    }

    @Test
    void shouldUseLayoutMainPathForBaseDigitalNormalCombinedFamilyLayout() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "base-normal-combined-layout.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;
        requestContext.templateId = "base-digital-normal";

        ParseResult result = service.parse(buildBaseNormalCombinedLayoutPdf(), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("base-digital-normal");
        assertThat(result.metadata.layoutProfileId).isEqualTo("base-digital-normal");
        assertThat(result.metadata.extractionMode).isEqualTo("pdf-layout");
        assertThat(result.document.parseMetadata.degradedReasons).isEmpty();
        assertThat(result.document.documentInfo.invoiceNumber).isEqualTo("24412000000990000001");
        assertThat(result.document.documentInfo.issueDate).isEqualTo("2024\u5e7408\u670816\u65e5");
        assertThat(result.document.buyer.name).isEqualTo("\u793a\u4f8b\u91c7\u8d2d\u4f01\u4e1aA");
        assertThat(result.document.buyer.taxId).isEqualTo("TAXIDBUYER000001A");
        assertThat(result.document.seller.name).isEqualTo("\u793a\u4f8b\u9500\u552e\u5546\u6237B");
        assertThat(result.document.seller.taxId).isEqualTo("TAXIDSELLER00001B");
        assertThat(result.document.totals.amountExcludingTax).isEqualByComparingTo("261.39");
        assertThat(result.document.totals.taxAmount).isEqualByComparingTo("2.61");
        assertThat(result.document.totals.amountIncludingTax).isEqualByComparingTo("264.00");
        assertThat(result.document.totals.amountIncludingTaxUpper).isEqualTo("\u8d30\u4f70\u9646\u62fe\u8086\u5706\u6574");
        assertThat(result.document.remarks.payee).isEqualTo("\u674e\u679c");
        assertThat(result.document.remarks.reviewer).isEqualTo("\u674e\u6653");
        assertThat(result.document.remarks.drawer).isEqualTo("\u848b\u6653\u7490");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("buyer.name").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("buyer.taxId").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("seller.name").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("seller.taxId").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountExcludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.taxAmount").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountIncludingTaxUpper").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("remarks.payee").strategy)
                .isEqualTo("remark-section");
        assertThat(result.document.parseMetadata.fieldSources.get("remarks.reviewer").strategy)
                .isEqualTo("remark-section");
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy)
                .isEqualTo("layout-table");
    }

    @Test
    void shouldParseFreightTransportAcrossPdfPages() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "multi-page-freight.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPagedPdf(
                new String[] {
                        "电子发票（普通发票）",
                        "货物运输服务",
                        "发票号码:23442000000000130150",
                        "开票日期:2024年01月06日",
                        "销售方名称:SELLER LTD",
                        "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                        "购买方名称:BUYER LTD",
                        "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                        "项目名称 单位 数量 单价 金额 税率/征收率 税额",
                        "*运输服务 吨 1 100.00 100.00 9% 9.00",
                        "开票人:Drawer A"
                },
                new String[] {
                        "电子发票（普通发票）",
                        "货物运输服务",
                        "项目名称",
                        "运输工具种类 运输工具牌号 起运地 到达地 运输货物名称",
                        "汽车 粤B12345 深圳 上海 电子产品",
                        "合计 100.00",
                        "税额 9.00",
                        "价税合计（大写）壹佰零玖元整",
                        "价税合计（小写）109.00",
                        "开票人:Drawer A"
                }), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-freight-transport");
        assertThat(result.document.lineItems).hasSize(1);
        assertThat(result.document.lineItems.get(0).name).isEqualTo("运输服务");
        assertThat(result.document.specificInfo.freightServices).hasSize(1);
        assertThat(result.document.specificInfo.freightServices.get(0).typeOfTransportationMeans).isEqualTo("汽车");
        assertThat(result.document.specificInfo.freightServices.get(0).transportationMeansNo).isEqualTo("粤B12345");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.freightServices").strategy)
                .isEqualTo("layout-table");
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy)
                .isEqualTo("layout-table");
    }

    @Test
    void shouldParsePassengerTransportAcrossPdfPages() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "multi-page-passenger.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPagedPdf(
                new String[] {
                        "电子发票（普通发票）",
                        "旅客运输服务",
                        "发票号码:23442000000000130149",
                        "开票日期:2024年01月06日",
                        "销售方名称:SELLER LTD",
                        "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                        "购买方名称:BUYER LTD",
                        "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                        "项目名称 单价 数量 金额 税率/征收率 税额",
                        "*客运服务 100.00 1 100.00 9% 9.00",
                        "开票人:Drawer A"
                },
                new String[] {
                        "电子发票（普通发票）",
                        "旅客运输服务",
                        "项目名称",
                        "出行人 有效身份证件号 出行日期 出发地 到达地 等级 交通工具类型",
                        "张三 130429********0013 2024-01-06 深圳 北京 二等座 高铁",
                        "合计 100.00",
                        "税额 9.00",
                        "价税合计（大写）壹佰零玖元整",
                        "价税合计（小写）109.00",
                        "开票人:Drawer A"
                }), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-passenger-transport");
        assertThat(result.document.lineItems).hasSize(1);
        assertThat(result.document.lineItems.get(0).name).isEqualTo("客运服务");
        assertThat(result.document.specificInfo.passengerTransportations).hasSize(1);
        assertThat(result.document.specificInfo.passengerTransportations.get(0).traveler).isEqualTo("张三");
        assertThat(result.document.specificInfo.passengerTransportations.get(0).vehicleType).isEqualTo("高铁");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.passengerTransportations").strategy)
                .isEqualTo("layout-table");
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy)
                .isEqualTo("layout-table");
    }

    @Test
    void shouldParseTollAcrossPdfPagesWithoutVisibleLabelForNonTaxInvoice() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "multi-page-toll.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildPagedPdf(
                new String[] {
                        "电子发票（普通发票）",
                        "发票号码:23442000000000130148",
                        "开票日期:2024年01月06日",
                        "销售方名称:SELLER LTD",
                        "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                        "购买方名称:BUYER LTD",
                        "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                        "项目名称 车牌号 车辆类型 通行日期起 通行日期止 金额 税率/征收率 税额",
                        "*高速公路通行服务 粤B12345 1类客车 2024-01-06 2024-01-06 20.00 不征税 *",
                        "开票人:Drawer A"
                },
                new String[] {
                        "电子发票（普通发票）",
                        "项目名称 车牌号 车辆类型 通行日期起 通行日期止 金额 税率/征收率 税额",
                        "*高速公路通行服务 粤B12345 1类客车 2024-01-07 2024-01-07 30.00 不征税 *",
                        "合计 50.00",
                        "税额 *",
                        "价税合计（大写）伍拾元整",
                        "价税合计（小写）50.00",
                        "开票人:Drawer A"
                }), requestContext);

        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-toll");
        assertThat(result.document.documentInfo.label).isNull();
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("通行费发票");
        assertThat(result.document.documentInfo.title).isEqualTo("电子发票（普通发票）");
        assertThat(result.document.documentInfo.invoiceNumber).isEqualTo("23442000000000130148");
        assertThat(result.document.documentInfo.issueDate).isEqualTo("2024年01月06日");
        assertThat(result.document.seller.name).isEqualTo("SELLER LTD");
        assertThat(result.document.seller.taxId).isEqualTo("91440000SELLER0001");
        assertThat(result.document.buyer.name).isEqualTo("BUYER LTD");
        assertThat(result.document.buyer.taxId).isEqualTo("91310000BUYER00001");
        assertThat(result.document.lineItems).hasSize(2);
        assertThat(result.document.lineItems.get(0).serialNumber).isEqualTo("1");
        assertThat(result.document.lineItems.get(0).plateNumber).isEqualTo("粤B12345");
        assertThat(result.document.lineItems.get(0).travelDateStart).isEqualTo("2024-01-06");
        assertThat(result.document.lineItems.get(0).taxRateDisplay).isEqualTo("不征税");
        assertThat(result.document.lineItems.get(0).taxAmount).isNull();
        assertThat(result.document.lineItems.get(1).serialNumber).isEqualTo("2");
        assertThat(result.document.lineItems.get(1).travelDateEnd).isEqualTo("2024-01-07");
        assertThat(result.document.lineItems.get(1).amount).isEqualByComparingTo("30.00");
        assertThat(result.document.lineItems.get(1).taxAmount).isNull();
        assertThat(result.document.totals.amountIncludingTax).isEqualByComparingTo("50.00");
        assertThat(result.document.totals.taxAmount).isNull();
        assertThat(result.document.totals.specialTaxRateDescription).isEqualTo("不征税");
        assertThat(result.document.remarks.drawer).isEqualTo("Drawer A");
        assertThat(result.document.parseMetadata.degradedReasons).isEmpty();
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.issueDate").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("seller.name").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("seller.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("buyer.name").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("buyer.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountExcludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.taxAmount").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountIncludingTaxUpper").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("remarks.drawer").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy)
                .isEqualTo("layout-table");
    }

    private byte[] buildRemarkStructuredPdf() throws Exception {
        return buildPdf(
                "\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09",
                "\u5907\u6ce8",
                "\u8d2d\u65b9\u5f00\u6237\u94f6\u884c:BUYER BANK; \u94f6\u884c\u8d26\u53f7:6217000000000000000;",
                "\u9500\u65b9\u5f00\u6237\u94f6\u884c:SELLER BANK; \u94f6\u884c\u8d26\u53f7:6222020202020202;",
                "Additional remark;",
                "\u6536\u6b3e\u4eba:Payee A; \u590d\u6838\u4eba:Reviewer A;",
                "\u652f\u4ed8\u6e20\u9053:BANK; \u4ea4\u6613\u5355\u53f7:TXN-001;",
                "\u5f00\u7968\u4eba:Drawer A");
    }

    private byte[] buildPdf(String... lines) throws Exception {
        if (containsAll(lines, "自产农产票销售", "*小麦")) {
            return buildStandardFamilyPositionedPdf(
                    "\u81ea\u4ea7\u519c\u4ea7\u7968\u9500\u552e",
                    "23442000000000130163",
                    "*\u5c0f\u9ea6",
                    "\u578b\u53f7A",
                    "\u5428",
                    "100.00",
                    "9%",
                    "9.00",
                    "109.00",
                    "\u58f9\u4f70\u96f6\u7396\u5143\u6574");
        }
        if (containsAll(lines, "农产品收购", "TXN-AGRI-001")) {
            return buildStandardFamilyPositionedPdf(
                    "\u519c\u4ea7\u54c1\u6536\u8d2d",
                    "23442000000000130164",
                    "*\u9c9c\u7389\u7c73",
                    "\u578b\u53f7A",
                    "\u5428",
                    "100.00",
                    "9%",
                    "9.00",
                    "109.00",
                    "\u58f9\u4f70\u96f6\u7396\u5143\u6574",
                    "\u652f\u4ed8\u6e20\u9053:CASH; \u4ea4\u6613\u5355\u53f7:TXN-AGRI-001;");
        }
        if (containsAll(lines, "光伏收购", "*光伏电力")) {
            return buildStandardFamilyPositionedPdf(
                    "\u5149\u4f0f\u6536\u8d2d",
                    "23442000000000130165",
                    "*\u5149\u4f0f\u7535\u529b",
                    "\u578b\u53f7A",
                    "\u5ea6",
                    "100.00",
                    "9%",
                    "9.00",
                    "109.00",
                    "\u58f9\u4f70\u96f6\u7396\u5143\u6574");
        }
        if (containsAll(lines, "XT", "*稀土金属")) {
            return buildStandardFamilyPositionedPdf(
                    "XT",
                    "23442000000000130166",
                    "*\u7a00\u571f\u91d1\u5c5e",
                    "\u578b\u53f7A",
                    "\u5428",
                    "100.00",
                    "9%",
                    "9.00",
                    "109.00",
                    "\u58f9\u4f70\u96f6\u7396\u5143\u6574");
        }
        if (containsAll(lines, "成品油", "*柴油")) {
            return buildStandardFamilyPositionedPdf(
                    "\u6210\u54c1\u6cb9",
                    "23442000000000130159",
                    "*\u67f4\u6cb9",
                    "",
                    "",
                    "100.00",
                    "13%",
                    "13.00",
                    "113.00",
                    "\u58f9\u4f70\u58f9\u62fe\u53c1\u5143\u6574");
        }
        if (containsAll(lines, "POLICY-001", "LFV2A2150E1234567")) {
            return buildVehicleVesselTaxCollectionPositionedPdf(false);
        }
        if (containsAll(lines, "POLICY-002", "LFV2A2150E7654321")) {
            return buildVehicleVesselTaxCollectionPositionedPdf(true);
        }
        if (containsAll(lines, "ENG-2024-001", "CHS-2024-001")) {
            return buildTractorHarvesterPositionedPdf();
        }
        if (containsAll(lines, "91.15 91.15 13% 11.85", "10.00", "103.00")) {
            return buildDifferentialTaxationPositionedPdf();
        }
        if (containsAll(lines, "*\u5377\u70dfA")) {
            return buildStandardFamilyPositionedPdf(
                    "",
                    "23442000000000130157",
                    "*\u5377\u70dfA",
                    "\u8f6f\u5305",
                    "\u6761",
                    "100.00",
                    "13%",
                    "13.00",
                    "113.00",
                    "\u58f9\u4f70\u58f9\u62fe\u53c1\u5143\u6574",
                    "\u6536\u6b3e\u4eba:Payee A; \u590d\u6838\u4eba:Reviewer A;");
        }
        if (containsAll(lines, "*\u96ea\u8304\u70dfC")) {
            return buildStandardFamilyPositionedPdf(
                    "",
                    "23442000000000130139",
                    "*\u96ea\u8304\u70dfC",
                    "\u6728\u76d2",
                    "\u76d2",
                    "100.00",
                    "13%",
                    "13.00",
                    "113.00",
                    "\u58f9\u4f70\u58f9\u62fe\u53c1\u5143\u6574",
                    "\u6536\u6b3e\u4eba:Payee A; \u590d\u6838\u4eba:Reviewer A;");
        }
        if (containsAll(lines, "*\u7535\u5b50\u70df\u5f39")) {
            return buildStandardFamilyPositionedPdf(
                    "",
                    "23442000000000130158",
                    "*\u7535\u5b50\u70df\u5f39",
                    "\u578b\u53f7A",
                    "\u76d2",
                    "100.00",
                    "13%",
                    "13.00",
                    "113.00",
                    "\u58f9\u4f70\u58f9\u62fe\u53c1\u5143\u6574",
                    "\u6536\u6b3e\u4eba:Payee A; \u590d\u6838\u4eba:Reviewer A;");
        }
        if (containsAll(lines, "*\u70df\u5f39A")) {
            return buildStandardFamilyPositionedPdf(
                    "",
                    "23442000000000130138",
                    "*\u70df\u5f39A",
                    "\u8584\u8377\u5473",
                    "\u76d2",
                    "100.00",
                    "13%",
                    "13.00",
                    "113.00",
                    "\u58f9\u4f70\u58f9\u62fe\u53c1\u5143\u6574",
                    "\u6536\u6b3e\u4eba:Payee A; \u590d\u6838\u4eba:Reviewer A;");
        }
        if (containsAll(lines, "\u62a5\u5e9f\u4ea7\u54c1\u6536\u8d2d")) {
            return buildStandardFamilyPositionedPdf(
                    "\u62a5\u5e9f\u4ea7\u54c1\u6536\u8d2d",
                    "23442000000000130152",
                    "*\u5e9f\u94a2",
                    "\u578b\u53f7A",
                    "\u5428",
                    "100.00",
                    "\u514d\u7a0e",
                    "0.00",
                    "100.00",
                    "\u58f9\u4f70\u5143\u6574",
                    "\u81ea\u7136\u4eba\u5e94\u5728\u5f00\u7968\u6b21\u5e741\u67081\u65e5-3\u670831\u65e5\u81ea\u884c\u529e\u7406\u7ecf\u8425\u6240\u5f97\u6c47\u7b97\u6e05\u7f34\u548c\u6c47\u603b\u7533\u62a5",
                    "\u6536\u6b3e\u4eba:Payee A; \u590d\u6838\u4eba:Reviewer A;",
                    "\u652f\u4ed8\u6e20\u9053:CASH; \u4ea4\u6613\u5355\u53f7:TXN-SCRAP-001;");
        }
        return buildPagedPdf(lines);
    }

    private boolean containsAll(String[] lines, String... fragments) {
        for (String fragment : fragments) {
            boolean found = false;
            for (String line : lines) {
                if (line != null && line.contains(fragment)) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }

    private byte[] buildStandardFamilyPositionedPdf(String label,
            String invoiceNumber,
            String itemName,
            String model,
            String unit,
            String amount,
            String taxRate,
            String taxAmount,
            String amountIncludingTax,
            String amountIncludingTaxUpper,
            String... remarkLines) throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PDType0Font font = TestFontSupport.loadChineseFont(document);

            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                writeLines(contentStream, font,
                        "\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09",
                        label,
                        "\u53d1\u7968\u53f7\u7801:" + invoiceNumber,
                        "\u5f00\u7968\u65e5\u671f:2024\u5e7401\u670806\u65e5",
                        "\u9500\u552e\u65b9\u540d\u79f0:SELLER LTD",
                        "\u9500\u552e\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91440000SELLER0001",
                        "\u8d2d\u4e70\u65b9\u540d\u79f0:BUYER LTD",
                        "\u8d2d\u4e70\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91310000BUYER00001");

                writeText(contentStream, font, 40, 620, "\u9879\u76ee\u540d\u79f0");
                writeText(contentStream, font, 155, 620, "\u89c4\u683c\u578b\u53f7");
                writeText(contentStream, font, 235, 620, "\u5355\u4f4d");
                writeText(contentStream, font, 285, 620, "\u6570\u91cf");
                writeText(contentStream, font, 335, 620, "\u5355\u4ef7");
                writeText(contentStream, font, 395, 620, "\u91d1\u989d");
                writeText(contentStream, font, 455, 620, "\u7a0e\u7387/\u5f81\u6536\u7387");
                writeText(contentStream, font, 540, 620, "\u7a0e\u989d");

                writeText(contentStream, font, 40, 602, itemName);
                writeText(contentStream, font, 155, 602, model);
                writeText(contentStream, font, 235, 602, unit);
                writeText(contentStream, font, 285, 602, "1");
                writeText(contentStream, font, 335, 602, amount);
                writeText(contentStream, font, 395, 602, amount);
                writeText(contentStream, font, 455, 602, taxRate);
                writeText(contentStream, font, 540, 602, taxAmount);

                float cursorY = 566;
                if (remarkLines.length > 0) {
                    writeText(contentStream, font, 40, cursorY, "\u5907\u6ce8");
                    cursorY -= 18;
                    for (String remarkLine : remarkLines) {
                        writeText(contentStream, font, 40, cursorY, remarkLine);
                        cursorY -= 18;
                    }
                }

                writeText(contentStream, font, 40, cursorY, "\u5408\u8ba1 " + amount);
                cursorY -= 18;
                writeText(contentStream, font, 40, cursorY, "\u7a0e\u989d " + taxAmount);
                cursorY -= 18;
                writeText(contentStream, font, 40, cursorY, "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5927\u5199\uff09" + amountIncludingTaxUpper);
                cursorY -= 18;
                writeText(contentStream, font, 40, cursorY, "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5c0f\u5199\uff09" + amountIncludingTax);
                cursorY -= 18;
                writeText(contentStream, font, 40, cursorY, "\u5f00\u7968\u4eba:Drawer A");
            }

            document.save(outputStream);
            return outputStream.toByteArray();
        }
    }

    private byte[] buildVehicleVesselTaxCollectionPositionedPdf(boolean variantWithAlternateMarkers) throws Exception {
        String invoiceNumber = variantWithAlternateMarkers ? "23442000000000130159" : "23442000000000130152";
        String policyNo = variantWithAlternateMarkers ? "POLICY-002" : "POLICY-001";
        String classNo = variantWithAlternateMarkers ? "\u7ca4B54321" : "\u7ca4B12345";
        String taxPeriod = variantWithAlternateMarkers ? "2024-01 2024-03" : "2023-01 2023-03";
        String amount = variantWithAlternateMarkers ? "120.00" : "100.00";
        String lateFee = variantWithAlternateMarkers ? "6.00" : "5.00";
        String totalAmount = variantWithAlternateMarkers ? "126.00" : "105.00";
        String frameNumber = variantWithAlternateMarkers ? "LFV2A2150E7654321" : "LFV2A2150E1234567";
        String itemModel = variantWithAlternateMarkers ? "\u578b\u53f7B" : "\u578b\u53f7A";
        String totalUpper = variantWithAlternateMarkers ? "\u58f9\u4f70\u8d30\u62fe\u9646\u5143\u6574" : "\u58f9\u4f70\u96f6\u4f0d\u5143\u6574";

        try (PDDocument document = new PDDocument(); ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PDType0Font font = TestFontSupport.loadChineseFont(document);

            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                writeLines(contentStream, font,
                        "\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09",
                        "\u4ee3\u6536\u8f66\u8239\u7a0e",
                        "\u53d1\u7968\u53f7\u7801:" + invoiceNumber,
                        "\u5f00\u7968\u65e5\u671f:2024\u5e7401\u670806\u65e5",
                        "\u9500\u552e\u65b9\u540d\u79f0:SELLER LTD",
                        "\u9500\u552e\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91440000SELLER0001",
                        "\u8d2d\u4e70\u65b9\u540d\u79f0:BUYER LTD",
                        "\u8d2d\u4e70\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91310000BUYER00001",
                        "\u4fdd\u9669\u5355\u53f7:" + policyNo,
                        (variantWithAlternateMarkers
                                ? "\u8f66\u724c\u53f7\uff08\u8239\u8236\u767b\u8bb0\u53f7\uff09:"
                                : "\u8f66\u724c\u53f7/\u8239\u8236\u767b\u8bb0\u53f7:")
                                + classNo,
                        "\u7a0e\u6b3e\u6240\u5c5e\u671f:" + taxPeriod,
                        "\u4ee3\u6536\u8f66\u8239\u7a0e\u91d1\u989d:" + amount,
                        "\u6ede\u7eb3\u91d1\u91d1\u989d:" + lateFee,
                        "\u91d1\u989d\u5408\u8ba1:" + totalAmount,
                        (variantWithAlternateMarkers
                                ? "\u8f66\u8f86\u8bc6\u522b\u4ee3\u7801\uff08\u8f66\u67b6\u53f7\u7801\uff09:"
                                : "\u8f66\u67b6\u53f7:")
                                + frameNumber);

                writeText(contentStream, font, 40, 470, "\u9879\u76ee\u540d\u79f0");
                writeText(contentStream, font, 155, 470, "\u89c4\u683c\u578b\u53f7");
                writeText(contentStream, font, 235, 470, "\u5355\u4f4d");
                writeText(contentStream, font, 285, 470, "\u6570\u91cf");
                writeText(contentStream, font, 335, 470, "\u5355\u4ef7");
                writeText(contentStream, font, 395, 470, "\u91d1\u989d");
                writeText(contentStream, font, 455, 470, "\u7a0e\u7387/\u5f81\u6536\u7387");
                writeText(contentStream, font, 540, 470, "\u7a0e\u989d");

                writeText(contentStream, font, 40, 452, "*\u4fdd\u9669\u670d\u52a1");
                writeText(contentStream, font, 155, 452, itemModel);
                writeText(contentStream, font, 235, 452, "\u9879");
                writeText(contentStream, font, 285, 452, "1");
                writeText(contentStream, font, 335, 452, amount);
                writeText(contentStream, font, 395, 452, amount);
                writeText(contentStream, font, 455, 452, "0%");
                writeText(contentStream, font, 540, 452, "0.00");

                writeText(contentStream, font, 40, 416, "\u5408\u8ba1 " + amount);
                writeText(contentStream, font, 40, 398, "\u7a0e\u989d 0.00");
                writeText(contentStream, font, 40, 380, "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5927\u5199\uff09" + totalUpper);
                writeText(contentStream, font, 40, 362, "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5c0f\u5199\uff09" + amount);
                writeText(contentStream, font, 40, 344, "\u5f00\u7968\u4eba:Drawer A");
            }

            document.save(outputStream);
            return outputStream.toByteArray();
        }
    }

    private byte[] buildTractorHarvesterPositionedPdf() throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PDType0Font font = TestFontSupport.loadChineseFont(document);

            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                writeLines(contentStream, font,
                        "\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09",
                        "\u53d1\u7968\u53f7\u7801:23442000000000130152",
                        "\u5f00\u7968\u65e5\u671f:2024\u5e7401\u670806\u65e5",
                        "\u9500\u552e\u65b9\u540d\u79f0:SELLER LTD",
                        "\u9500\u552e\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91440000SELLER0001",
                        "\u8d2d\u4e70\u65b9\u540d\u79f0:BUYER LTD",
                        "\u8d2d\u4e70\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91310000BUYER00001",
                        "\u53d1\u52a8\u673a\u53f7\u7801:ENG-2024-001",
                        "\u5e95\u76d8\u53f7/\u673a\u67b6\u53f7:CHS-2024-001");

                writeText(contentStream, font, 40, 560, "\u9879\u76ee\u540d\u79f0");
                writeText(contentStream, font, 155, 560, "\u89c4\u683c\u578b\u53f7");
                writeText(contentStream, font, 235, 560, "\u5355\u4f4d");
                writeText(contentStream, font, 285, 560, "\u6570\u91cf");
                writeText(contentStream, font, 335, 560, "\u5355\u4ef7");
                writeText(contentStream, font, 395, 560, "\u91d1\u989d");
                writeText(contentStream, font, 455, 560, "\u7a0e\u7387/\u5f81\u6536\u7387");
                writeText(contentStream, font, 540, 560, "\u7a0e\u989d");

                writeText(contentStream, font, 40, 542, "*\u62d6\u62c9\u673a\u9500\u552e");
                writeText(contentStream, font, 155, 542, "\u578b\u53f7A");
                writeText(contentStream, font, 235, 542, "\u53f0");
                writeText(contentStream, font, 285, 542, "1");
                writeText(contentStream, font, 335, 542, "100.00");
                writeText(contentStream, font, 395, 542, "100.00");
                writeText(contentStream, font, 455, 542, "13%");
                writeText(contentStream, font, 540, 542, "13.00");

                writeText(contentStream, font, 40, 506, "\u5408\u8ba1 100.00");
                writeText(contentStream, font, 40, 488, "\u7a0e\u989d 13.00");
                writeText(contentStream, font, 40, 470, "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5927\u5199\uff09\u58f9\u4f70\u58f9\u62fe\u53c1\u5143\u6574");
                writeText(contentStream, font, 40, 452, "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5c0f\u5199\uff09113.00");
                writeText(contentStream, font, 40, 434, "\u5f00\u7968\u4eba:Drawer A");
            }

            document.save(outputStream);
            return outputStream.toByteArray();
        }
    }

    private byte[] buildDifferentialTaxationPositionedPdf() throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PDType0Font font = TestFontSupport.loadChineseFont(document);

            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                writeLines(contentStream, font,
                        "\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09",
                        "\u5dee\u989d\u5f81\u7a0e-\u5dee\u989d\u5f00\u7968",
                        "\u53d1\u7968\u53f7\u7801:23442000000000130140",
                        "\u5f00\u7968\u65e5\u671f:2024\u5e7401\u670806\u65e5",
                        "\u9500\u552e\u65b9\u540d\u79f0:SELLER LTD",
                        "\u9500\u552e\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91440000SELLER0001",
                        "\u8d2d\u4e70\u65b9\u540d\u79f0:BUYER LTD",
                        "\u8d2d\u4e70\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91310000BUYER00001");

                writeText(contentStream, font, 40, 596, "\u9879\u76ee\u540d\u79f0");
                writeText(contentStream, font, 155, 596, "\u89c4\u683c\u578b\u53f7");
                writeText(contentStream, font, 235, 596, "\u5355\u4f4d");
                writeText(contentStream, font, 285, 596, "\u6570\u91cf");
                writeText(contentStream, font, 335, 596, "\u5355\u4ef7");
                writeText(contentStream, font, 395, 596, "\u91d1\u989d");
                writeText(contentStream, font, 455, 596, "\u7a0e\u7387/\u5f81\u6536\u7387");
                writeText(contentStream, font, 540, 596, "\u7a0e\u989d");

                writeText(contentStream, font, 40, 578, "*\u7ecf\u7eaa\u4ee3\u7406\u670d\u52a1");
                writeText(contentStream, font, 155, 578, "\u578b\u53f7A");
                writeText(contentStream, font, 235, 578, "\u9879");
                writeText(contentStream, font, 285, 578, "1");
                writeText(contentStream, font, 335, 578, "91.15");
                writeText(contentStream, font, 395, 578, "91.15");
                writeText(contentStream, font, 455, 578, "13%");
                writeText(contentStream, font, 540, 578, "11.85");

                writeText(contentStream, font, 40, 542, "\u5907\u6ce8");
                writeText(contentStream, font, 40, 524, "\u5dee\u989d\u5f81\u7a0e\u6263\u9664\u989d 10.00\u3002");
                writeText(contentStream, font, 40, 488, "\u5408\u8ba1 91.15");
                writeText(contentStream, font, 40, 470, "\u7a0e\u989d 11.85");
                writeText(contentStream, font, 40, 452, "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5927\u5199\uff09\u58f9\u4f70\u96f6\u53c1\u5143\u6574");
                writeText(contentStream, font, 40, 434, "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5c0f\u5199\uff09103.00");
                writeText(contentStream, font, 40, 416, "\u5f00\u7968\u4eba:Drawer A");
            }

            document.save(outputStream);
            return outputStream.toByteArray();
        }
    }

    private byte[] buildMedicalOutpatientPositionedDetailsPdf() throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PDType0Font font = TestFontSupport.loadChineseFont(document);

            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                writeLines(contentStream, font,
                        "\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09",
                        "\u533b\u7597\u670d\u52a1\uff08\u95e8\u8bca\uff09",
                        "\u53d1\u7968\u53f7\u7801:23442000000000130160",
                        "\u5f00\u7968\u65e5\u671f:2024\u5e7401\u670806\u65e5",
                        "\u9500\u552e\u65b9\u540d\u79f0:SELLER LTD",
                        "\u9500\u552e\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91440000SELLER0001",
                        "\u8d2d\u4e70\u65b9\u540d\u79f0:BUYER LTD",
                        "\u8d2d\u4e70\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91310000BUYER00001",
                        "\u4e1a\u52a1\u6d41\u6c34\u53f7:BIZ-OP-002",
                        "\u95e8\u8bca\u53f7:OP-002",
                        "\u5c31\u8bca\u65f6\u95f4:2024-01-06 10:11:12",
                        "\u533b\u4fdd\u7f16\u53f7:YB-002");

                writeText(contentStream, font, 40, 520, "\u9879\u76ee\u540d\u79f0");
                writeText(contentStream, font, 145, 520, "\u8d39\u7528\u660e\u7ec6");
                writeText(contentStream, font, 260, 520, "\u5355\u4f4d");
                writeText(contentStream, font, 315, 520, "\u6570\u91cf");
                writeText(contentStream, font, 370, 520, "\u91d1\u989d");
                writeText(contentStream, font, 445, 520, "\u7a0e\u989d");
                writeText(contentStream, font, 505, 520, "\u5176\u4ed6");

                writeText(contentStream, font, 40, 502, "\u95e8\u8bca\u68c0\u67e5");
                writeText(contentStream, font, 145, 502, "\u68c0\u67e5\u8d39");
                writeText(contentStream, font, 260, 502, "\u6b21");
                writeText(contentStream, font, 315, 502, "2");
                writeText(contentStream, font, 370, 502, "100.00");
                writeText(contentStream, font, 445, 502, "0.00");
                writeText(contentStream, font, 505, 502, "\u897f\u836f");

                writeText(contentStream, font, 40, 484, "\u7701\u5e02\u81ea\u5b9a\u4e49\u8981\u7d20\u5e8f\u53f7");
                writeText(contentStream, font, 170, 484, "\u7701\u5e02\u81ea\u5b9a\u4e49\u8981\u7d20\u540d\u79f0");
                writeText(contentStream, font, 340, 484, "\u7701\u5e02\u81ea\u5b9a\u4e49\u8981\u7d20\u5185\u5bb9");

                writeText(contentStream, font, 40, 466, "1");
                writeText(contentStream, font, 170, 466, "\u533b\u4fdd\u7edf\u7b79\u533a");
                writeText(contentStream, font, 340, 466, "\u6df1\u5733\u5e02\u5357\u5c71\u533a");

                writeText(contentStream, font, 40, 448, "\u660e\u7ec6\u5e8f\u53f7");
                writeText(contentStream, font, 150, 448, "\u5176\u4ed6");
                writeText(contentStream, font, 260, 448, "\u8d39\u7528\u660e\u7ec6");
                writeText(contentStream, font, 420, 448, "\u8d2f\u6807\u7801");

                writeText(contentStream, font, 40, 430, "1");
                writeText(contentStream, font, 150, 430, "\u897f\u836f");
                writeText(contentStream, font, 260, 430, "\u897f\u836f\u8d39");
                writeText(contentStream, font, 420, 430, "MIIS-OP-002");

                writeText(contentStream, font, 40, 394, "\u5408\u8ba1 100.00");
                writeText(contentStream, font, 40, 376, "\u7a0e\u989d 0.00");
                writeText(contentStream, font, 40, 358, "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5927\u5199\uff09\u58f9\u4f70\u5143\u6574");
                writeText(contentStream, font, 40, 340, "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5c0f\u5199\uff09100.00");
                writeText(contentStream, font, 40, 322, "\u5f00\u7968\u4eba:Drawer A");
            }

            document.save(outputStream);
            return outputStream.toByteArray();
        }
    }

    private byte[] buildMedicalInpatientPositionedFeePdf() throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PDType0Font font = TestFontSupport.loadChineseFont(document);

            PDPage firstPage = new PDPage();
            document.addPage(firstPage);
            try (PDPageContentStream contentStream = new PDPageContentStream(document, firstPage)) {
                writeLines(contentStream, font,
                        "\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09",
                        "\u533b\u7597\u670d\u52a1\uff08\u4f4f\u9662\uff09",
                        "\u53d1\u7968\u53f7\u7801:23442000000000130159",
                        "\u5f00\u7968\u65e5\u671f:2024\u5e7401\u670806\u65e5",
                        "\u9500\u552e\u65b9\u540d\u79f0:SELLER LTD",
                        "\u9500\u552e\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91440000SELLER0001",
                        "\u8d2d\u4e70\u65b9\u540d\u79f0:BUYER LTD",
                        "\u8d2d\u4e70\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91310000BUYER00001",
                        "\u4e1a\u52a1\u6d41\u6c34\u53f7:BIZ-IP-003",
                        "\u75c5\u5386\u53f7:CASE-003",
                        "\u4f4f\u9662\u53f7:IP-003",
                        "\u4f4f\u9662\u65f6\u95f4\u8d77:20240101",
                        "\u4f4f\u9662\u65f6\u95f4\u6b62:20240106",
                        "\u6536\u6b3e\u5355\u4f4d:\u6df1\u5733\u5e02\u4eba\u6c11\u533b\u9662",
                        "\u5408\u8ba1 100.00",
                        "\u7a0e\u989d 0.00",
                        "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5927\u5199\uff09\u58f9\u4f70\u5143\u6574",
                        "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5c0f\u5199\uff09100.00",
                        "\u5f00\u7968\u4eba:Drawer A");

                writeText(contentStream, font, 40, 418, "\u9879\u76ee\u540d\u79f0");
                writeText(contentStream, font, 160, 418, "\u91d1\u989d");
                writeText(contentStream, font, 230, 418, "\u7a0e\u989d");
                writeText(contentStream, font, 290, 418, "\u5907\u6ce8");
                writeText(contentStream, font, 340, 418, "\u9879\u76ee\u540d\u79f0");
                writeText(contentStream, font, 460, 418, "\u91d1\u989d");
                writeText(contentStream, font, 520, 418, "\u7a0e\u989d");
                writeText(contentStream, font, 552, 418, "\u5907\u6ce8");

                writeText(contentStream, font, 40, 400, "\u897f\u836f\u8d39");
                writeText(contentStream, font, 160, 400, "50.00");
                writeText(contentStream, font, 230, 400, "0.00");
                writeText(contentStream, font, 290, 400, "\u4e59\u7c7b");
                writeText(contentStream, font, 340, 400, "\u5e8a\u4f4d\u8d39");
                writeText(contentStream, font, 460, 400, "50.00");
                writeText(contentStream, font, 520, 400, "0.00");
                writeText(contentStream, font, 552, 400, "\u7532\u7c7b");

                writeText(contentStream, font, 40, 372, "\u7701\u5e02\u81ea\u5b9a\u4e49\u8981\u7d20\u5e8f\u53f7");
                writeText(contentStream, font, 170, 372, "\u7701\u5e02\u81ea\u5b9a\u4e49\u8981\u7d20\u540d\u79f0");
                writeText(contentStream, font, 340, 372, "\u7701\u5e02\u81ea\u5b9a\u4e49\u8981\u7d20\u5185\u5bb9");

                writeText(contentStream, font, 40, 354, "1");
                writeText(contentStream, font, 170, 354, "\u533b\u4fdd\u7edf\u7b79\u533a");
                writeText(contentStream, font, 340, 354, "\u6df1\u5733\u5e02\u5357\u5c71\u533a");

                writeText(contentStream, font, 40, 336, "\u660e\u7ec6\u5e8f\u53f7");
                writeText(contentStream, font, 150, 336, "\u5907\u6ce8");

                writeText(contentStream, font, 40, 318, "1");
                writeText(contentStream, font, 150, 318, "\u51fa\u9662\u7ed3\u7b97\u8bf4\u660e");
            }

            PDPage secondPage = new PDPage();
            document.addPage(secondPage);
            try (PDPageContentStream contentStream = new PDPageContentStream(document, secondPage)) {
                writeText(contentStream, font, 40, 760, "\u6536\u6b3e\u5355\u4f4d");
                writeText(contentStream, font, 140, 760, "\u6df1\u5733\u5e02\u4eba\u6c11\u533b\u9662");

                writeText(contentStream, font, 40, 742, "\u8d39\u7528\u660e\u7ec6");
                writeText(contentStream, font, 220, 742, "\u6570\u91cf");
                writeText(contentStream, font, 252, 742, "/");
                writeText(contentStream, font, 262, 742, "\u5355\u4f4d");
                writeText(contentStream, font, 330, 742, "\u91d1\u989d\uff08\u5143\uff09");
                writeText(contentStream, font, 420, 742, "\u7a0e\u989d");
                writeText(contentStream, font, 490, 742, "\u5907\u6ce8");

                writeText(contentStream, font, 40, 724, "\u897f\u836f\u8d39");
                writeText(contentStream, font, 220, 724, "2");
                writeText(contentStream, font, 262, 724, "\u6b21");
                writeText(contentStream, font, 340, 724, "50.00");
                writeText(contentStream, font, 430, 724, "0.00");
                writeText(contentStream, font, 500, 724, "\u4e59\u7c7b");

                writeText(contentStream, font, 40, 706, "\u5e8a\u4f4d\u8d39");
                writeText(contentStream, font, 220, 706, "1/\u5929");
                writeText(contentStream, font, 340, 706, "50.00");
                writeText(contentStream, font, 430, 706, "0.00");
                writeText(contentStream, font, 500, 706, "\u7532\u7c7b");

                writeText(contentStream, font, 40, 688, "\u5c0f\u8ba1");
                writeText(contentStream, font, 340, 688, "100.00");
                writeText(contentStream, font, 430, 688, "0.00");
                writeText(contentStream, font, 40, 670,
                        "\u6536\u6b3e\u5355\u4f4d \u6df1\u5733\u5e02\u4eba\u6c11\u533b\u9662 \u51712\u9875 \u7b2c2\u9875");
            }

            document.save(outputStream);
            return outputStream.toByteArray();
        }
    }

    private byte[] buildRealEstateLeasePositionedPdf() throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PDType0Font font = TestFontSupport.loadChineseFont(document);

            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                writeLines(contentStream, font,
                        "电子发票（普通发票）",
                        "不动产经营租赁服务",
                        "发票号码:23442000000000130133",
                        "开票日期:2024年01月06日",
                        "销售方名称:SELLER LTD",
                        "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                        "购买方名称:BUYER LTD",
                        "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001");

                writeText(contentStream, font, 40, 600, "不动产地址");
                writeText(contentStream, font, 190, 600, "深圳市南山区科技园 3 号");
                writeText(contentStream, font, 40, 582, "租赁期起止");
                writeText(contentStream, font, 190, 582, "2024-03-01至2025-02-28");
                writeText(contentStream, font, 40, 564, "跨地（市）标志");
                writeText(contentStream, font, 190, 564, "Y");
                writeText(contentStream, font, 40, 546, "产权证书（不动产权证号码）");
                writeText(contentStream, font, 240, 546, "粤(2024)深房权证003");
                writeText(contentStream, font, 40, 528, "车牌号");
                writeText(contentStream, font, 190, 528, "粤B33333");

                writeText(contentStream, font, 40, 492, "项目名称");
                writeText(contentStream, font, 155, 492, "规格型号");
                writeText(contentStream, font, 235, 492, "单位");
                writeText(contentStream, font, 285, 492, "数量");
                writeText(contentStream, font, 335, 492, "单价");
                writeText(contentStream, font, 395, 492, "金额");
                writeText(contentStream, font, 455, 492, "税率/征收率");
                writeText(contentStream, font, 540, 492, "税额");
                writeText(contentStream, font, 40, 474, "*租赁服务");
                writeText(contentStream, font, 155, 474, "粤(2024)深房权证003");
                writeText(contentStream, font, 235, 474, "平方米");
                writeText(contentStream, font, 285, 474, "1");
                writeText(contentStream, font, 335, 474, "300.00");
                writeText(contentStream, font, 395, 474, "300.00");
                writeText(contentStream, font, 455, 474, "9%");
                writeText(contentStream, font, 540, 474, "27.00");
                writeText(contentStream, font, 40, 438, "合计 300.00");
                writeText(contentStream, font, 40, 420, "税额 27.00");
                writeText(contentStream, font, 40, 402, "价税合计（大写）叁佰贰拾柒元整");
                writeText(contentStream, font, 40, 384, "价税合计（小写）327.00");
                writeText(contentStream, font, 40, 366, "开票人:Drawer A");
            }

            document.save(outputStream);
            return outputStream.toByteArray();
        }
    }

    private byte[] buildBaseNormalPositionedPdf() throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PDType0Font font = TestFontSupport.loadChineseFont(document);

            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                writeLines(contentStream, font,
                        "电子发票（普通发票）",
                        "发票号码:23442000000000130188",
                        "开票日期:2024年01月06日",
                        "销售方名称:SELLER LTD",
                        "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                        "购买方名称:BUYER LTD",
                        "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001");

                writeText(contentStream, font, 40, 620, "项目名称");
                writeText(contentStream, font, 155, 620, "规格型号");
                writeText(contentStream, font, 235, 620, "单位");
                writeText(contentStream, font, 285, 620, "数量");
                writeText(contentStream, font, 335, 620, "单价");
                writeText(contentStream, font, 395, 620, "金额");
                writeText(contentStream, font, 455, 620, "税率/征收率");
                writeText(contentStream, font, 540, 620, "税额");

                writeText(contentStream, font, 40, 602, "*咨询服务");
                writeText(contentStream, font, 155, 602, "型号A");
                writeText(contentStream, font, 235, 602, "项");
                writeText(contentStream, font, 285, 602, "1");
                writeText(contentStream, font, 335, 602, "100.00");
                writeText(contentStream, font, 395, 602, "100.00");
                writeText(contentStream, font, 455, 602, "13%");
                writeText(contentStream, font, 540, 602, "13.00");

                writeText(contentStream, font, 40, 566, "合计 100.00");
                writeText(contentStream, font, 40, 548, "税额 13.00");
                writeText(contentStream, font, 40, 530, "价税合计（大写）壹佰壹拾叁元整");
                writeText(contentStream, font, 40, 512, "价税合计（小写）113.00");
                writeText(contentStream, font, 40, 494, "备注");
                writeText(contentStream, font, 40, 476, "购方开户银行:BUYER BANK; 银行账号:6217000000000000000;");
                writeText(contentStream, font, 40, 458, "销方开户银行:SELLER BANK; 银行账号:6222020202020202;");
                writeText(contentStream, font, 40, 440, "支付渠道:BANK; 交易单号:TXN-BASE-NORMAL-001;");
                writeText(contentStream, font, 40, 422, "开票人:Drawer A");
            }

            document.save(outputStream);
            return outputStream.toByteArray();
        }
    }

    private byte[] buildBaseNormalCombinedLayoutPdf() throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PDType0Font font = TestFontSupport.loadChineseFont(document);

            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                writeText(contentStream, font, 40, 760,
                        "\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09 \u53d1\u7968\u53f7\u7801\uff1a24412000000990000001");
                writeText(contentStream, font, 40, 742, "\u5f00\u7968\u65e5\u671f\uff1a2024\u5e7408\u670816\u65e5");
                writeText(contentStream, font, 40, 724,
                        "\u8d2d \u540d\u79f0\uff1a\u793a\u4f8b\u91c7\u8d2d\u4f01\u4e1aA \u9500 \u540d\u79f0\uff1a\u793a\u4f8b\u9500\u552e\u5546\u6237B");
                writeText(contentStream, font, 40, 706,
                        "\u4fe1 \u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7\uff1aTAXIDBUYER000001A \u4fe1 \u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7\uff1aTAXIDSELLER00001B");

                writeText(contentStream, font, 40, 660, "\u9879\u76ee\u540d\u79f0");
                writeText(contentStream, font, 155, 660, "\u89c4\u683c\u578b\u53f7");
                writeText(contentStream, font, 235, 660, "\u5355\u4f4d");
                writeText(contentStream, font, 285, 660, "\u6570\u91cf");
                writeText(contentStream, font, 335, 660, "\u5355\u4ef7");
                writeText(contentStream, font, 395, 660, "\u91d1\u989d");
                writeText(contentStream, font, 455, 660, "\u7a0e\u7387/\u5f81\u6536\u7387");
                writeText(contentStream, font, 540, 660, "\u7a0e\u989d");

                writeText(contentStream, font, 40, 642, "*\u4ea4\u901a\u8fd0\u8f93\u8bbe\u5907*\u6807\u8bc6\u724c");
                writeText(contentStream, font, 155, 642, "L\u578b*5");
                writeText(contentStream, font, 235, 642, "\u5957");
                writeText(contentStream, font, 285, 642, "1");
                writeText(contentStream, font, 335, 642, "261.39");
                writeText(contentStream, font, 395, 642, "261.39");
                writeText(contentStream, font, 455, 642, "1%");
                writeText(contentStream, font, 540, 642, "2.61");

                writeText(contentStream, font, 40, 606, "\u5408 \u8ba1 \uffe5261.39 \uffe52.61");
                writeText(contentStream, font, 40, 588,
                        "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5927\u5199\uff09 \u8d30\u4f70\u9646\u62fe\u8086\u5706\u6574 \uff08\u5c0f\u5199\uff09\uffe5264.00");
                writeText(contentStream, font, 40, 570, "\u5907");
                writeText(contentStream, font, 40, 552, "\u6536\u6b3e\u4eba:\u674e\u679c; \u590d\u6838\u4eba:\u674e\u6653;");
                writeText(contentStream, font, 40, 534, "\u6ce8");
                writeText(contentStream, font, 40, 516, "\u5f00\u7968\u4eba\uff1a\u848b\u6653\u7490");
            }

            document.save(outputStream);
            return outputStream.toByteArray();
        }
    }

    private byte[] buildRealEstateSalePositionedPdf() throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PDType0Font font = TestFontSupport.loadChineseFont(document);

            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                writeLines(contentStream, font,
                        "电子发票（普通发票）",
                        "不动产销售服务",
                        "发票号码:23442000000000130134",
                        "开票日期:2024年01月06日",
                        "销售方名称:SELLER LTD",
                        "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                        "购买方名称:BUYER LTD",
                        "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001");

                writeText(contentStream, font, 40, 600, "不动产单元编码（网签合同编号）");
                writeText(contentStream, font, 250, 600, "440305001001GB00003");
                writeText(contentStream, font, 40, 582, "不动产地址");
                writeText(contentStream, font, 190, 582, "深圳市南山区科技园 3 号");
                writeText(contentStream, font, 40, 564, "土地增值税项目编号");
                writeText(contentStream, font, 230, 564, "LVAT-003");
                writeText(contentStream, font, 40, 546, "跨地（市）标志");
                writeText(contentStream, font, 190, 546, "N");
                writeText(contentStream, font, 40, 528, "核定计税价格");
                writeText(contentStream, font, 190, 528, "2880000.00");
                writeText(contentStream, font, 40, 510, "房屋实际成交含税金额");
                writeText(contentStream, font, 250, 510, "3000000.00");
                writeText(contentStream, font, 40, 492, "产权证书（不动产权证号码）");
                writeText(contentStream, font, 240, 492, "粤(2024)深房权证003");

                writeText(contentStream, font, 40, 456, "项目名称");
                writeText(contentStream, font, 155, 456, "规格型号");
                writeText(contentStream, font, 235, 456, "单位");
                writeText(contentStream, font, 285, 456, "数量");
                writeText(contentStream, font, 335, 456, "单价");
                writeText(contentStream, font, 395, 456, "金额");
                writeText(contentStream, font, 455, 456, "税率/征收率");
                writeText(contentStream, font, 540, 456, "税额");
                writeText(contentStream, font, 40, 438, "*不动产销售");
                writeText(contentStream, font, 155, 438, "粤(2024)深房权证003");
                writeText(contentStream, font, 235, 438, "平方米");
                writeText(contentStream, font, 285, 438, "1");
                writeText(contentStream, font, 335, 438, "300.00");
                writeText(contentStream, font, 395, 438, "300.00");
                writeText(contentStream, font, 455, 438, "9%");
                writeText(contentStream, font, 540, 438, "27.00");
                writeText(contentStream, font, 40, 402, "合计 300.00");
                writeText(contentStream, font, 40, 384, "税额 27.00");
                writeText(contentStream, font, 40, 366, "价税合计（大写）叁佰贰拾柒元整");
                writeText(contentStream, font, 40, 348, "价税合计（小写）327.00");
                writeText(contentStream, font, 40, 330, "开票人:Drawer A");
            }

            document.save(outputStream);
            return outputStream.toByteArray();
        }
    }

    private byte[] buildPagedPdf(String[]... pages) throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PDType0Font font = TestFontSupport.loadChineseFont(document);
            for (String[] lines : pages) {
                PDPage page = new PDPage();
                document.addPage(page);
                try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                    writeLines(contentStream, font, lines);
                }
            }
            document.save(outputStream);
            return outputStream.toByteArray();
        }
    }

    private void writeLines(PDPageContentStream contentStream, PDType0Font font, String... lines) throws Exception {
        float y = 760;
        for (String line : lines) {
            TestFontSupport.writeMixedText(contentStream, font, 12, 40, y, line);
            y -= 18;
        }
    }

    private void writeText(PDPageContentStream contentStream, PDType0Font font, float x, float y, String text)
            throws Exception {
        TestFontSupport.writeMixedText(contentStream, font, 12, x, y, text);
    }

    private void assertSeparatedPublicFieldLayoutMainPath(ParseResult result) {
        assertThat(result.document.documentInfo.title).isNotBlank();
        assertThat(result.document.documentInfo.invoiceNumber).isNotBlank();
        assertThat(result.document.documentInfo.issueDate).isNotBlank();
        assertThat(result.document.seller.name).isNotBlank();
        assertThat(result.document.seller.taxId).isNotBlank();
        assertThat(result.document.buyer.name).isNotBlank();
        assertThat(result.document.buyer.taxId).isNotBlank();
        assertThat(result.document.totals.amountExcludingTax).isNotNull();
        assertThat(result.document.totals.taxAmount).isNotNull();
        assertThat(result.document.totals.amountIncludingTaxUpper).isNotBlank();
        assertThat(result.document.totals.amountIncludingTax).isNotNull();
        assertThat(result.document.remarks.drawer).isNotBlank();
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.issueDate").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("seller.name").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("seller.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("buyer.name").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("buyer.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountExcludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.taxAmount").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountIncludingTaxUpper").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("remarks.drawer").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.degradedReasons).isEmpty();
    }

}


