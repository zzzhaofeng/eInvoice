package com.zhaofeng.einvoice.core.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.junit.jupiter.api.Test;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.zhaofeng.einvoice.core.model.ParseRequestContext;
import com.zhaofeng.einvoice.core.model.ParseResult;
import com.zhaofeng.einvoice.core.model.SourceFormat;
import com.zhaofeng.einvoice.core.spec.SpecAssetModels;
import com.zhaofeng.einvoice.core.spec.SpecCatalog;
import com.zhaofeng.einvoice.core.support.QrSupport;
import com.zhaofeng.einvoice.core.testing.TestFontSupport;

class InvoiceParsingServiceTest {

    private final InvoiceParsingService service = new InvoiceParsingService();

    @Test
    void shouldParseXmlInvoiceUsingFirstPassMappings() {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "sample.xml";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(sampleXml().getBytes(StandardCharsets.UTF_8), requestContext);

        assertThat(result.document.documentInfo.invoiceNumber).isEqualTo("23442000000000130159");
        assertThat(result.document.documentInfo.invoiceTypeCode).isEqualTo("02");
        assertThat(result.document.documentInfo.invoiceTypeName)
                .isEqualTo("\u5dee\u989d\u5f81\u7a0e\u53d1\u7968");
        assertThat(result.document.documentInfo.platformNumber).isEqualTo("PT001");
        assertThat(result.document.seller.name).isEqualTo("SELLER LTD");
        assertThat(result.document.buyer.name).isEqualTo("BUYER LTD");
        assertThat(result.document.totals.amountIncludingTax).isEqualByComparingTo("113.00");
        assertThat(result.document.lineItems).hasSize(1);
        assertThat(result.document.lineItems.get(0).name).isEqualTo("Consulting Service");
        assertThat(result.document.additionalInfo.remark).isEqualTo("Additional remark");
        assertThat(result.document.additionalInfo.additions).hasSize(1);
        assertThat(result.document.remarks.paymentChannel).isEqualTo("BANK");
        assertThat(result.document.remarks.bankInfos).hasSize(2);
        assertThat(result.document.remarks.bankInfos)
                .extracting(bankInfo -> bankInfo.party, bankInfo -> bankInfo.bankName, bankInfo -> bankInfo.bankAccount)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple("buyer", "BUYER BANK", "6217000000000000000"),
                        org.assertj.core.groups.Tuple.tuple("seller", "SELLER BANK", "6222020202020202"));
        assertThat(result.document.buyer.bankName).isEqualTo("BUYER BANK");
        assertThat(result.document.buyer.bankAccount).isEqualTo("6217000000000000000");
        assertThat(result.document.seller.bankName).isEqualTo("SELLER BANK");
        assertThat(result.document.seller.bankAccount).isEqualTo("6222020202020202");
        assertThat(result.document.taxSupervisionInfo.taxBureauCode).isEqualTo("14400000000");
        assertThat(result.document.documentInfo.qrInfo.version).isEqualTo("01");
        assertThat(result.document.documentInfo.qrInfo.invoiceTypeCode).isEqualTo("32");
        assertThat(result.document.documentInfo.qrInfo.invoiceNumber).isEqualTo("23442000000000130159");
        assertThat(result.document.documentInfo.qrInfo.amountIncludingTax).isEqualByComparingTo("113.00");
        assertThat(result.document.documentInfo.qrInfo.issueDate).isEqualTo("20241126");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys("additionalInfo.remark", "additionalInfo.additions", "additionalInfo.transactionRecords",
                        "buyer.bankName", "buyer.bankAccount", "seller.bankName", "seller.bankAccount",
                        "documentInfo.platformNumber", "documentInfo.qrInfo.version",
                        "documentInfo.qrInfo.invoiceTypeCode", "documentInfo.qrInfo.invoiceNumber",
                        "documentInfo.qrInfo.amountIncludingTax", "documentInfo.qrInfo.issueDate");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.qrInfo.version").strategy)
                .isEqualTo("xml-derived");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.qrInfo.issueDate").strategy)
                .isEqualTo("xml-derived");
        assertThat(completenessStatus(result, "buyer.bankName")).isEqualTo("PRESENT");
        assertThat(completenessStatus(result, "buyer.bankAccount")).isEqualTo("PRESENT");
        assertThat(completenessStatus(result, "seller.bankName")).isEqualTo("PRESENT");
        assertThat(completenessStatus(result, "seller.bankAccount")).isEqualTo("PRESENT");
        assertThat(completenessStatus(result, "documentInfo.platformNumber")).isEqualTo("PRESENT");
        assertThat(completenessStatus(result, "remarks.paymentChannel")).isEqualTo("PRESENT");
        assertThat(completenessStatus(result, "remarks.transactionNumber")).isEqualTo("PRESENT");
        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.XML);
        assertThat(result.metadata.extractionMode).isEqualTo("xml-structured");
        assertThat(result.metadata.evidenceFlags).contains("xml-structured");
        assertThat(completenessStatus(result, "documentInfo.qrInfo.version")).isEqualTo("PRESENT");
        assertThat(completenessStatus(result, "documentInfo.qrInfo.invoiceTypeCode")).isEqualTo("PRESENT");
        assertThat(completenessStatus(result, "documentInfo.qrInfo.invoiceNumber")).isEqualTo("PRESENT");
        assertThat(completenessStatus(result, "documentInfo.qrInfo.amountIncludingTax")).isEqualTo("PRESENT");
        assertThat(completenessStatus(result, "documentInfo.qrInfo.issueDate")).isEqualTo("PRESENT");
        assertThat(completenessStatus(result, "documentInfo.qrInfo.crc")).isEqualTo("NOT_VISIBLE");
    }

    @Test
    void shouldParseOfdByReadingOriginalInvoiceXml() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "sample.ofd";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildOfd(sampleXml()), requestContext);

        assertThat(result.document.documentInfo.invoiceNumber).isEqualTo("23442000000000130159");
        assertThat(result.document.documentInfo.platformNumber).isEqualTo("PT001");
        assertThat(result.document.documentInfo.qrInfo.version).isEqualTo("01");
        assertThat(result.document.documentInfo.qrInfo.invoiceTypeCode).isEqualTo("32");
        assertThat(result.document.documentInfo.qrInfo.invoiceNumber).isEqualTo("23442000000000130159");
        assertThat(result.document.documentInfo.qrInfo.amountIncludingTax).isEqualByComparingTo("113.00");
        assertThat(result.document.documentInfo.qrInfo.issueDate).isEqualTo("20241126");
        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.OFD);
        assertThat(result.metadata.ofdEmbeddedXmlEntry).endsWith("original_invoice.xml");
        assertThat(result.metadata.ofdParseStrategy).isEqualTo("embedded-xml");
        assertThat(result.metadata.extractionMode).isEqualTo("ofd-embedded-xml");
        assertThat(result.metadata.evidenceFlags).contains("embedded-xml");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.qrInfo.invoiceTypeCode").strategy)
                .isEqualTo("xml-derived");
        assertThat(completenessStatus(result, "documentInfo.qrInfo.version")).isEqualTo("PRESENT");
        assertThat(completenessStatus(result, "documentInfo.qrInfo.issueDate")).isEqualTo("PRESENT");
        assertThat(completenessStatus(result, "documentInfo.qrInfo.crc")).isEqualTo("NOT_VISIBLE");
    }

    @Test
    void shouldKeepXmlAndOfdEmbeddedXmlParityForCommonStructuredFields() throws Exception {
        ParseResult xmlResult = parseXmlSample("sample.xml", sampleXml());
        ParseResult ofdResult = parseOfdEmbeddedXmlSample("sample.ofd", sampleXml());

        assertStructuredCommonParity(xmlResult, ofdResult);
    }

    @Test
    void shouldKeepPdfAndOfdStructuredLayoutParityForBaseDigitalSpecial() throws Exception {
        SpecCatalog specCatalog = new SpecCatalog();
        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog.findPdfLayoutProfile("base-digital-special")
                .orElseThrow();
        SpecAssetModels.RegionDefinition region = findRegion(profile, "base-special-standard-line-items");

        java.util.List<String> headerTokens = new java.util.ArrayList<>();
        headerTokens.add(findAnchor(profile, "base-special-line-items-header").text);
        region.columns.stream()
                .map(column -> column.keywords.get(0))
                .forEach(headerTokens::add);

        String titleLine = findAnchor(profile, "base-special-title-number-line").text + " "
                + profile.detectionKeywords.get(2) + ":23442000000000130194";
        String issueDateLine = findAnchor(profile, "base-special-issue-date-line").text + ":" + "2024-01-06";
        String partyNameLine = "\u8d2d \u540d\u79f0:BUYER LTD \u9500 \u540d\u79f0:SELLER LTD";
        String partyTaxIdLine = findAnchor(profile, "base-special-party-tax-id-line").text + ":91310000BUYER00001 "
                + findAnchor(profile, "base-special-party-tax-id-line").text + ":91440000SELLER0001";
        String totalLine = splitTwoCharacterAnchor(findAnchor(profile, "base-special-line-items-total").text)
                + " 100.00 13.00";
        String totalAmountLine = findAnchor(profile, "base-special-total-amount-line").text + " UPPER-AMOUNT "
                + "\uff08\u5c0f\u5199\uff09113.00";
        String buyerBankLine = "\u8d2d\u65b9\u5f00\u6237\u94f6\u884c:BUYER BANK; \u94f6\u884c\u8d26\u53f7:6217000000000000000;";
        String sellerBankLine = "\u9500\u65b9\u5f00\u6237\u94f6\u884c:SELLER BANK; \u94f6\u884c\u8d26\u53f7:6222020202020202;";
        String payeeReviewerLine = "\u6536\u6b3e\u4eba:Payee A; \u590d\u6838\u4eba:Reviewer A;";
        String paymentLine = "\u652f\u4ed8\u6e20\u9053:BANK; \u4ea4\u6613\u5355\u53f7:TXN-BASE-SPECIAL-001;";
        String drawerLine = findAnchor(profile, "base-special-drawer-line").text + ":Drawer A";

        ParseResult pdfResult = service.parse(
                buildBaseDigitalSpecialStructuredPdfLayoutSample(
                        titleLine,
                        issueDateLine,
                        partyNameLine,
                        partyTaxIdLine,
                        headerTokens,
                        totalLine,
                        totalAmountLine,
                        buyerBankLine,
                        sellerBankLine,
                        payeeReviewerLine,
                        paymentLine,
                        drawerLine),
                parseLayoutRequest("base-special-layout.pdf", "base-digital-special"));
        ParseResult ofdResult = service.parse(
                buildPagedStructuredOfdByPositionedTokens(
                        new PositionedToken[][] {
                                {token(40, titleLine)},
                                {token(40, issueDateLine)},
                                {token(40, partyNameLine)},
                                {token(40, partyTaxIdLine)},
                                {
                                        token(40, headerTokens.get(0)),
                                        token(155, headerTokens.get(1)),
                                        token(235, headerTokens.get(2)),
                                        token(285, headerTokens.get(3)),
                                        token(335, headerTokens.get(4)),
                                        token(395, headerTokens.get(5)),
                                        token(455, headerTokens.get(6)),
                                        token(540, headerTokens.get(7))
                                },
                                {
                                        token(40, "*CONSULTING"),
                                        token(155, "MODEL-A"),
                                        token(235, "ITEM"),
                                        token(285, "1"),
                                        token(335, "100.00"),
                                        token(395, "100.00"),
                                        token(455, "13%"),
                                        token(540, "13.00")
                                },
                                {token(40, totalLine)},
                                {token(40, totalAmountLine)},
                                {token(40, buyerBankLine)},
                                {token(40, sellerBankLine)},
                                {token(40, payeeReviewerLine)},
                                {token(40, paymentLine)},
                                {token(40, drawerLine)}
                        }),
                parseLayoutRequest("base-special-layout.ofd", "base-digital-special"));

        assertStructuredLayoutParity(pdfResult, ofdResult, "base-digital-special", "TXN-BASE-SPECIAL-001");
    }

    @Test
    void shouldKeepPdfAndOfdStructuredLayoutParityForBaseDigitalNormal() throws Exception {
        SpecCatalog specCatalog = new SpecCatalog();
        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog.findPdfLayoutProfile("base-digital-normal")
                .orElseThrow();
        SpecAssetModels.RegionDefinition region = findRegion(profile, "base-normal-standard-line-items");

        java.util.List<String> headerTokens = new java.util.ArrayList<>();
        headerTokens.add(findAnchor(profile, "base-normal-line-items-header").text);
        region.columns.stream()
                .map(column -> column.keywords.get(0))
                .forEach(headerTokens::add);

        String titleLine = findAnchor(profile, "base-normal-title-line").text;
        String invoiceNumberLine = findAnchor(profile, "base-normal-invoice-number-line").text + ":23442000000000130195";
        String issueDateLine = findAnchor(profile, "base-normal-issue-date-line").text + ":2024-01-06";
        String sellerNameLine = findAnchor(profile, "base-normal-seller-name-line").text + ":SELLER LTD";
        String sellerTaxIdLine = findAnchor(profile, "base-normal-seller-tax-id-line").text + ":91440000SELLER0001";
        String buyerNameLine = findAnchor(profile, "base-normal-buyer-name-line").text + ":BUYER LTD";
        String buyerTaxIdLine = findAnchor(profile, "base-normal-buyer-tax-id-line").text + ":91310000BUYER00001";
        String totalLine = findAnchor(profile, "base-normal-total-line").text + " 100.00";
        String taxLine = findAnchor(profile, "base-normal-tax-line").text + " 13.00";
        String totalAmountUpperLine = findAnchor(profile, "base-normal-total-amount-upper-line").text
                + " UPPER-AMOUNT";
        String totalAmountLowerLine = findAnchor(profile, "base-normal-total-amount-lower-line").text + "113.00";
        String remarkHeaderLine = findAnchor(profile, "base-normal-remark-header").text;
        String buyerBankLine = "\u8d2d\u65b9\u5f00\u6237\u94f6\u884c:BUYER BANK; \u94f6\u884c\u8d26\u53f7:6217000000000000000;";
        String sellerBankLine = "\u9500\u65b9\u5f00\u6237\u94f6\u884c:SELLER BANK; \u94f6\u884c\u8d26\u53f7:6222020202020202;";
        String payeeReviewerLine = "\u6536\u6b3e\u4eba:Payee A; \u590d\u6838\u4eba:Reviewer A;";
        String paymentLine = "\u652f\u4ed8\u6e20\u9053:BANK; \u4ea4\u6613\u5355\u53f7:TXN-BASE-NORMAL-002;";
        String drawerLine = findAnchor(profile, "base-normal-drawer-line").text + ":Drawer A";

        ParseResult pdfResult = service.parse(
                buildBaseDigitalNormalStructuredPdfLayoutSample(
                        titleLine,
                        invoiceNumberLine,
                        issueDateLine,
                        sellerNameLine,
                        sellerTaxIdLine,
                        buyerNameLine,
                        buyerTaxIdLine,
                        headerTokens,
                        totalLine,
                        taxLine,
                        totalAmountUpperLine,
                        totalAmountLowerLine,
                        remarkHeaderLine,
                        buyerBankLine,
                        sellerBankLine,
                        payeeReviewerLine,
                        paymentLine,
                        drawerLine),
                parseLayoutRequest("base-normal-layout.pdf", "base-digital-normal"));
        ParseResult ofdResult = service.parse(
                buildPagedStructuredOfdByPositionedTokens(
                        new PositionedToken[][] {
                                {token(40, titleLine)},
                                {token(40, invoiceNumberLine)},
                                {token(40, issueDateLine)},
                                {token(40, sellerNameLine)},
                                {token(40, sellerTaxIdLine)},
                                {token(40, buyerNameLine)},
                                {token(40, buyerTaxIdLine)},
                                {
                                        token(40, headerTokens.get(0)),
                                        token(155, headerTokens.get(1)),
                                        token(235, headerTokens.get(2)),
                                        token(285, headerTokens.get(3)),
                                        token(335, headerTokens.get(4)),
                                        token(395, headerTokens.get(5)),
                                        token(455, headerTokens.get(6)),
                                        token(540, headerTokens.get(7))
                                },
                                {
                                        token(40, "*SOFTWARE"),
                                        token(155, "MODEL-A"),
                                        token(235, "ITEM"),
                                        token(285, "1"),
                                        token(335, "100.00"),
                                        token(395, "100.00"),
                                        token(455, "13%"),
                                        token(540, "13.00")
                                },
                                {token(40, totalLine)},
                                {token(40, taxLine)},
                                {token(40, totalAmountUpperLine)},
                                {token(40, totalAmountLowerLine)},
                                {token(40, remarkHeaderLine)},
                                {token(40, buyerBankLine)},
                                {token(40, sellerBankLine)},
                                {token(40, payeeReviewerLine)},
                                {token(40, paymentLine)},
                                {token(40, drawerLine)}
                        }),
                parseLayoutRequest("base-normal-layout.ofd", "base-digital-normal"));

        assertStructuredLayoutParity(pdfResult, ofdResult, "base-digital-normal", "TXN-BASE-NORMAL-002");
    }

    @Test
    void shouldKeepPdfAndOfdStructuredLayoutParityForDigitalToll() throws Exception {
        SpecCatalog specCatalog = new SpecCatalog();
        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog.findPdfLayoutProfile("digital-toll")
                .orElseThrow();
        SpecAssetModels.RegionDefinition region = findRegion(profile, "toll-line-items");

        java.util.List<String> headerTokens = new java.util.ArrayList<>();
        headerTokens.add(findAnchor(profile, "toll-line-items-header").text);
        region.columns.stream()
                .map(column -> column.keywords.get(0))
                .forEach(headerTokens::add);

        String titleLine = "\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09";
        String labelLine = profile.detectionKeywords.get(4);
        String invoiceNumberLine = profile.detectionKeywords.get(1) + ":23442000000000130196";
        String issueDateLine = profile.detectionKeywords.get(2) + ":2024-01-06";
        String sellerNameLine = "\u9500\u552e\u65b9\u540d\u79f0:SELLER LTD";
        String sellerTaxIdLine = "\u9500\u552e\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91440000SELLER0001";
        String buyerNameLine = "\u8d2d\u4e70\u65b9\u540d\u79f0:BUYER LTD";
        String buyerTaxIdLine = "\u8d2d\u4e70\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91310000BUYER00001";
        String lineItemLine = "*TOLL-SERVICE CAR-001 TYPE-A 2024-01-06 2024-01-06 100.00 9% 9.00";
        String totalLine = findAnchor(profile, "toll-line-items-footer-total").text + " 100.00";
        String taxLine = "\u7a0e\u989d 9.00";
        String totalAmountUpperLine = "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5927\u5199\uff09UPPER-AMOUNT";
        String totalAmountLowerLine = "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5c0f\u5199\uff09109.00";
        String drawerLine = findAnchor(profile, "toll-line-items-footer-drawer").text + ":Drawer A";

        ParseResult pdfResult = service.parse(
                buildPdfFromTextLines(
                        titleLine,
                        labelLine,
                        invoiceNumberLine,
                        issueDateLine,
                        sellerNameLine,
                        sellerTaxIdLine,
                        buyerNameLine,
                        buyerTaxIdLine,
                        String.join(" ", headerTokens),
                        lineItemLine,
                        totalLine,
                        taxLine,
                        totalAmountUpperLine,
                        totalAmountLowerLine,
                        drawerLine),
                parseLayoutRequest("digital-toll-layout.pdf", "digital-toll"));
        ParseResult ofdResult = service.parse(
                buildPagedStructuredOfdByTokens(
                        new String[][] {
                                {titleLine},
                                {labelLine},
                                {invoiceNumberLine},
                                {issueDateLine},
                                {sellerNameLine},
                                {sellerTaxIdLine},
                                {buyerNameLine},
                                {buyerTaxIdLine},
                                headerTokens.toArray(String[]::new),
                                {"*TOLL-SERVICE", "CAR-001", "TYPE-A", "2024-01-06", "2024-01-06", "100.00", "9%", "9.00"},
                                {findAnchor(profile, "toll-line-items-footer-total").text, "100.00"},
                                {"\u7a0e\u989d", "9.00"},
                                {"\u4ef7\u7a0e\u5408\u8ba1\uff08\u5927\u5199\uff09UPPER-AMOUNT"},
                                {"\u4ef7\u7a0e\u5408\u8ba1\uff08\u5c0f\u5199\uff09109.00"},
                                {drawerLine}
                        }),
                parseLayoutRequest("digital-toll-layout.ofd", "digital-toll"));

        assertTollStructuredLayoutParity(pdfResult, ofdResult);
    }

    @Test
    void shouldKeepPdfAndOfdStructuredLayoutParityForConstructionService() throws Exception {
        SpecCatalog specCatalog = new SpecCatalog();
        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog
                .findPdfLayoutProfile("digital-construction-service")
                .orElseThrow();
        SpecAssetModels.RegionDefinition region = findRegion(profile, "construction-service-line-items");

        java.util.List<String> headerTokens = new java.util.ArrayList<>();
        headerTokens.add(findAnchor(profile, "construction-service-line-items-header").text);
        region.columns.stream()
                .map(column -> column.keywords.get(0))
                .forEach(headerTokens::add);

        String titleLine = "\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09";
        String labelLine = profile.detectionKeywords.get(4);
        String invoiceNumberLine = profile.detectionKeywords.get(1) + ":23442000000000130197";
        String issueDateLine = profile.detectionKeywords.get(2) + ":2024-01-06";
        String sellerNameLine = "\u9500\u552e\u65b9\u540d\u79f0:SELLER LTD";
        String sellerTaxIdLine = "\u9500\u552e\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91440000SELLER0001";
        String buyerNameLine = "\u8d2d\u4e70\u65b9\u540d\u79f0:BUYER LTD";
        String buyerTaxIdLine = "\u8d2d\u4e70\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91310000BUYER00001";
        String lvatLine = profile.detectionKeywords.get(5) + ":LVAT-001";
        String crossRegionLine = profile.detectionKeywords.get(6) + ":Y";
        String lineItemLine = "*CONSTRUCTION SITE-A ITEM-A 100.00 9% 9.00";
        String totalLine = "\u5408\u8ba1 100.00";
        String taxLine = "\u7a0e\u989d 9.00";
        String totalAmountUpperLine = "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5927\u5199\uff09UPPER-AMOUNT";
        String totalAmountLowerLine = "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5c0f\u5199\uff09109.00";
        String drawerLine = findAnchor(profile, "construction-service-line-items-footer-drawer").text + ":Drawer A";

        ParseResult pdfResult = service.parse(
                buildPdfFromTextLines(
                        titleLine,
                        labelLine,
                        invoiceNumberLine,
                        issueDateLine,
                        sellerNameLine,
                        sellerTaxIdLine,
                        buyerNameLine,
                        buyerTaxIdLine,
                        lvatLine,
                        crossRegionLine,
                        String.join(" ", headerTokens),
                        lineItemLine,
                        totalLine,
                        taxLine,
                        totalAmountUpperLine,
                        totalAmountLowerLine,
                        drawerLine),
                parseLayoutRequest("digital-construction-service-layout.pdf", "digital-construction-service"));
        ParseResult ofdResult = service.parse(
                buildPagedStructuredOfdByTokens(
                        new String[][] {
                                {titleLine},
                                {labelLine},
                                {invoiceNumberLine},
                                {issueDateLine},
                                {sellerNameLine},
                                {sellerTaxIdLine},
                                {buyerNameLine},
                                {buyerTaxIdLine},
                                {lvatLine},
                                {crossRegionLine},
                                headerTokens.toArray(String[]::new),
                                {"*CONSTRUCTION", "SITE-A", "ITEM-A", "100.00", "9%", "9.00"},
                                {"\u5408\u8ba1 100.00"},
                                {"\u7a0e\u989d 9.00"},
                                {"\u4ef7\u7a0e\u5408\u8ba1\uff08\u5927\u5199\uff09UPPER-AMOUNT"},
                                {"\u4ef7\u7a0e\u5408\u8ba1\uff08\u5c0f\u5199\uff09109.00"},
                                {drawerLine}
                        }),
                parseLayoutRequest("digital-construction-service-layout.ofd", "digital-construction-service"));

        assertConstructionServiceStructuredLayoutParity(pdfResult, ofdResult);
    }

    @Test
    void shouldKeepPdfAndOfdStructuredLayoutParityForRealEstateLease() throws Exception {
        SpecCatalog specCatalog = new SpecCatalog();
        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog
                .findPdfLayoutProfile("digital-real-estate-lease")
                .orElseThrow();
        SpecAssetModels.RegionDefinition region = findRegion(profile, "real-estate-lease-standard-line-items");

        java.util.List<String> headerTokens = new java.util.ArrayList<>();
        headerTokens.add(findAnchor(profile, "real-estate-lease-fields-footer").text);
        region.columns.stream()
                .map(column -> column.keywords.get(0))
                .forEach(headerTokens::add);

        String titleLine = "\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09";
        String labelLine = profile.detectionKeywords.get(4);
        String invoiceNumberLine = findAnchor(profile, "real-estate-lease-invoice-number-line").text + ":23442000000000130198";
        String issueDateLine = findAnchor(profile, "real-estate-lease-issue-date-line").text + ":2024-01-06";
        String sellerNameLine = findAnchor(profile, "real-estate-lease-seller-name-line").text + ":SELLER LTD";
        String sellerTaxIdLine = findAnchor(profile, "real-estate-lease-seller-tax-id-line").text + ":91440000SELLER0001";
        String buyerNameLine = findAnchor(profile, "real-estate-lease-buyer-name-line").text + ":BUYER LTD";
        String buyerTaxIdLine = findAnchor(profile, "real-estate-lease-buyer-tax-id-line").text + ":91310000BUYER00001";
        String addressLabel = findAnchor(profile, "real-estate-lease-address").text;
        String termLabel = findAnchor(profile, "real-estate-lease-term").text;
        String crossRegionLabel = findAnchor(profile, "real-estate-lease-cross-region").text;
        String warrantLabel = findAnchor(profile, "real-estate-lease-warrant-number-alt").text;
        String plateLabel = findAnchor(profile, "real-estate-lease-plate-number").text;
        String totalLine = findAnchor(profile, "real-estate-lease-total-line").text + " 300.00";
        String totalAmountUpperLine = findAnchor(profile, "real-estate-lease-total-amount-upper-line").text
                + " UPPER-AMOUNT";
        String totalAmountLowerLine = findAnchor(profile, "real-estate-lease-total-amount-lower-line").text + "327.00";
        String drawerLine = findAnchor(profile, "real-estate-lease-drawer-line").text + ":Drawer A";

        ParseResult pdfResult = service.parse(
                buildRealEstateLeaseStructuredPdfLayoutSample(
                        titleLine,
                        labelLine,
                        invoiceNumberLine,
                        issueDateLine,
                        sellerNameLine,
                        sellerTaxIdLine,
                        buyerNameLine,
                        buyerTaxIdLine,
                        addressLabel,
                        termLabel,
                        crossRegionLabel,
                        warrantLabel,
                        plateLabel,
                        headerTokens,
                        totalLine,
                        totalAmountUpperLine,
                        totalAmountLowerLine,
                        drawerLine),
                parseLayoutRequest("real-estate-lease-layout.pdf", "digital-real-estate-lease"));
        ParseResult ofdResult = service.parse(
                buildPagedStructuredOfdByPositionedTokens(
                        new PositionedToken[][] {
                                {token(40, titleLine)},
                                {token(40, labelLine)},
                                {token(40, invoiceNumberLine)},
                                {token(40, issueDateLine)},
                                {token(40, sellerNameLine)},
                                {token(40, sellerTaxIdLine)},
                                {token(40, buyerNameLine)},
                                {token(40, buyerTaxIdLine)},
                                {token(40, addressLabel), token(190, "ADDR-003")},
                                {token(40, termLabel), token(190, "2024-03-01 to 2025-02-28")},
                                {token(40, crossRegionLabel), token(190, "Y")},
                                {token(40, warrantLabel), token(240, "WARRANT-003")},
                                {token(40, plateLabel), token(190, "PLATE-003")},
                                {
                                        token(40, headerTokens.get(0)),
                                        token(155, headerTokens.get(1)),
                                        token(235, headerTokens.get(2)),
                                        token(285, headerTokens.get(3)),
                                        token(335, headerTokens.get(4)),
                                        token(395, headerTokens.get(5)),
                                        token(455, headerTokens.get(6)),
                                        token(540, headerTokens.get(7))
                                },
                                {
                                        token(40, "*LEASE-SERVICE"),
                                        token(155, "WARRANT-003"),
                                        token(235, "UNIT"),
                                        token(285, "1"),
                                        token(335, "300.00"),
                                        token(395, "300.00"),
                                        token(455, "9%"),
                                        token(540, "27.00")
                                },
                                {token(40, totalLine)},
                                {token(40, "\u7a0e\u989d 27.00")},
                                {token(40, totalAmountUpperLine)},
                                {token(40, totalAmountLowerLine)},
                                {token(40, drawerLine)}
                        }),
                parseLayoutRequest("real-estate-lease-layout.ofd", "digital-real-estate-lease"));

        assertRealEstateLeaseStructuredLayoutParity(pdfResult, ofdResult);
    }

    @Test
    void shouldKeepPdfAndOfdStructuredLayoutParityForRealEstateSale() throws Exception {
        SpecCatalog specCatalog = new SpecCatalog();
        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog
                .findPdfLayoutProfile("digital-real-estate-sale")
                .orElseThrow();
        SpecAssetModels.RegionDefinition region = findRegion(profile, "real-estate-sale-standard-line-items");

        java.util.List<String> headerTokens = new java.util.ArrayList<>();
        headerTokens.add(findAnchor(profile, "real-estate-sale-fields-footer").text);
        region.columns.stream()
                .map(column -> column.keywords.get(0))
                .forEach(headerTokens::add);

        String titleLine = "\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09";
        String labelLine = profile.detectionKeywords.get(4);
        String invoiceNumberLine = findAnchor(profile, "real-estate-sale-invoice-number-line").text + ":23442000000000130199";
        String issueDateLine = findAnchor(profile, "real-estate-sale-issue-date-line").text + ":2024-01-06";
        String sellerNameLine = findAnchor(profile, "real-estate-sale-seller-name-line").text + ":SELLER LTD";
        String sellerTaxIdLine = findAnchor(profile, "real-estate-sale-seller-tax-id-line").text + ":91440000SELLER0001";
        String buyerNameLine = findAnchor(profile, "real-estate-sale-buyer-name-line").text + ":BUYER LTD";
        String buyerTaxIdLine = findAnchor(profile, "real-estate-sale-buyer-tax-id-line").text + ":91310000BUYER00001";
        String unitNumberLabel = findAnchor(profile, "real-estate-sale-unit-number-alt").text;
        String addressLabel = findAnchor(profile, "real-estate-sale-address").text;
        String landProjectLabel = findAnchor(profile, "real-estate-sale-land-project-number").text;
        String crossRegionLabel = findAnchor(profile, "real-estate-sale-cross-region").text;
        String approvedTaxPriceLabel = findAnchor(profile, "real-estate-sale-approved-tax-price").text;
        String actualTransactionLabel = findAnchor(profile, "real-estate-sale-actual-transaction-amount-alt").text;
        String warrantLabel = findAnchor(profile, "real-estate-sale-warrant-number-alt").text;
        String totalLine = findAnchor(profile, "real-estate-sale-total-line").text + " 300.00";
        String totalAmountUpperLine = findAnchor(profile, "real-estate-sale-total-amount-upper-line").text
                + " UPPER-AMOUNT";
        String totalAmountLowerLine = findAnchor(profile, "real-estate-sale-total-amount-lower-line").text + "327.00";
        String drawerLine = findAnchor(profile, "real-estate-sale-drawer-line").text + ":Drawer A";

        ParseResult pdfResult = service.parse(
                buildRealEstateSaleStructuredPdfLayoutSample(
                        titleLine,
                        labelLine,
                        invoiceNumberLine,
                        issueDateLine,
                        sellerNameLine,
                        sellerTaxIdLine,
                        buyerNameLine,
                        buyerTaxIdLine,
                        unitNumberLabel,
                        addressLabel,
                        landProjectLabel,
                        crossRegionLabel,
                        approvedTaxPriceLabel,
                        actualTransactionLabel,
                        warrantLabel,
                        headerTokens,
                        totalLine,
                        totalAmountUpperLine,
                        totalAmountLowerLine,
                        drawerLine),
                parseLayoutRequest("real-estate-sale-layout.pdf", "digital-real-estate-sale"));
        ParseResult ofdResult = service.parse(
                buildPagedStructuredOfdByPositionedTokens(
                        new PositionedToken[][] {
                                {token(40, titleLine)},
                                {token(40, labelLine)},
                                {token(40, invoiceNumberLine)},
                                {token(40, issueDateLine)},
                                {token(40, sellerNameLine)},
                                {token(40, sellerTaxIdLine)},
                                {token(40, buyerNameLine)},
                                {token(40, buyerTaxIdLine)},
                                {token(40, unitNumberLabel), token(250, "UNIT-003")},
                                {token(40, addressLabel), token(190, "ADDR-003")},
                                {token(40, landProjectLabel), token(230, "LVAT-003")},
                                {token(40, crossRegionLabel), token(190, "N")},
                                {token(40, approvedTaxPriceLabel), token(190, "2880000.00")},
                                {token(40, actualTransactionLabel), token(250, "3000000.00")},
                                {token(40, warrantLabel), token(240, "WARRANT-003")},
                                {
                                        token(40, headerTokens.get(0)),
                                        token(155, headerTokens.get(1)),
                                        token(235, headerTokens.get(2)),
                                        token(285, headerTokens.get(3)),
                                        token(335, headerTokens.get(4)),
                                        token(395, headerTokens.get(5)),
                                        token(455, headerTokens.get(6)),
                                        token(540, headerTokens.get(7))
                                },
                                {
                                        token(40, "*SALE-SERVICE"),
                                        token(155, "WARRANT-003"),
                                        token(235, "UNIT"),
                                        token(285, "1"),
                                        token(335, "300.00"),
                                        token(395, "300.00"),
                                        token(455, "9%"),
                                        token(540, "27.00")
                                },
                                {token(40, totalLine)},
                                {token(40, "\u7a0e\u989d 27.00")},
                                {token(40, totalAmountUpperLine)},
                                {token(40, totalAmountLowerLine)},
                                {token(40, drawerLine)}
                        }),
                parseLayoutRequest("real-estate-sale-layout.ofd", "digital-real-estate-sale"));

        assertRealEstateSaleStructuredLayoutParity(pdfResult, ofdResult);
    }

    @Test
    void shouldFallbackToLayoutRegionForRealEstateLeaseWhenTableColumnsMissing() throws Exception {
        SpecCatalog specCatalog = new SpecCatalog();
        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog
                .findPdfLayoutProfile("digital-real-estate-lease")
                .orElseThrow();

        String titleLine = "\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09";
        String labelLine = profile.detectionKeywords.get(4);
        String invoiceNumberLine = findAnchor(profile, "real-estate-lease-invoice-number-line").text + ":23442000000000990001";
        String issueDateLine = findAnchor(profile, "real-estate-lease-issue-date-line").text + ":2024-02-06";
        String sellerNameLine = findAnchor(profile, "real-estate-lease-seller-name-line").text + ":SELLER LTD";
        String sellerTaxIdLine = findAnchor(profile, "real-estate-lease-seller-tax-id-line").text + ":91440000SELLER0001";
        String buyerNameLine = findAnchor(profile, "real-estate-lease-buyer-name-line").text + ":BUYER LTD";
        String buyerTaxIdLine = findAnchor(profile, "real-estate-lease-buyer-tax-id-line").text + ":91310000BUYER00001";
        String addressLine = findAnchor(profile, "real-estate-lease-address").text + ":ADDR-REGION";
        String termLine = findAnchor(profile, "real-estate-lease-term").text + ":2024-03-01 to 2025-02-28";
        String crossRegionLine = findAnchor(profile, "real-estate-lease-cross-region").text + ":Y";
        String warrantLine = findAnchor(profile, "real-estate-lease-warrant-number-alt").text + ":WARRANT-REGION";
        String plateLine = findAnchor(profile, "real-estate-lease-plate-number").text + ":PLATE-REGION";
        String headerLine = findAnchor(profile, "real-estate-lease-fields-footer").text;
        String lineItemLine = "*LEASE-SERVICE WARRANT-REGION UNIT 1 300.00 300.00 9% 27.00";
        String totalLine = findAnchor(profile, "real-estate-lease-total-line").text + " 300.00";
        String taxLine = findAnchor(profile, "real-estate-lease-tax-line").text + " 27.00";
        String totalAmountUpperLine = findAnchor(profile, "real-estate-lease-total-amount-upper-line").text
                + " UPPER-AMOUNT";
        String totalAmountLowerLine = findAnchor(profile, "real-estate-lease-total-amount-lower-line").text + "327.00";
        String drawerLine = findAnchor(profile, "real-estate-lease-drawer-line").text + ":Drawer Region";

        ParseResult result = service.parse(
                buildPdfFromTextLines(
                        titleLine,
                        labelLine,
                        invoiceNumberLine,
                        issueDateLine,
                        sellerNameLine,
                        sellerTaxIdLine,
                        buyerNameLine,
                        buyerTaxIdLine,
                        addressLine,
                        termLine,
                        crossRegionLine,
                        warrantLine,
                        plateLine,
                        headerLine,
                        lineItemLine,
                        totalLine,
                        taxLine,
                        totalAmountUpperLine,
                        totalAmountLowerLine,
                        drawerLine),
                parseLayoutRequest("real-estate-lease-layout-region.pdf", "digital-real-estate-lease"));

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(result.metadata.layoutProfileId).isEqualTo("digital-real-estate-lease");
        assertThat(result.metadata.extractionMode).isEqualTo("pdf-layout");
        assertThat(result.metadata.degradedReasons)
                .contains("不动产经营租赁标准明细未命中布局表格规则，已降级为布局区域解析");
        assertThat(result.document.lineItems).hasSize(1);
        assertThat(result.document.lineItems.get(0).name).isEqualTo("LEASE-SERVICE");
        assertThat(result.document.lineItems.get(0).amount).isEqualByComparingTo("300.00");
        assertThat(result.document.parseMetadata.fieldSources.get("buyer.name").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy).isEqualTo("layout-region");
    }

    @Test
    void shouldFallbackToLayoutRegionForRealEstateSaleWhenTableColumnsMissing() throws Exception {
        SpecCatalog specCatalog = new SpecCatalog();
        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog
                .findPdfLayoutProfile("digital-real-estate-sale")
                .orElseThrow();

        String titleLine = "\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09";
        String labelLine = profile.detectionKeywords.get(4);
        String invoiceNumberLine = findAnchor(profile, "real-estate-sale-invoice-number-line").text + ":23442000000000990002";
        String issueDateLine = findAnchor(profile, "real-estate-sale-issue-date-line").text + ":2024-02-07";
        String sellerNameLine = findAnchor(profile, "real-estate-sale-seller-name-line").text + ":SELLER LTD";
        String sellerTaxIdLine = findAnchor(profile, "real-estate-sale-seller-tax-id-line").text + ":91440000SELLER0001";
        String buyerNameLine = findAnchor(profile, "real-estate-sale-buyer-name-line").text + ":BUYER LTD";
        String buyerTaxIdLine = findAnchor(profile, "real-estate-sale-buyer-tax-id-line").text + ":91310000BUYER00001";
        String unitNumberLine = findAnchor(profile, "real-estate-sale-unit-number-alt").text + ":UNIT-REGION";
        String addressLine = findAnchor(profile, "real-estate-sale-address").text + ":ADDR-REGION";
        String landProjectLine = findAnchor(profile, "real-estate-sale-land-project-number").text + ":LVAT-REGION";
        String crossRegionLine = findAnchor(profile, "real-estate-sale-cross-region").text + ":N";
        String approvedTaxPriceLine = findAnchor(profile, "real-estate-sale-approved-tax-price").text + ":2880000.00";
        String actualTransactionLine = findAnchor(profile, "real-estate-sale-actual-transaction-amount-alt").text
                + ":3000000.00";
        String warrantLine = findAnchor(profile, "real-estate-sale-warrant-number-alt").text + ":WARRANT-REGION";
        String headerLine = findAnchor(profile, "real-estate-sale-fields-footer").text;
        String lineItemLine = "*SALE-SERVICE WARRANT-REGION UNIT 1 300.00 300.00 9% 27.00";
        String totalLine = findAnchor(profile, "real-estate-sale-total-line").text + " 300.00";
        String taxLine = findAnchor(profile, "real-estate-sale-tax-line").text + " 27.00";
        String totalAmountUpperLine = findAnchor(profile, "real-estate-sale-total-amount-upper-line").text
                + " UPPER-AMOUNT";
        String totalAmountLowerLine = findAnchor(profile, "real-estate-sale-total-amount-lower-line").text + "327.00";
        String drawerLine = findAnchor(profile, "real-estate-sale-drawer-line").text + ":Drawer Region";

        ParseResult result = service.parse(
                buildPdfFromTextLines(
                        titleLine,
                        labelLine,
                        invoiceNumberLine,
                        issueDateLine,
                        sellerNameLine,
                        sellerTaxIdLine,
                        buyerNameLine,
                        buyerTaxIdLine,
                        unitNumberLine,
                        addressLine,
                        landProjectLine,
                        crossRegionLine,
                        approvedTaxPriceLine,
                        actualTransactionLine,
                        warrantLine,
                        headerLine,
                        lineItemLine,
                        totalLine,
                        taxLine,
                        totalAmountUpperLine,
                        totalAmountLowerLine,
                        drawerLine),
                parseLayoutRequest("real-estate-sale-layout-region.pdf", "digital-real-estate-sale"));

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(result.metadata.layoutProfileId).isEqualTo("digital-real-estate-sale");
        assertThat(result.metadata.extractionMode).isEqualTo("pdf-layout");
        assertThat(result.metadata.degradedReasons)
                .contains("不动产销售标准明细未命中布局表格规则，已降级为布局区域解析");
        assertThat(result.document.lineItems).hasSize(1);
        assertThat(result.document.lineItems.get(0).name).isEqualTo("SALE-SERVICE");
        assertThat(result.document.lineItems.get(0).amount).isEqualByComparingTo("300.00");
        assertThat(result.document.parseMetadata.fieldSources.get("buyer.name").strategy).isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("totals.amountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy).isEqualTo("layout-region");
    }

    @Test
    void shouldKeepPdfAndOfdStructuredLayoutParityForFreightTransport() throws Exception {
        SpecCatalog specCatalog = new SpecCatalog();
        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog
                .findPdfLayoutProfile("digital-freight-transport")
                .orElseThrow();
        SpecAssetModels.RegionDefinition projectRegion = findRegion(profile, "freight-project-line-items");
        SpecAssetModels.RegionDefinition detailRegion = findRegion(profile, "freight-service-details");

        java.util.List<String> projectHeaderTokens = new java.util.ArrayList<>();
        projectHeaderTokens.add(findAnchor(profile, "freight-project-header").text);
        projectRegion.columns.stream()
                .map(column -> column.keywords.get(0))
                .forEach(projectHeaderTokens::add);
        java.util.List<String> detailHeaderTokens = new java.util.ArrayList<>();
        detailHeaderTokens.add(findAnchor(profile, "freight-detail-header").text);
        detailRegion.columns.stream()
                .map(column -> column.keywords.get(0))
                .forEach(detailHeaderTokens::add);

        String titleNumberLine = "\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09 \u53d1\u7968\u53f7\u7801:23442000000000130200";
        String labelLine = profile.detectionKeywords.get(4);
        String issueDateLine = profile.detectionKeywords.get(2) + ":2024-01-06";
        String partyNameLine = "\u8d2d \u540d\u79f0:BUYER LTD \u9500 \u540d\u79f0:SELLER LTD";
        String partyTaxIdLine = "\u4fe1 \u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91310000BUYER00001 \u4fe1 \u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91440000SELLER0001";
        String totalLine = findAnchor(profile, "freight-footer-total").text + " 100.00 9.00";
        String totalAmountLine = "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5927\u5199\uff09UPPER-AMOUNT \uff08\u5c0f\u5199\uff09109.00";
        String drawerLine = findAnchor(profile, "freight-footer-drawer").text + ":Drawer A";

        ParseResult pdfResult = service.parse(
                buildPdfFromTextLines(
                        titleNumberLine,
                        labelLine,
                        issueDateLine,
                        partyNameLine,
                        partyTaxIdLine,
                        String.join(" ", projectHeaderTokens),
                        "*FREIGHT-SERVICE UNIT 1 100.00 100.00 9% 9.00",
                        String.join(" ", detailHeaderTokens),
                        "TRUCK CAR-001 SZX SHA GOODS-A",
                        totalLine,
                        totalAmountLine,
                        drawerLine),
                parseLayoutRequest("freight-layout.pdf", "digital-freight-transport"));
        ParseResult ofdResult = service.parse(
                buildPagedStructuredOfdByTokens(
                        new String[][] {
                                {titleNumberLine},
                                {labelLine},
                                {issueDateLine},
                                {partyNameLine},
                                {partyTaxIdLine},
                                projectHeaderTokens.toArray(String[]::new),
                                {"*FREIGHT-SERVICE", "UNIT", "1", "100.00", "100.00", "9%", "9.00"},
                                detailHeaderTokens.toArray(String[]::new),
                                {"TRUCK", "CAR-001", "SZX", "SHA", "GOODS-A"},
                                {totalLine},
                                {totalAmountLine},
                                {drawerLine}
                        }),
                parseLayoutRequest("freight-layout.ofd", "digital-freight-transport"));

        assertFreightStructuredLayoutParity(pdfResult, ofdResult);
    }

    @Test
    void shouldKeepPdfAndOfdStructuredLayoutParityForPassengerTransport() throws Exception {
        SpecCatalog specCatalog = new SpecCatalog();
        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog
                .findPdfLayoutProfile("digital-passenger-transport")
                .orElseThrow();
        SpecAssetModels.RegionDefinition projectRegion = findRegion(profile, "passenger-project-line-items");
        SpecAssetModels.RegionDefinition detailRegion = findRegion(profile, "passenger-transport-details");

        java.util.List<String> projectHeaderTokens = new java.util.ArrayList<>();
        projectHeaderTokens.add(findAnchor(profile, "passenger-project-header").text);
        projectRegion.columns.stream()
                .map(column -> column.keywords.get(0))
                .forEach(projectHeaderTokens::add);
        java.util.List<String> detailHeaderTokens = new java.util.ArrayList<>();
        detailHeaderTokens.add(findAnchor(profile, "passenger-detail-header").text);
        detailRegion.columns.stream()
                .map(column -> column.keywords.get(0))
                .forEach(detailHeaderTokens::add);

        String titleNumberLine = "\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09 \u53d1\u7968\u53f7\u7801:23442000000000130201";
        String labelLine = profile.detectionKeywords.get(4);
        String issueDateLine = profile.detectionKeywords.get(2) + ":2024-01-06";
        String partyNameLine = "\u8d2d \u540d\u79f0:BUYER LTD \u9500 \u540d\u79f0:SELLER LTD";
        String partyTaxIdLine = "\u4fe1 \u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91310000BUYER00001 \u4fe1 \u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91440000SELLER0001";
        String totalLine = findAnchor(profile, "passenger-footer-total").text + " 100.00 9.00";
        String totalAmountLine = "\u4ef7\u7a0e\u5408\u8ba1\uff08\u5927\u5199\uff09UPPER-AMOUNT \uff08\u5c0f\u5199\uff09109.00";
        String drawerLine = findAnchor(profile, "passenger-footer-drawer").text + ":Drawer A";

        ParseResult pdfResult = service.parse(
                buildPdfFromTextLines(
                        titleNumberLine,
                        labelLine,
                        issueDateLine,
                        partyNameLine,
                        partyTaxIdLine,
                        String.join(" ", projectHeaderTokens),
                        "*PASSENGER-SERVICE 100.00 1 100.00 9% 9.00",
                        String.join(" ", detailHeaderTokens),
                        "TRAVELER-A ID-A 2024-01-06 SZX PEK GRADE-A TRAIN",
                        totalLine,
                        totalAmountLine,
                        drawerLine),
                parseLayoutRequest("passenger-layout.pdf", "digital-passenger-transport"));
        ParseResult ofdResult = service.parse(
                buildPagedStructuredOfdByTokens(
                        new String[][] {
                                {titleNumberLine},
                                {labelLine},
                                {issueDateLine},
                                {partyNameLine},
                                {partyTaxIdLine},
                                projectHeaderTokens.toArray(String[]::new),
                                {"*PASSENGER-SERVICE", "100.00", "1", "100.00", "9%", "9.00"},
                                detailHeaderTokens.toArray(String[]::new),
                                {"TRAVELER-A", "ID-A", "2024-01-06", "SZX", "PEK", "GRADE-A", "TRAIN"},
                                {totalLine},
                                {totalAmountLine},
                                {drawerLine}
                        }),
                parseLayoutRequest("passenger-layout.ofd", "digital-passenger-transport"));

        assertPassengerStructuredLayoutParity(pdfResult, ofdResult);
    }

    @Test
    void shouldKeepPdfAndOfdStructuredLayoutParityForStandardLayoutFamilies() throws Exception {
        for (SimpleStructuredLayoutFixture fixture : java.util.List.of(
                standardFixture("digital-agricultural-sale", "agricultural-sale-layout", "*农产品*玉米"),
                standardFixture("digital-agricultural-purchase", "agricultural-purchase-layout", "*收购农产品*玉米"),
                standardFixture("digital-photovoltaic-purchase", "photovoltaic-purchase-layout", "*光伏*电费"),
                standardFixture("digital-rare-earth", "rare-earth-layout", "*稀土*氧化物"),
                standardFixture("digital-refined-oil", "refined-oil-layout", "*成品油*汽油"),
                standardFixture("digital-scrap-product-purchase", "scrap-product-purchase-layout", "*报废产品*废钢")
                        .withExtraAssertions((pdfResult, ofdResult) -> {
                            assertThat(pdfResult.document.parseMetadata.fieldSources.keySet())
                                    .noneMatch(fieldKey -> fieldKey.startsWith("specificInfo."));
                            assertThat(ofdResult.document.parseMetadata.fieldSources.keySet())
                                    .noneMatch(fieldKey -> fieldKey.startsWith("specificInfo."));
                        }))) {
            assertSimpleStructuredLayoutParity(fixture);
        }
    }

    @Test
    void shouldKeepPdfAndOfdStructuredLayoutParityForTobaccoFamiliesAfterRecognitionGate() throws Exception {
        for (SimpleStructuredLayoutFixture fixture : java.util.List.of(
                standardFixture("digital-tobacco", "tobacco-layout", "*卷烟*香烟"),
                standardFixture("digital-electronic-tobacco", "electronic-tobacco-layout", "*电子烟*烟弹"))) {
            assertSimpleStructuredLayoutParity(fixture);
        }
    }

    @Test
    void shouldKeepPdfAndOfdStructuredLayoutParityForDifferentialTaxation() throws Exception {
        SimpleStructuredLayoutFixture fixture = standardFixture(
                "digital-differential-taxation",
                "differential-taxation-layout",
                "*经纪代理服务")
                .withExtraLines(
                        "差额征税-差额开票",
                        "差额征税扣除额:10.00。")
                .withLineItemAmountExcludingTax("91.15")
                .withLineItemTaxAmount("11.85")
                .withTaxAmount("11.85")
                .withAmountIncludingTax("103.00")
                .withExtraAssertions((pdfResult, ofdResult) -> {
                    assertThat(pdfResult.document.documentInfo.label).isEqualTo("差额征税-差额开票");
                    assertThat(ofdResult.document.documentInfo.label).isEqualTo(pdfResult.document.documentInfo.label);
                    assertThat(pdfResult.document.specificInfo.differentialTaxation.deduction)
                            .isEqualByComparingTo("10.00");
                    assertThat(ofdResult.document.specificInfo.differentialTaxation.deduction)
                            .isEqualByComparingTo(pdfResult.document.specificInfo.differentialTaxation.deduction);
                    assertThat(pdfResult.document.specificInfo.differentialTaxation.salesIncludingTax)
                            .isEqualByComparingTo("113.00");
                    assertThat(ofdResult.document.specificInfo.differentialTaxation.salesIncludingTax)
                            .isEqualByComparingTo(pdfResult.document.specificInfo.differentialTaxation.salesIncludingTax);
                    assertThat(pdfResult.document.parseMetadata.fieldSources.get("specificInfo.differentialTaxation").strategy)
                            .isEqualTo("pdf-specific-root");
                    assertThat(ofdResult.document.parseMetadata.fieldSources.get("specificInfo.differentialTaxation").strategy)
                            .isEqualTo("pdf-specific-root");
                    assertThat(pdfResult.document.parseMetadata.fieldSources.get("specificInfo.differentialTaxation.salesIncludingTax").strategy)
                            .isEqualTo("differential-derived");
                    assertThat(ofdResult.document.parseMetadata.fieldSources.get("specificInfo.differentialTaxation.salesIncludingTax").strategy)
                            .isEqualTo("differential-derived");
                });

        assertSimpleStructuredLayoutParity(fixture);
    }

    @Test
    void shouldKeepPdfAndOfdStructuredLayoutParityForVehicleAndVesselTaxCollection() throws Exception {
        SimpleStructuredLayoutFixture fixture = standardFixture(
                "digital-vehicle-vessel-tax-collection",
                "vehicle-vessel-tax-collection-layout",
                "*保险服务")
                .withExtraLines(
                        "代收车船税",
                        "保险单号:POLICY-001",
                        "车牌号/船舶登记号:粤B12345",
                        "税款所属期:2023-01 2023-03",
                        "代收车船税金额:100.00",
                        "滞纳金金额:5.00",
                        "金额合计:105.00",
                        "车架号/车辆识别代码(车架号码):LFV2A2150E1234567")
                .withLineItemTaxAmount("5.00")
                .withTaxAmount("5.00")
                .withAmountIncludingTax("105.00")
                .withExtraAssertions((pdfResult, ofdResult) -> {
                    assertThat(pdfResult.document.documentInfo.label).isEqualTo("代收车船税");
                    assertThat(ofdResult.document.documentInfo.label).isEqualTo(pdfResult.document.documentInfo.label);
                    assertThat(pdfResult.document.specificInfo.taxationOfVehicleAndVesselUseTax.policyNo)
                            .isEqualTo("POLICY-001");
                    assertThat(ofdResult.document.specificInfo.taxationOfVehicleAndVesselUseTax.policyNo)
                            .isEqualTo(pdfResult.document.specificInfo.taxationOfVehicleAndVesselUseTax.policyNo);
                    assertThat(pdfResult.document.specificInfo.taxationOfVehicleAndVesselUseTax.totalAmount)
                            .isEqualByComparingTo("105.00");
                    assertThat(ofdResult.document.specificInfo.taxationOfVehicleAndVesselUseTax.totalAmount)
                            .isEqualByComparingTo(pdfResult.document.specificInfo.taxationOfVehicleAndVesselUseTax.totalAmount);
                    assertThat(pdfResult.document.parseMetadata.fieldSources.get("specificInfo.taxationOfVehicleAndVesselUseTax").strategy)
                            .isEqualTo("pdf-specific-root");
                    assertThat(ofdResult.document.parseMetadata.fieldSources.get("specificInfo.taxationOfVehicleAndVesselUseTax").strategy)
                            .isEqualTo("pdf-specific-root");
                });

        assertSimpleStructuredLayoutParity(fixture);
    }

    @Test
    void shouldKeepPdfAndOfdStructuredLayoutParityForTractorAndHarvester() throws Exception {
        SimpleStructuredLayoutFixture fixture = standardFixture(
                "digital-tractor-harvester",
                "tractor-harvester-layout",
                "*拖拉机销售")
                .withExtraLines(
                        "发动机号码:ENG-2024-001",
                        "底盘号/机架号:CHS-2024-001")
                .withExtraAssertions((pdfResult, ofdResult) -> {
                    assertThat(pdfResult.document.specificInfo.tractorAndHarvester.engineCode)
                            .isEqualTo("ENG-2024-001");
                    assertThat(ofdResult.document.specificInfo.tractorAndHarvester.engineCode)
                            .isEqualTo(pdfResult.document.specificInfo.tractorAndHarvester.engineCode);
                    assertThat(pdfResult.document.specificInfo.tractorAndHarvester.chassisCode)
                            .isEqualTo("CHS-2024-001");
                    assertThat(ofdResult.document.specificInfo.tractorAndHarvester.chassisCode)
                            .isEqualTo(pdfResult.document.specificInfo.tractorAndHarvester.chassisCode);
                    assertThat(pdfResult.document.parseMetadata.fieldSources.get("specificInfo.tractorAndHarvester").strategy)
                            .isEqualTo("pdf-specific-root");
                    assertThat(ofdResult.document.parseMetadata.fieldSources.get("specificInfo.tractorAndHarvester").strategy)
                            .isEqualTo("pdf-specific-root");
                });

        assertSimpleStructuredLayoutParity(fixture);
    }

    @Test
    void shouldParseRegistrySpecificNodesIntoDedicatedSpecificInfoSectionsForXmlAndOfdEmbeddedXml() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "specific-nodes.xml";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        String xml = sampleXmlWithRegistrySpecificNodes();
        ParseResult xmlResult = service.parse(xml.getBytes(StandardCharsets.UTF_8), requestContext);
        assertContainerOnlySpecificInfoRoots(xmlResult);

        ParseResult ofdResult = parseOfdEmbeddedXmlSample("specific-nodes.ofd", xml);
        assertOfdEmbeddedXml(ofdResult);
        assertContainerOnlySpecificInfoRoots(ofdResult);
    }

    @Test
    void shouldUpgradeXmlInvoiceTypeNameWhenSpecificNodeExists() {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "refined-oil.xml";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(sampleXmlWithSingleRefinedOilNode().getBytes(StandardCharsets.UTF_8), requestContext);

        assertThat(result.document.specificInfo.refinedOil.present).isTrue();
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("\u6210\u54c1\u6cb9\u53d1\u7968");
    }

    @Test
    void shouldRecordFieldSourcesForMedicalStructuredLists() {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "medical-details.xml";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(sampleXmlWithMedicalStructuredLists().getBytes(StandardCharsets.UTF_8), requestContext);

        assertThat(result.document.specificInfo.medicalServiceOutpatient.provinceCustomElementCount)
                .isEqualByComparingTo("1");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.provinceCustomElements).hasSize(1);
        assertThat(result.document.specificInfo.medicalServiceOutpatient.otherDetails).hasSize(1);
        assertThat(result.document.specificInfo.medicalServicesInpatient.provinceCustomElementCount)
                .isEqualByComparingTo("1");
        assertThat(result.document.specificInfo.medicalServicesInpatient.provinceCustomElements).hasSize(1);
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails).hasSize(1);
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).quantityDisplay)
                .isEqualTo("1");
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails.get(0).quantityValueDisplay)
                .isEqualTo("1");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "specificInfo.medicalServiceOutpatient.provinceCustomElementCount",
                        "specificInfo.medicalServiceOutpatient.provinceCustomElements",
                        "specificInfo.medicalServiceOutpatient.otherDetails",
                        "specificInfo.medicalServicesInpatient.provinceCustomElementCount",
                        "specificInfo.medicalServicesInpatient.provinceCustomElements",
                        "specificInfo.medicalServicesInpatient.feeDetails");
    }

    @Test
    void shouldParseRealEstateSaleSpecificInfoFromXml() {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "real-estate-sale.xml";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(sampleXmlWithRealEstateSaleSpecificInfo().getBytes(StandardCharsets.UTF_8),
                requestContext);

        assertThat(result.document.documentInfo.invoiceTypeCode).isEqualTo("02");
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("不动产销售服务发票");
        assertThat(result.document.documentInfo.platformNumber).isEqualTo("PT010");
        assertThat(result.document.specificInfo.realEstateSales.realEstateWarrantNumber)
                .isEqualTo("粤(2024)深房权证003");
        assertThat(result.document.specificInfo.realEstateSales.realEstateAddress).isEqualTo("深圳市南山区科技园3号");
        assertThat(result.document.specificInfo.realEstateSales.realEstateUnitNumber)
                .isEqualTo("440305001001GB00003");
        assertThat(result.document.specificInfo.realEstateSales.actualTransactionAmountIncludingTax)
                .isEqualByComparingTo("1090000.00");
        assertThat(result.document.specificInfo.realEstateSales.landValueAddedTaxProjectNumber)
                .isEqualTo("LVAT-XML-003");
        assertThat(result.document.specificInfo.realEstateSales.crossRegionIdentifier).isEqualTo("Y");
        assertThat(result.document.specificInfo.realEstateSales.approvedTaxPrice).isEqualByComparingTo("980000.00");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "specificInfo.realEstateSales",
                        "specificInfo.realEstateSales.realEstateWarrantNumber",
                        "specificInfo.realEstateSales.realEstateAddress",
                        "specificInfo.realEstateSales.realEstateUnitNumber",
                        "specificInfo.realEstateSales.actualTransactionAmountIncludingTax",
                        "specificInfo.realEstateSales.landValueAddedTaxProjectNumber",
                        "specificInfo.realEstateSales.crossRegionIdentifier",
                        "specificInfo.realEstateSales.approvedTaxPrice",
                        "documentInfo.platformNumber");
        assertThat(completenessStatus(result, "specificInfo.realEstateSales.realEstateWarrantNumber"))
                .isEqualTo("PRESENT");
        assertThat(completenessStatus(result, "specificInfo.realEstateSales.actualTransactionAmountIncludingTax"))
                .isEqualTo("PRESENT");
    }

    @Test
    void shouldParseRealEstateSaleSpecificInfoFromOfd() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "real-estate-sale.ofd";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildOfd(sampleXmlWithRealEstateSaleSpecificInfo()), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.OFD);
        assertThat(result.metadata.ofdEmbeddedXmlEntry).endsWith("original_invoice.xml");
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("不动产销售服务发票");
        assertThat(result.document.documentInfo.platformNumber).isEqualTo("PT010");
        assertThat(result.document.specificInfo.realEstateSales.realEstateWarrantNumber)
                .isEqualTo("粤(2024)深房权证003");
        assertThat(result.document.specificInfo.realEstateSales.actualTransactionAmountIncludingTax)
                .isEqualByComparingTo("1090000.00");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "specificInfo.realEstateSales",
                        "specificInfo.realEstateSales.realEstateWarrantNumber",
                        "specificInfo.realEstateSales.actualTransactionAmountIncludingTax",
                        "documentInfo.platformNumber");
        assertThat(completenessStatus(result, "specificInfo.realEstateSales.realEstateWarrantNumber"))
                .isEqualTo("PRESENT");
    }

    @Test
    void shouldParseConstructionServiceSpecificInfoFromXml() {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "construction-service.xml";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(
                sampleXmlWithConstructionServiceSpecificInfo("ConstructionServices").getBytes(StandardCharsets.UTF_8),
                requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.XML);
        assertConstructionServiceSpecificInfo(result);
    }

    @Test
    void shouldParseConstructionServiceSpecificInfoFromXmlUsingSingularAliasNode() {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "construction-service-alias.xml";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(
                sampleXmlWithConstructionServiceSpecificInfo("ConstructionService").getBytes(StandardCharsets.UTF_8),
                requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.XML);
        assertConstructionServiceSpecificInfo(result);
    }

    @Test
    void shouldParseConstructionServiceSpecificInfoFromOfd() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "construction-service.ofd";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(
                buildOfd(sampleXmlWithConstructionServiceSpecificInfo("ConstructionServices")),
                requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.OFD);
        assertThat(result.metadata.ofdEmbeddedXmlEntry).endsWith("original_invoice.xml");
        assertConstructionServiceSpecificInfo(result);
    }

    @Test
    void shouldParseConstructionServiceSpecificInfoFromOfdUsingSingularAliasNode() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "construction-service-alias.ofd";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(
                buildOfd(sampleXmlWithConstructionServiceSpecificInfo("ConstructionService")),
                requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.OFD);
        assertThat(result.metadata.ofdEmbeddedXmlEntry).endsWith("original_invoice.xml");
        assertConstructionServiceSpecificInfo(result);
    }

    @Test
    void shouldParseMedicalOutpatientSpecificInfoFromXmlWithAliasFields() {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "medical-outpatient-full.xml";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(
                sampleXmlWithMedicalOutpatientSpecificInfo().getBytes(StandardCharsets.UTF_8), requestContext);

        assertThat(result.document.documentInfo.invoiceTypeCode).isEqualTo("02");
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("医疗服务（门诊）发票");
        assertThat(result.document.documentInfo.platformNumber).isEqualTo("PT011");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.bizCode).isEqualTo("BIZ-OP-XML-001");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.patientNumber).isEqualTo("OP-XML-001");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.medicalDate).isEqualTo("2024-11-26 10:11:12");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.otherOrgType).isEqualTo("互联网医院");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.otherMedicalInsuranceType).isEqualTo("商业保险");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.medicalInsuranceId).isEqualTo("YB-XML-001");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.gender).isEqualTo("2");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.fundPayAmount).isEqualByComparingTo("12.3400");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.otherPayAmount).isEqualByComparingTo("23.4500");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.accountPayAmount).isEqualByComparingTo("34.5600");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.ownPayAmount).isEqualByComparingTo("45.6700");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.selfpaymentAmount)
                .isEqualByComparingTo("5.6700");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.selfpaymentCost)
                .isEqualByComparingTo("4.5600");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.patientName).isEqualTo("李四");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.patientIdType).isEqualTo("001");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.patientIdNumber)
                .isEqualTo("TESTPATIENT-XML-001");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.provinceCustomElementCount)
                .isEqualByComparingTo("1");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.provinceCustomElements).hasSize(1);
        assertThat(result.document.specificInfo.medicalServiceOutpatient.provinceCustomElements.get(0).name)
                .isEqualTo("门诊扩展项");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.otherDetails).hasSize(1);
        assertThat(result.document.specificInfo.medicalServiceOutpatient.otherDetails.get(0).costDetails)
                .isEqualTo("门诊费用");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "specificInfo.medicalServiceOutpatient",
                        "specificInfo.medicalServiceOutpatient.bizCode",
                        "specificInfo.medicalServiceOutpatient.patientNumber",
                        "specificInfo.medicalServiceOutpatient.medicalDate",
                        "specificInfo.medicalServiceOutpatient.otherOrgType",
                        "specificInfo.medicalServiceOutpatient.otherMedicalInsuranceType",
                        "specificInfo.medicalServiceOutpatient.medicalInsuranceId",
                        "specificInfo.medicalServiceOutpatient.gender",
                        "specificInfo.medicalServiceOutpatient.fundPayAmount",
                        "specificInfo.medicalServiceOutpatient.otherPayAmount",
                        "specificInfo.medicalServiceOutpatient.accountPayAmount",
                        "specificInfo.medicalServiceOutpatient.ownPayAmount",
                        "specificInfo.medicalServiceOutpatient.selfpaymentAmount",
                        "specificInfo.medicalServiceOutpatient.selfpaymentCost",
                        "specificInfo.medicalServiceOutpatient.patientName",
                        "specificInfo.medicalServiceOutpatient.patientIdType",
                        "specificInfo.medicalServiceOutpatient.patientIdNumber",
                        "specificInfo.medicalServiceOutpatient.provinceCustomElementCount",
                        "specificInfo.medicalServiceOutpatient.provinceCustomElements",
                        "specificInfo.medicalServiceOutpatient.otherDetails",
                        "documentInfo.platformNumber");
        assertThat(completenessStatus(result, "specificInfo.medicalServiceOutpatient.medicalInsuranceId"))
                .isEqualTo("PRESENT");
        assertThat(completenessStatus(result, "specificInfo.medicalServiceOutpatient.patientIdType"))
                .isEqualTo("PRESENT");
        assertThat(completenessStatus(result, "specificInfo.medicalServiceOutpatient.patientIdNumber"))
                .isEqualTo("PRESENT");
    }

    @Test
    void shouldParseMedicalOutpatientSpecificInfoFromOfdWithAliasFields() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "medical-outpatient-full.ofd";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildOfd(sampleXmlWithMedicalOutpatientSpecificInfo()), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.OFD);
        assertThat(result.metadata.ofdEmbeddedXmlEntry).endsWith("original_invoice.xml");
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("医疗服务（门诊）发票");
        assertThat(result.document.documentInfo.platformNumber).isEqualTo("PT011");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.medicalInsuranceId).isEqualTo("YB-XML-001");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.patientIdType).isEqualTo("001");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.patientIdNumber)
                .isEqualTo("TESTPATIENT-XML-001");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.provinceCustomElementCount)
                .isEqualByComparingTo("1");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.provinceCustomElements).hasSize(1);
        assertThat(result.document.specificInfo.medicalServiceOutpatient.otherDetails).hasSize(1);
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "specificInfo.medicalServiceOutpatient",
                        "specificInfo.medicalServiceOutpatient.medicalInsuranceId",
                        "specificInfo.medicalServiceOutpatient.patientIdType",
                        "specificInfo.medicalServiceOutpatient.patientIdNumber",
                        "specificInfo.medicalServiceOutpatient.provinceCustomElementCount",
                        "specificInfo.medicalServiceOutpatient.provinceCustomElements",
                        "specificInfo.medicalServiceOutpatient.otherDetails",
                        "documentInfo.platformNumber");
        assertThat(completenessStatus(result, "specificInfo.medicalServiceOutpatient.medicalInsuranceId"))
                .isEqualTo("PRESENT");
        assertThat(completenessStatus(result, "specificInfo.medicalServiceOutpatient.patientIdType"))
                .isEqualTo("PRESENT");
        assertThat(completenessStatus(result, "specificInfo.medicalServiceOutpatient.patientIdNumber"))
                .isEqualTo("PRESENT");
    }

    @Test
    void shouldParseMultipleFreightServiceNodesFromXml() {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "freight-multiple.xml";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(sampleXmlWithMultipleFreightServices().getBytes(StandardCharsets.UTF_8), requestContext);

        assertThat(result.document.specificInfo.freightServices).hasSize(2);
        assertThat(result.document.specificInfo.freightServices.get(0).typeOfTransportationMeans).isEqualTo("汽车");
        assertThat(result.document.specificInfo.freightServices.get(0).transportationMeansNo).isEqualTo("粤B12345");
        assertThat(result.document.specificInfo.freightServices.get(1).typeOfTransportationMeans).isEqualTo("轮船");
        assertThat(result.document.specificInfo.freightServices.get(1).transportationMeansNo).isEqualTo("船A-001");
        assertThat(result.document.parseMetadata.fieldSources).containsKey("specificInfo.freightServices");
    }

    @Test
    void shouldParseMultipleFreightServiceNodesFromOfdEmbeddedXml() throws Exception {
        ParseResult result = parseOfdEmbeddedXmlSample("freight-multiple.ofd", sampleXmlWithMultipleFreightServices());

        assertOfdEmbeddedXml(result);
        assertFreightServiceSpecificInfo(result);
    }

    @Test
    void shouldParseDifferentialTaxationSpecificInfoFromXmlAndOfd() throws Exception {
        String xml = sampleXmlWithDifferentialTaxationSpecificInfo();

        ParseResult xmlResult = parseXmlSample("differential-taxation.xml", xml);
        assertDifferentialTaxationSpecificInfo(xmlResult);

        ParseResult ofdResult = parseOfdEmbeddedXmlSample("differential-taxation.ofd", xml);
        assertOfdEmbeddedXml(ofdResult);
        assertDifferentialTaxationSpecificInfo(ofdResult);
    }

    @Test
    void shouldParseRedEInvoiceSpecificInfoFromXmlAndOfd() throws Exception {
        String xml = sampleXmlWithRedEInvoiceSpecificInfo();

        ParseResult xmlResult = parseXmlSample("red-invoice.xml", xml);
        assertRedEInvoiceSpecificInfo(xmlResult);

        ParseResult ofdResult = parseOfdEmbeddedXmlSample("red-invoice.ofd", xml);
        assertOfdEmbeddedXml(ofdResult);
        assertRedEInvoiceSpecificInfo(ofdResult);
    }

    @Test
    void shouldParseRealEstateLeaseSpecificInfoFromXmlAndOfd() throws Exception {
        String xml = sampleXmlWithRealEstateLeaseSpecificInfo();

        ParseResult xmlResult = parseXmlSample("real-estate-lease.xml", xml);
        assertRealEstateLeaseSpecificInfo(xmlResult);

        ParseResult ofdResult = parseOfdEmbeddedXmlSample("real-estate-lease.ofd", xml);
        assertOfdEmbeddedXml(ofdResult);
        assertRealEstateLeaseSpecificInfo(ofdResult);
    }

    @Test
    void shouldParsePassengerTransportationSpecificInfoFromXmlAndOfdUsingAliasNode() throws Exception {
        String xml = sampleXmlWithPassengerTransportationSpecificInfo("PassengerTransport");

        ParseResult xmlResult = parseXmlSample("passenger-transport.xml", xml);
        assertPassengerTransportationSpecificInfo(xmlResult);

        ParseResult ofdResult = parseOfdEmbeddedXmlSample("passenger-transport.ofd", xml);
        assertOfdEmbeddedXml(ofdResult);
        assertPassengerTransportationSpecificInfo(ofdResult);
    }

    @Test
    void shouldParseVehicleAndVesselTaxSpecificInfoFromXmlAndOfdUsingAliasNode() throws Exception {
        String xml = sampleXmlWithVehicleAndVesselTaxSpecificInfo("VehicleAndVesselTaxCollection");

        ParseResult xmlResult = parseXmlSample("vehicle-vessel-tax.xml", xml);
        assertVehicleAndVesselUseTaxSpecificInfo(xmlResult);

        ParseResult ofdResult = parseOfdEmbeddedXmlSample("vehicle-vessel-tax.ofd", xml);
        assertOfdEmbeddedXml(ofdResult);
        assertVehicleAndVesselUseTaxSpecificInfo(ofdResult);
    }

    @Test
    void shouldParseTractorAndHarvesterSpecificInfoFromXmlAndOfd() throws Exception {
        String xml = sampleXmlWithTractorAndHarvesterSpecificInfo();

        ParseResult xmlResult = parseXmlSample("tractor-harvester.xml", xml);
        assertTractorAndHarvesterSpecificInfo(xmlResult);

        ParseResult ofdResult = parseOfdEmbeddedXmlSample("tractor-harvester.ofd", xml);
        assertOfdEmbeddedXml(ofdResult);
        assertTractorAndHarvesterSpecificInfo(ofdResult);
    }

    @Test
    void shouldParseTollLineItemFieldsFromXml() {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "toll.xml";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(sampleXmlWithTollLineItems().getBytes(StandardCharsets.UTF_8), requestContext);

        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("通行费发票");
        assertThat(result.document.lineItems).hasSize(1);
        assertThat(result.document.lineItems.get(0).name).isEqualTo("高速公路通行服务");
        assertThat(result.document.lineItems.get(0).plateNumber).isEqualTo("粤B12345");
        assertThat(result.document.lineItems.get(0).vehicleType).isEqualTo("1类客车");
        assertThat(result.document.lineItems.get(0).travelDateStart).isEqualTo("2024-11-26");
        assertThat(result.document.lineItems.get(0).travelDateEnd).isEqualTo("2024-11-27");
        assertThat(result.document.lineItems.get(0).taxRateDisplay).isEqualTo("不征税");
        assertThat(result.document.lineItems.get(0).taxAmount).isNull();
    }

    @Test
    void shouldFallbackToBaseInvoiceTypeNameFromInvoiceTypeCode() {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "base-only.xml";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(sampleBaseXmlWithoutSpecificInfo().getBytes(StandardCharsets.UTF_8), requestContext);

        assertThat(result.document.documentInfo.invoiceTypeCode).isEqualTo("02");
        assertThat(result.document.documentInfo.invoiceTypeName)
                .isEqualTo("\u6570\u5b57\u5316\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09");
    }

    @Test
    void shouldFallbackToNormalInvoiceTypeWhenOnlyGenericEInvoiceHeaderExists() {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "base-header-only.xml";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(sampleXmlWithBaseHeaderCodeOnly().getBytes(StandardCharsets.UTF_8), requestContext);

        assertThat(result.document.documentInfo.invoiceTypeCode).isEqualTo("02");
        assertThat(result.document.documentInfo.eInvoiceTypeCode).isEqualTo("01");
        assertThat(result.document.documentInfo.eInvoiceTypeName).isEqualTo("电子发票");
        assertThat(result.document.documentInfo.invoiceTypeName)
                .isEqualTo("数字化电子发票（普通发票）");
        assertThat(result.document.documentInfo.title).isEqualTo("电子发票（普通发票）");
    }

    @Test
    void shouldParseHeaderInvoiceTypeNodesFromXml() {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "railway-header.xml";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(sampleXmlWithRailwayHeaderTypes().getBytes(StandardCharsets.UTF_8), requestContext);

        assertThat(result.document.documentInfo.eInvoiceTypeCode).isEqualTo("01");
        assertThat(result.document.documentInfo.eInvoiceTypeName).isEqualTo("电子发票");
        assertThat(result.document.documentInfo.generalOrSpecialVatCode).isEqualTo("05");
        assertThat(result.document.documentInfo.generalOrSpecialVatName).isEqualTo("铁路电子客票");
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("铁路电子客票");
        assertThat(result.document.documentInfo.title).isEqualTo("电子发票（铁路电子客票）");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "documentInfo.eInvoiceTypeCode",
                        "documentInfo.eInvoiceTypeName",
                        "documentInfo.generalOrSpecialVatCode",
                        "documentInfo.generalOrSpecialVatName",
                        "documentInfo.invoiceTypeName",
                        "documentInfo.title");
        assertThat(completenessStatus(result, "documentInfo.eInvoiceTypeCode")).isEqualTo("PRESENT");
        assertThat(completenessStatus(result, "documentInfo.eInvoiceTypeName")).isEqualTo("PRESENT");
        assertThat(completenessStatus(result, "documentInfo.generalOrSpecialVatCode")).isEqualTo("PRESENT");
        assertThat(completenessStatus(result, "documentInfo.generalOrSpecialVatName")).isEqualTo("PRESENT");
        assertThat(result.document.lineItems).isEmpty();
        assertThat(result.document.parseMetadata.fieldSources.keySet())
                .noneMatch(fieldKey -> fieldKey.startsWith("lineItems.") || fieldKey.startsWith("specificInfo."));
    }

    @Test
    void shouldPreferGeneralOrSpecialVatCodeOverBaseInvoiceTypeCodeWhenHeaderNameMissing() {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "railway-code-only.xml";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(sampleXmlWithRailwayHeaderCodeOnly().getBytes(StandardCharsets.UTF_8), requestContext);

        assertThat(result.document.documentInfo.invoiceTypeCode).isEqualTo("02");
        assertThat(result.document.documentInfo.generalOrSpecialVatCode).isEqualTo("05");
        assertThat(result.document.documentInfo.generalOrSpecialVatName).isNull();
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("铁路电子客票");
        assertThat(result.document.documentInfo.title).isEqualTo("电子发票（铁路电子客票）");
        assertThat(result.document.parseMetadata.invoiceTypeDetectedFrom).isEqualTo("registry");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.invoiceTypeName").strategy)
                .isEqualTo("invoice-type-detection");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("derived-title");
        assertThat(result.document.lineItems).isEmpty();
        assertThat(result.document.parseMetadata.fieldSources.keySet())
                .noneMatch(fieldKey -> fieldKey.startsWith("lineItems.") || fieldKey.startsWith("specificInfo."));
    }

    @Test
    void shouldKeepRailwayStructuredPathsHeaderOnlyWhenDetailLikeNodesAppear() throws Exception {
        String xml = sampleXmlWithRailwayHeaderAndDetailLikeNodes();

        ParseRequestContext xmlRequest = new ParseRequestContext();
        xmlRequest.includeCompleteness = true;
        xmlRequest.includeValidation = true;
        xmlRequest.fileName = "railway-detail-gate.xml";
        xmlRequest.requestedSourceFormat = SourceFormat.AUTO;
        ParseResult xmlResult = service.parse(xml.getBytes(StandardCharsets.UTF_8), xmlRequest);

        ParseRequestContext ofdRequest = new ParseRequestContext();
        ofdRequest.includeCompleteness = true;
        ofdRequest.includeValidation = true;
        ofdRequest.fileName = "railway-detail-gate.ofd";
        ofdRequest.requestedSourceFormat = SourceFormat.AUTO;
        ParseResult ofdResult = service.parse(buildOfd(xml), ofdRequest);

        assertHeaderOnlyStructuredBoundary(xmlResult, SourceFormat.XML, "05", "\u94c1\u8def\u7535\u5b50\u5ba2\u7968");
        assertHeaderOnlyStructuredBoundary(ofdResult, SourceFormat.OFD, "05", "\u94c1\u8def\u7535\u5b50\u5ba2\u7968");
    }

    @Test
    void shouldKeepCivilAviationStructuredPathsHeaderOnlyWhenDetailLikeNodesAppear() throws Exception {
        String xml = sampleXmlWithCivilAviationHeaderAndDetailLikeNodes();

        ParseRequestContext xmlRequest = new ParseRequestContext();
        xmlRequest.includeCompleteness = true;
        xmlRequest.includeValidation = true;
        xmlRequest.fileName = "civil-aviation-detail-gate.xml";
        xmlRequest.requestedSourceFormat = SourceFormat.AUTO;
        ParseResult xmlResult = service.parse(xml.getBytes(StandardCharsets.UTF_8), xmlRequest);

        ParseRequestContext ofdRequest = new ParseRequestContext();
        ofdRequest.includeCompleteness = true;
        ofdRequest.includeValidation = true;
        ofdRequest.fileName = "civil-aviation-detail-gate.ofd";
        ofdRequest.requestedSourceFormat = SourceFormat.AUTO;
        ParseResult ofdResult = service.parse(buildOfd(xml), ofdRequest);

        assertHeaderOnlyStructuredBoundary(xmlResult, SourceFormat.XML, "06",
                "\u822a\u7a7a\u8fd0\u8f93\u5ba2\u7968\u7535\u5b50\u884c\u7a0b\u5355");
        assertHeaderOnlyStructuredBoundary(ofdResult, SourceFormat.OFD, "06",
                "\u822a\u7a7a\u8fd0\u8f93\u5ba2\u7968\u7535\u5b50\u884c\u7a0b\u5355");
    }

    @Test
    void shouldFallbackToOfdTextParsingWhenEmbeddedXmlIsMissing() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "broken.ofd";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        ParseResult result = service.parse(buildOfdWithTextContent(
                "电子发票（普通发票）",
                "发票号码:23442000000000130169",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "项目名称",
                "*信息技术服务 1 100.00 100.00 13% 13.00",
                "合计 100.00",
                "税额 13.00",
                "价税合计（大写）壹佰壹拾叁元整",
                "价税合计（小写）113.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.OFD);
        assertThat(result.metadata.ofdEmbeddedXmlEntry).isNull();
        assertThat(result.metadata.ofdParseStrategy).isEqualTo("text-fallback");
        assertThat(result.metadata.matchedTemplateId).isEqualTo("base-digital-normal");
        assertThat(result.metadata.layoutProfileId).isEqualTo("base-digital-normal");
        assertThat(result.metadata.extractionMode).isEqualTo("ofd-layout-text");
        assertThat(result.metadata.evidenceFlags).contains("layout-ofd-textobject");
        assertThat(result.metadata.degradedReasons)
                .contains("未命中内嵌 original_invoice.xml，当前按 OFD 版式文本对象执行降级解析");
        assertThat(result.document.documentInfo.invoiceNumber).isEqualTo("23442000000000130169");
        assertThat(result.document.documentInfo.title).isEqualTo("电子发票（普通发票）");
        assertThat(result.document.seller.name).isEqualTo("SELLER LTD");
        assertThat(result.document.buyer.name).isEqualTo("BUYER LTD");
        assertThat(result.document.lineItems).hasSize(1);
        assertThat(result.document.totals.amountIncludingTax).isEqualByComparingTo("113.00");
        assertThat(completenessStatus(result, "documentInfo.invoiceNumber")).isEqualTo("PRESENT");
        assertThat(result.validation.findings)
                .filteredOn(finding -> "required-common".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldPreferStructuredOfdLayoutWhenGraphicObjectsExist() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "structured-layout.ofd";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;
        requestContext.templateId = "base-digital-normal";

        if (requestContext.templateId != null) {
            SpecCatalog specCatalog = new SpecCatalog();
            SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog.findPdfLayoutProfile("base-digital-normal")
                    .orElseThrow();
            SpecAssetModels.RegionDefinition region = findRegion(profile, "base-normal-standard-line-items");

            java.util.List<String> headerTokens = new java.util.ArrayList<>();
            headerTokens.add(findAnchor(profile, "base-normal-line-items-header").text);
            region.columns.stream()
                    .map(column -> column.keywords.get(0))
                    .forEach(headerTokens::add);

            String invoiceNumber = "23442000000000130170";
            String titleLine = findAnchor(profile, "base-normal-title-line").text;
            String invoiceNumberLine = findAnchor(profile, "base-normal-invoice-number-line").text + ":" + invoiceNumber;
            String issueDateLine = findAnchor(profile, "base-normal-issue-date-line").text + ":2024-01-06";
            String sellerNameLine = findAnchor(profile, "base-normal-seller-name-line").text + ":SELLER LTD";
            String sellerTaxIdLine = findAnchor(profile, "base-normal-seller-tax-id-line").text + ":91440000SELLER0001";
            String buyerNameLine = findAnchor(profile, "base-normal-buyer-name-line").text + ":BUYER LTD";
            String buyerTaxIdLine = findAnchor(profile, "base-normal-buyer-tax-id-line").text + ":91310000BUYER00001";
            String totalLine = findAnchor(profile, "base-normal-total-line").text + " 100.00";
            String taxLine = findAnchor(profile, "base-normal-tax-line").text + " 13.00";
            String totalAmountUpperLine = findAnchor(profile, "base-normal-total-amount-upper-line").text
                    + " UPPER-AMOUNT";
            String totalAmountLowerLine = findAnchor(profile, "base-normal-total-amount-lower-line").text + "113.00";
            String drawerLine = findAnchor(profile, "base-normal-drawer-line").text + ":Drawer A";

            ParseResult result = service.parse(buildPagedStructuredOfdByPositionedTokens(
                    new PositionedToken[][] {
                            {token(40, titleLine)},
                            {token(40, invoiceNumberLine)},
                            {token(40, issueDateLine)},
                            {token(40, sellerNameLine)},
                            {token(40, sellerTaxIdLine)},
                            {token(40, buyerNameLine)},
                            {token(40, buyerTaxIdLine)},
                            {
                                    token(40, headerTokens.get(0)),
                                    token(155, headerTokens.get(1)),
                                    token(235, headerTokens.get(2)),
                                    token(285, headerTokens.get(3)),
                                    token(335, headerTokens.get(4)),
                                    token(395, headerTokens.get(5)),
                                    token(455, headerTokens.get(6)),
                                    token(540, headerTokens.get(7))
                            },
                            {
                                    token(40, "*INFO-SERVICE"),
                                    token(155, "MODEL-A"),
                                    token(235, "ITEM"),
                                    token(285, "1"),
                                    token(335, "100.00"),
                                    token(395, "100.00"),
                                    token(455, "13%"),
                                    token(540, "13.00")
                            },
                            {token(40, totalLine)},
                            {token(40, taxLine)},
                            {token(40, totalAmountUpperLine)},
                            {token(40, totalAmountLowerLine)},
                            {token(40, drawerLine)}
                    }), requestContext);

            assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.OFD);
            assertThat(result.metadata.ofdEmbeddedXmlEntry).isNull();
            assertThat(result.metadata.ofdParseStrategy).isEqualTo("layout");
            assertThat(result.metadata.extractionMode).isEqualTo("ofd-layout");
            assertThat(result.metadata.evidenceFlags).contains("layout-ofd-structured", "layout-ofd-qr-candidate");
            assertThat(result.metadata.degradedReasons).isEmpty();
            assertThat(result.document.documentInfo.invoiceNumber).isEqualTo(invoiceNumber);
            assertThat(result.document.lineItems).hasSize(1);
            assertThat(completenessStatus(result, "documentInfo.invoiceNumber")).isEqualTo("PRESENT");
            return;
        }

        ParseResult result = service.parse(buildOfdWithStructuredLayout(
                "电子发票（普通发票）",
                "发票号码:23442000000000130170",
                "开票日期:2024年01月06日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "项目名称",
                "*信息技术服务 1 100.00 100.00 13% 13.00",
                "合计 100.00",
                "税额 13.00",
                "价税合计（大写）壹佰壹拾叁元整",
                "价税合计（小写）113.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.OFD);
        assertThat(result.metadata.ofdEmbeddedXmlEntry).isNull();
        assertThat(result.metadata.ofdParseStrategy).isEqualTo("layout");
        assertThat(result.metadata.extractionMode).isEqualTo("ofd-layout");
        assertThat(result.metadata.evidenceFlags).contains("layout-ofd-structured", "layout-ofd-qr-candidate");
        assertThat(result.metadata.degradedReasons).isEmpty();
        assertThat(result.document.documentInfo.invoiceNumber).isEqualTo("23442000000000130170");
        assertThat(result.document.lineItems).hasSize(1);
        assertThat(completenessStatus(result, "documentInfo.invoiceNumber")).isEqualTo("PRESENT");
    }

    @Test
    void shouldParseBaseDigitalSpecialThroughStructuredOfdLayoutMainPath() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "base-special-layout.ofd";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;
        requestContext.templateId = "base-digital-special";

        SpecCatalog specCatalog = new SpecCatalog();
        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog.findPdfLayoutProfile("base-digital-special")
                .orElseThrow();
        SpecAssetModels.RegionDefinition region = findRegion(profile, "base-special-standard-line-items");

        java.util.List<String> headerTokens = new java.util.ArrayList<>();
        headerTokens.add(findAnchor(profile, "base-special-line-items-header").text);
        region.columns.stream()
                .map(column -> column.keywords.get(0))
                .forEach(headerTokens::add);

        String invoiceNumber = "23442000000000130191";
        String titleLine = findAnchor(profile, "base-special-title-number-line").text + " "
                + profile.detectionKeywords.get(2) + ":" + invoiceNumber;
        String issueDateLine = findAnchor(profile, "base-special-issue-date-line").text + ":" + "2024-01-06";
        String partyNameLine = "\u8d2d \u540d\u79f0:BUYER LTD \u9500 \u540d\u79f0:SELLER LTD";
        String partyTaxIdLine = findAnchor(profile, "base-special-party-tax-id-line").text + ":91310000BUYER00001 "
                + findAnchor(profile, "base-special-party-tax-id-line").text + ":91440000SELLER0001";
        String totalLine = splitTwoCharacterAnchor(findAnchor(profile, "base-special-line-items-total").text)
                + " 100.00 13.00";
        String totalAmountLine = findAnchor(profile, "base-special-total-amount-line").text + " UPPER-AMOUNT "
                + "\uff08\u5c0f\u5199\uff09113.00";
        String drawerLine = findAnchor(profile, "base-special-drawer-line").text + ":Drawer A";

        ParseResult result = service.parse(buildPagedStructuredOfdByPositionedTokens(
                new PositionedToken[][] {
                        {token(40, titleLine)},
                        {token(40, issueDateLine)},
                        {token(40, partyNameLine)},
                        {token(40, partyTaxIdLine)},
                        {
                                token(40, headerTokens.get(0)),
                                token(155, headerTokens.get(1)),
                                token(235, headerTokens.get(2)),
                                token(285, headerTokens.get(3)),
                                token(335, headerTokens.get(4)),
                                token(395, headerTokens.get(5)),
                                token(455, headerTokens.get(6)),
                                token(540, headerTokens.get(7))
                        },
                        {
                                token(40, "*CONSULTING"),
                                token(155, "MODEL-A"),
                                token(235, "ITEM"),
                                token(285, "1"),
                                token(335, "100.00"),
                                token(395, "100.00"),
                                token(455, "13%"),
                                token(540, "13.00")
                        },
                        {token(40, totalLine)},
                        {token(40, totalAmountLine)},
                        {token(40, drawerLine)}
                }), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.OFD);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("base-digital-special");
        assertThat(result.metadata.layoutProfileId).isEqualTo("base-digital-special");
        assertThat(result.metadata.ofdParseStrategy).isEqualTo("layout");
        assertThat(result.metadata.extractionMode).isEqualTo("ofd-layout");
        assertThat(result.metadata.degradedReasons).isEmpty();
        assertThat(result.document.documentInfo.invoiceNumber).isEqualTo(invoiceNumber);
        assertThat(result.document.documentInfo.title).isEqualTo(findAnchor(profile, "base-special-title-number-line").text);
        assertThat(result.document.lineItems).singleElement().satisfies(lineItem -> {
            assertThat(lineItem.name).isEqualTo("CONSULTING");
            assertThat(lineItem.amount).isEqualByComparingTo("100.00");
            assertThat(lineItem.taxAmount).isEqualByComparingTo("13.00");
        });
        assertThat(result.document.totals.amountIncludingTaxUpper).isEqualTo("UPPER-AMOUNT");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy).isEqualTo("layout-table");
    }

    @Test
    void shouldParseBaseDigitalNormalThroughStructuredOfdLayoutMainPath() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "base-normal-layout.ofd";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;
        requestContext.templateId = "base-digital-normal";

        SpecCatalog specCatalog = new SpecCatalog();
        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog.findPdfLayoutProfile("base-digital-normal")
                .orElseThrow();
        SpecAssetModels.RegionDefinition region = findRegion(profile, "base-normal-standard-line-items");

        java.util.List<String> headerTokens = new java.util.ArrayList<>();
        headerTokens.add(findAnchor(profile, "base-normal-line-items-header").text);
        region.columns.stream()
                .map(column -> column.keywords.get(0))
                .forEach(headerTokens::add);

        String invoiceNumber = "23442000000000130193";
        String titleLine = findAnchor(profile, "base-normal-title-line").text;
        String invoiceNumberLine = findAnchor(profile, "base-normal-invoice-number-line").text + ":" + invoiceNumber;
        String issueDateLine = findAnchor(profile, "base-normal-issue-date-line").text + ":2024-01-06";
        String sellerNameLine = findAnchor(profile, "base-normal-seller-name-line").text + ":SELLER LTD";
        String sellerTaxIdLine = findAnchor(profile, "base-normal-seller-tax-id-line").text + ":91440000SELLER0001";
        String buyerNameLine = findAnchor(profile, "base-normal-buyer-name-line").text + ":BUYER LTD";
        String buyerTaxIdLine = findAnchor(profile, "base-normal-buyer-tax-id-line").text + ":91310000BUYER00001";
        String totalLine = findAnchor(profile, "base-normal-total-line").text + " 100.00";
        String taxLine = findAnchor(profile, "base-normal-tax-line").text + " 13.00";
        String totalAmountUpperLine = findAnchor(profile, "base-normal-total-amount-upper-line").text
                + " UPPER-AMOUNT";
        String totalAmountLowerLine = findAnchor(profile, "base-normal-total-amount-lower-line").text + "113.00";
        String drawerLine = findAnchor(profile, "base-normal-drawer-line").text + ":Drawer A";

        ParseResult result = service.parse(buildPagedStructuredOfdByPositionedTokens(
                new PositionedToken[][] {
                        {token(40, titleLine)},
                        {token(40, invoiceNumberLine)},
                        {token(40, issueDateLine)},
                        {token(40, sellerNameLine)},
                        {token(40, sellerTaxIdLine)},
                        {token(40, buyerNameLine)},
                        {token(40, buyerTaxIdLine)},
                        {
                                token(40, headerTokens.get(0)),
                                token(155, headerTokens.get(1)),
                                token(235, headerTokens.get(2)),
                                token(285, headerTokens.get(3)),
                                token(335, headerTokens.get(4)),
                                token(395, headerTokens.get(5)),
                                token(455, headerTokens.get(6)),
                                token(540, headerTokens.get(7))
                        },
                        {
                                token(40, "*SOFTWARE"),
                                token(155, "MODEL-A"),
                                token(235, "ITEM"),
                                token(285, "1"),
                                token(335, "100.00"),
                                token(395, "100.00"),
                                token(455, "13%"),
                                token(540, "13.00")
                        },
                        {token(40, totalLine)},
                        {token(40, taxLine)},
                        {token(40, totalAmountUpperLine)},
                        {token(40, totalAmountLowerLine)},
                        {token(40, drawerLine)}
                }), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.OFD);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("base-digital-normal");
        assertThat(result.metadata.layoutProfileId).isEqualTo("base-digital-normal");
        assertThat(result.metadata.ofdParseStrategy).isEqualTo("layout");
        assertThat(result.metadata.extractionMode).isEqualTo("ofd-layout");
        assertThat(result.metadata.degradedReasons).isEmpty();
        assertThat(result.document.documentInfo.invoiceNumber).isEqualTo(invoiceNumber);
        assertThat(result.document.documentInfo.title).isEqualTo(findAnchor(profile, "base-normal-title-line").text);
        assertThat(result.document.seller.name).isEqualTo("SELLER LTD");
        assertThat(result.document.buyer.name).isEqualTo("BUYER LTD");
        assertThat(result.document.lineItems).singleElement().satisfies(lineItem -> {
            assertThat(lineItem.name).isEqualTo("SOFTWARE");
            assertThat(lineItem.amount).isEqualByComparingTo("100.00");
            assertThat(lineItem.taxAmount).isEqualByComparingTo("13.00");
        });
        assertThat(result.document.totals.amountIncludingTaxUpper).isEqualTo("UPPER-AMOUNT");
        assertThat(result.document.totals.amountIncludingTax).isEqualByComparingTo("113.00");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy).isEqualTo("layout-table");
    }

    @Test
    void shouldParseConstructionServiceThroughStructuredOfdLayoutMainPath() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "construction-layout.ofd";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;
        requestContext.templateId = "digital-construction-service";

        SpecCatalog specCatalog = new SpecCatalog();
        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog
                .findPdfLayoutProfile("digital-construction-service")
                .orElseThrow();
        SpecAssetModels.RegionDefinition region = findRegion(profile, "construction-service-line-items");

        java.util.List<String> headerTokens = new java.util.ArrayList<>();
        headerTokens.add(findAnchor(profile, "construction-service-line-items-header").text);
        region.columns.stream()
                .map(column -> column.keywords.get(0))
                .forEach(headerTokens::add);

        ParseResult result = service.parse(buildPagedStructuredOfdByTokens(
                new String[][] {
                        {"\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09"},
                        {profile.detectionKeywords.get(4)},
                        {profile.detectionKeywords.get(1) + ":23442000000000130192"},
                        {profile.detectionKeywords.get(2) + ":2024-01-06"},
                        {"\u9500\u552e\u65b9\u540d\u79f0:SELLER LTD"},
                        {"\u9500\u552e\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91440000SELLER0001"},
                        {"\u8d2d\u4e70\u65b9\u540d\u79f0:BUYER LTD"},
                        {"\u8d2d\u4e70\u65b9\u7edf\u4e00\u793e\u4f1a\u4fe1\u7528\u4ee3\u7801/\u7eb3\u7a0e\u4eba\u8bc6\u522b\u53f7:91310000BUYER00001"},
                        {profile.detectionKeywords.get(5) + ":LVAT-001"},
                        {profile.detectionKeywords.get(6) + ":Y"},
                        headerTokens.toArray(String[]::new),
                        {"*CONSTRUCTION", "SITE-A", "ITEM-A", "100.00", "9%", "9.00"},
                        {"\u5408\u8ba1 100.00"},
                        {"\u7a0e\u989d 9.00"},
                        {"\u4ef7\u7a0e\u5408\u8ba1\uff08\u5927\u5199\uff09UPPER-AMOUNT"},
                        {"\u4ef7\u7a0e\u5408\u8ba1\uff08\u5c0f\u5199\uff09109.00"},
                        {findAnchor(profile, "construction-service-line-items-footer-drawer").text + ":Drawer A"}
                }), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.OFD);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-construction-service");
        assertThat(result.metadata.layoutProfileId).isEqualTo("digital-construction-service");
        assertThat(result.metadata.ofdParseStrategy).isEqualTo("layout");
        assertThat(result.metadata.extractionMode).isEqualTo("ofd-layout");
        assertThat(result.metadata.degradedReasons).isEmpty();
        assertThat(result.document.documentInfo.title).isEqualTo("电子发票（普通发票）");
        assertThat(result.document.documentInfo.invoiceNumber).isEqualTo("23442000000000130192");
        assertThat(result.document.documentInfo.issueDate).isEqualTo("2024-01-06");
        assertThat(result.document.seller.name).isEqualTo("SELLER LTD");
        assertThat(result.document.seller.taxId).isEqualTo("91440000SELLER0001");
        assertThat(result.document.buyer.name).isEqualTo("BUYER LTD");
        assertThat(result.document.buyer.taxId).isEqualTo("91310000BUYER00001");
        assertThat(result.document.totals.amountExcludingTax).isEqualByComparingTo("100.00");
        assertThat(result.document.totals.taxAmount).isEqualByComparingTo("9.00");
        assertThat(result.document.totals.amountIncludingTaxUpper).isEqualTo("UPPER-AMOUNT");
        assertThat(result.document.totals.amountIncludingTax).isEqualByComparingTo("109.00");
        assertThat(result.document.remarks.drawer).isEqualTo("Drawer A");
        assertThat(result.document.lineItems).singleElement().satisfies(lineItem -> {
            assertThat(lineItem.name).isEqualTo("CONSTRUCTION");
            assertThat(lineItem.amount).isEqualByComparingTo("100.00");
            assertThat(lineItem.taxAmount).isEqualByComparingTo("9.00");
        });
        assertThat(result.document.specificInfo.constructionServices.details).singleElement().satisfies(detail -> {
            assertThat(detail.name).isEqualTo("CONSTRUCTION");
            assertThat(detail.occurredSite).isEqualTo("SITE-A");
            assertThat(detail.itemName).isEqualTo("ITEM-A");
            assertThat(detail.amount).isEqualByComparingTo("100.00");
        });
        assertThat(result.document.specificInfo.constructionServices.occurredSite).isEqualTo("SITE-A");
        assertThat(result.document.specificInfo.constructionServices.itemName).isEqualTo("ITEM-A");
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
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.constructionServices.details").strategy)
                .isEqualTo("layout-table");
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy).isEqualTo("layout-table");
    }

    @Test
    void shouldParseMedicalOutpatientThroughStructuredOfdLayoutMainPath() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "medical-outpatient-layout.ofd";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;
        requestContext.templateId = "digital-medical-outpatient";

        SpecCatalog specCatalog = new SpecCatalog();
        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog
                .findPdfLayoutProfile("digital-medical-outpatient")
                .orElseThrow();
        SpecAssetModels.RegionDefinition invoiceDetailsRegion = findRegion(profile, "outpatient-invoice-details");
        SpecAssetModels.RegionDefinition provinceRegion = findRegion(profile, "outpatient-province-custom-elements");
        SpecAssetModels.RegionDefinition otherDetailsRegion = findRegion(profile, "outpatient-other-details");

        java.util.List<String> invoiceHeaderTokens = new java.util.ArrayList<>();
        invoiceHeaderTokens.add("项目名称");
        invoiceDetailsRegion.columns.stream()
                .map(column -> column.keywords.get(0))
                .forEach(invoiceHeaderTokens::add);
        java.util.List<String> provinceHeaderTokens = new java.util.ArrayList<>();
        provinceHeaderTokens.add(findAnchor(profile, "outpatient-province-custom-header").text);
        provinceRegion.columns.stream()
                .map(column -> column.keywords.get(0))
                .forEach(provinceHeaderTokens::add);
        java.util.List<String> otherHeaderTokens = new java.util.ArrayList<>();
        otherHeaderTokens.add(findAnchor(profile, "outpatient-other-details-header").text);
        otherDetailsRegion.columns.stream()
                .map(column -> column.keywords.get(0))
                .forEach(otherHeaderTokens::add);

        ParseResult result = service.parse(buildPagedStructuredOfdByPositionedTokens(
                new PositionedToken[][] {
                        {token(40, "电子发票（普通发票）")},
                        {token(40, profile.detectionKeywords.get(4))},
                        {token(40, findAnchor(profile, "outpatient-invoice-number-line").text + ":23442000000000130210")},
                        {token(40, findAnchor(profile, "outpatient-issue-date-line").text + ":2024-01-06 10:11:12")},
                        {token(40, findAnchor(profile, "outpatient-seller-name-line").text + ":SELLER LTD")},
                        {token(40, findAnchor(profile, "outpatient-seller-tax-id-line").text + ":91440000SELLER0001")},
                        {token(40, findAnchor(profile, "outpatient-buyer-name-line").text + ":BUYER LTD")},
                        {token(40, findAnchor(profile, "outpatient-buyer-tax-id-line").text + ":91310000BUYER00001")},
                        {token(40, "业务流水号:BIZ-OP-LAYOUT-001")},
                        {token(40, "门诊号:OP-LAYOUT-001")},
                        {token(40, "就诊时间:2024-01-06 10:11:12")},
                        {token(40, "医保编号:YB-LAYOUT-001")},
                        {
                                token(40, invoiceHeaderTokens.get(0)),
                                token(145, invoiceHeaderTokens.get(1)),
                                token(260, invoiceHeaderTokens.get(2)),
                                token(315, invoiceHeaderTokens.get(3)),
                                token(370, invoiceHeaderTokens.get(4)),
                                token(445, invoiceHeaderTokens.get(5)),
                                token(505, invoiceHeaderTokens.get(6))
                        },
                        {
                                token(40, "门诊检查"),
                                token(145, "检查费"),
                                token(260, "次"),
                                token(315, "2"),
                                token(370, "100.00"),
                                token(445, "0.00"),
                                token(505, "西药")
                        },
                        {
                                token(40, provinceHeaderTokens.get(0)),
                                token(170, provinceHeaderTokens.get(1)),
                                token(340, provinceHeaderTokens.get(2))
                        },
                        {
                                token(40, "1"),
                                token(170, "医保统筹区"),
                                token(340, "深圳市南山区")
                        },
                        {
                                token(40, otherHeaderTokens.get(0)),
                                token(150, otherHeaderTokens.get(1)),
                                token(260, otherHeaderTokens.get(2)),
                                token(420, otherHeaderTokens.get(3))
                        },
                        {
                                token(40, "1"),
                                token(150, "西药"),
                                token(260, "西药费"),
                                token(420, "MIIS-OP-LAYOUT-001")
                        },
                        {token(40, findAnchor(profile, "outpatient-total-line").text + " 100.00")},
                        {token(40, findAnchor(profile, "outpatient-tax-line").text + " 0.00")},
                        {token(40, findAnchor(profile, "outpatient-total-amount-upper-line").text + " 壹佰元整")},
                        {token(40, findAnchor(profile, "outpatient-total-amount-lower-line").text + "100.00")},
                        {token(40, findAnchor(profile, "outpatient-drawer-line").text + ":Drawer A")}
                }), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.OFD);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-medical-outpatient");
        assertThat(result.metadata.layoutProfileId).isEqualTo("digital-medical-outpatient");
        assertThat(result.metadata.ofdParseStrategy).isEqualTo("layout");
        assertThat(result.metadata.extractionMode).isEqualTo("ofd-layout");
        assertThat(result.metadata.degradedReasons).isEmpty();
        assertThat(result.document.documentInfo.title).isEqualTo("电子发票（普通发票）");
        assertThat(result.document.documentInfo.invoiceNumber).isEqualTo("23442000000000130210");
        assertThat(result.document.documentInfo.issueDate).isEqualTo("2024-01-06 10:11:12");
        assertThat(result.document.seller.name).isEqualTo("SELLER LTD");
        assertThat(result.document.seller.taxId).isEqualTo("91440000SELLER0001");
        assertThat(result.document.buyer.name).isEqualTo("BUYER LTD");
        assertThat(result.document.buyer.taxId).isEqualTo("91310000BUYER00001");
        assertThat(result.document.totals.amountExcludingTax).isEqualByComparingTo("100.00");
        assertThat(result.document.totals.taxAmount).isEqualByComparingTo("0.00");
        assertThat(result.document.totals.amountIncludingTaxUpper).isEqualTo("壹佰元整");
        assertThat(result.document.totals.amountIncludingTax).isEqualByComparingTo("100.00");
        assertThat(result.document.remarks.drawer).isEqualTo("Drawer A");
        assertThat(result.document.specificInfo.medicalServiceOutpatient.invoiceDetails).hasSize(1);
        assertThat(result.document.specificInfo.medicalServiceOutpatient.provinceCustomElements).hasSize(1);
        assertThat(result.document.specificInfo.medicalServiceOutpatient.otherDetails).hasSize(1);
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
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.medicalServiceOutpatient.invoiceDetails").strategy)
                .isEqualTo("layout-table");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.medicalServiceOutpatient.provinceCustomElements").strategy)
                .isEqualTo("layout-table");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.medicalServiceOutpatient.otherDetails").strategy)
                .isEqualTo("layout-table");
    }

    @Test
    void shouldParseMedicalInpatientThroughStructuredOfdLayoutMainPath() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "medical-inpatient-layout.ofd";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;
        requestContext.templateId = "digital-medical-inpatient";

        SpecCatalog specCatalog = new SpecCatalog();
        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog
                .findPdfLayoutProfile("digital-medical-inpatient")
                .orElseThrow();
        SpecAssetModels.RegionDefinition invoiceDetailsRegion = findRegion(profile, "inpatient-invoice-details");
        SpecAssetModels.RegionDefinition provinceRegion = findRegion(profile, "inpatient-province-custom-elements");
        SpecAssetModels.RegionDefinition otherRegion = findRegion(profile, "inpatient-other-details");
        SpecAssetModels.RegionDefinition feeRegion = findRegion(profile, "medical-fee-list-page");

        java.util.List<String> invoiceHeaderTokens = new java.util.ArrayList<>();
        invoiceDetailsRegion.columns.stream()
                .map(column -> column.keywords.get(0))
                .forEach(invoiceHeaderTokens::add);
        java.util.List<String> provinceHeaderTokens = new java.util.ArrayList<>();
        provinceHeaderTokens.add(findAnchor(profile, "inpatient-province-custom-header").text);
        provinceRegion.columns.stream()
                .map(column -> column.keywords.get(0))
                .forEach(provinceHeaderTokens::add);
        java.util.List<String> feeHeaderTokens = new java.util.ArrayList<>();
        feeHeaderTokens.add(findAnchor(profile, "medical-fee-list-header").text);
        feeRegion.columns.stream()
                .map(column -> column.keywords.get(0))
                .forEach(feeHeaderTokens::add);

        ParseResult result = service.parse(buildPagedStructuredOfdByPositionedTokens(
                new PositionedToken[][] {
                        {token(40, "电子发票（普通发票）")},
                        {token(40, profile.detectionKeywords.get(4))},
                        {token(40, findAnchor(profile, "inpatient-invoice-number-line").text + ":23442000000000130211")},
                        {token(40, findAnchor(profile, "inpatient-issue-date-line").text + ":2024-01-06")},
                        {token(40, findAnchor(profile, "inpatient-seller-name-line").text + ":SELLER LTD")},
                        {token(40, findAnchor(profile, "inpatient-seller-tax-id-line").text + ":91440000SELLER0001")},
                        {token(40, findAnchor(profile, "inpatient-buyer-name-line").text + ":BUYER LTD")},
                        {token(40, findAnchor(profile, "inpatient-buyer-tax-id-line").text + ":91310000BUYER00001")},
                        {token(40, "业务流水号:BIZ-IP-LAYOUT-001")},
                        {token(40, "病历号:CASE-LAYOUT-001")},
                        {token(40, "住院号:IP-LAYOUT-001")},
                        {token(40, "住院时间起:20240101")},
                        {token(40, "住院时间止:20240106")},
                        {
                                token(40, invoiceHeaderTokens.get(0)),
                                token(160, invoiceHeaderTokens.get(1)),
                                token(230, invoiceHeaderTokens.get(2)),
                                token(290, invoiceHeaderTokens.get(3)),
                                token(340, invoiceHeaderTokens.get(4)),
                                token(460, invoiceHeaderTokens.get(5)),
                                token(520, invoiceHeaderTokens.get(6)),
                                token(552, invoiceHeaderTokens.get(7))
                        },
                        {
                                token(40, "西药费"),
                                token(160, "50.00"),
                                token(230, "0.00"),
                                token(290, "乙类"),
                                token(340, "床位费"),
                                token(460, "50.00"),
                                token(520, "0.00"),
                                token(552, "甲类")
                        },
                        {
                                token(40, provinceHeaderTokens.get(0)),
                                token(170, provinceHeaderTokens.get(1)),
                                token(340, provinceHeaderTokens.get(2))
                        },
                        {
                                token(40, "1"),
                                token(170, "医保统筹区"),
                                token(340, "深圳市南山区")
                        },
                        {token(40, "明细序号"), token(150, "备注")},
                        {
                                token(40, "1"),
                                token(150, "出院结算说明")
                        },
                        {token(40, findAnchor(profile, "inpatient-total-line").text + " 100.00")},
                        {token(40, findAnchor(profile, "inpatient-tax-line").text + " 0.00")},
                        {token(40, findAnchor(profile, "inpatient-total-amount-upper-line").text + " 壹佰元整")},
                        {token(40, findAnchor(profile, "inpatient-total-amount-lower-line").text + "100.00")},
                        {token(40, findAnchor(profile, "inpatient-drawer-line").text + ":Drawer A")}
                },
                new PositionedToken[][] {
                        {token(40, "收款单位"), token(140, "示例市第一医院")},
                        {
                                token(40, feeHeaderTokens.get(0)),
                                token(220, "数量"),
                                token(252, "/"),
                                token(262, "单位"),
                                token(330, feeHeaderTokens.get(2)),
                                token(420, feeHeaderTokens.get(3)),
                                token(490, feeHeaderTokens.get(4))
                        },
                        {
                                token(40, "西药费"),
                                token(220, "2"),
                                token(262, "次"),
                                token(340, "50.00"),
                                token(430, "0.00"),
                                token(500, "乙类")
                        },
                        {token(40, findAnchor(profile, "medical-fee-list-subtotal").text), token(340, "100.00"), token(430, "0.00")},
                        {token(40, findAnchor(profile, "medical-fee-list-payee").text + " 示例市第一医院")}
                }), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.OFD);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-medical-inpatient");
        assertThat(result.metadata.layoutProfileId).isEqualTo("digital-medical-inpatient");
        assertThat(result.metadata.ofdParseStrategy).isEqualTo("layout");
        assertThat(result.metadata.extractionMode).isEqualTo("ofd-layout");
        assertThat(result.metadata.degradedReasons).isEmpty();
        assertThat(result.document.documentInfo.title).isEqualTo("电子发票（普通发票）");
        assertThat(result.document.documentInfo.invoiceNumber).isEqualTo("23442000000000130211");
        assertThat(result.document.documentInfo.issueDate).isEqualTo("2024-01-06");
        assertThat(result.document.seller.name).isEqualTo("SELLER LTD");
        assertThat(result.document.seller.taxId).isEqualTo("91440000SELLER0001");
        assertThat(result.document.buyer.name).isEqualTo("BUYER LTD");
        assertThat(result.document.buyer.taxId).isEqualTo("91310000BUYER00001");
        assertThat(result.document.totals.amountExcludingTax).isEqualByComparingTo("100.00");
        assertThat(result.document.totals.taxAmount).isEqualByComparingTo("0.00");
        assertThat(result.document.totals.amountIncludingTaxUpper).isEqualTo("壹佰元整");
        assertThat(result.document.totals.amountIncludingTax).isEqualByComparingTo("100.00");
        assertThat(result.document.remarks.drawer).isEqualTo("Drawer A");
        assertThat(result.document.specificInfo.medicalServicesInpatient.invoiceDetails).hasSize(1);
        assertThat(result.document.specificInfo.medicalServicesInpatient.provinceCustomElements).hasSize(1);
        assertThat(result.document.specificInfo.medicalServicesInpatient.otherDetails).hasSize(1);
        assertThat(result.document.specificInfo.medicalServicesInpatient.feeDetails).hasSize(1);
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
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.medicalServicesInpatient.invoiceDetails").strategy)
                .isEqualTo("layout-table");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.medicalServicesInpatient.provinceCustomElements").strategy)
                .isEqualTo("layout-table");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.medicalServicesInpatient.otherDetails").strategy)
                .isEqualTo("layout-table");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.medicalServicesInpatient.feeDetails").strategy)
                .isEqualTo("layout-table");
    }

    @Test
    void shouldContinueStructuredOfdTableAcrossPagesWhenContinuationMarkerExists() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "structured-toll-multipage.ofd";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;

        SpecCatalog specCatalog = new SpecCatalog();
        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog.findPdfLayoutProfile("digital-toll")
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
        String titleLine = findAnchor(profile, "toll-title-line").text;
        String invoiceNumberLine = findAnchor(profile, "toll-invoice-number-line").text + ":23442000000000130198";
        String issueDateLine = findAnchor(profile, "toll-issue-date-line").text + ":2024-01-06";
        String sellerNameLine = findAnchor(profile, "toll-seller-name-line").text + ":SELLER LTD";
        String sellerTaxIdLine = findAnchor(profile, "toll-seller-tax-id-line").text + ":91440000SELLER0001";
        String buyerNameLine = findAnchor(profile, "toll-buyer-name-line").text + ":BUYER LTD";
        String buyerTaxIdLine = findAnchor(profile, "toll-buyer-tax-id-line").text + ":91310000BUYER00001";
        String taxLine = findAnchor(profile, "toll-tax-line").text + " *";
        String totalAmountUpperLine = findAnchor(profile, "toll-total-amount-upper-line").text + " 伍拾元整";
        String totalAmountLowerLine = findAnchor(profile, "toll-total-amount-lower-line").text + "50.00";
        String drawerLine = findAnchor(profile, "toll-line-items-footer-drawer").text + ":Drawer A";
        String[] headerTokenArray = headerTokens.toArray(String[]::new);
        String[] firstRowTokens = {"*????????", "?A12345", "1???", "2024-01-06", "2024-01-06", "20.00", "9%", "1.80"};
        String[] secondRowTokens = {"*????????", "?A12345", "1???", "2024-01-07", "2024-01-07", "30.00", "9%", "2.70"};

        ParseResult result = service.parse(buildPagedStructuredOfdByTokens(
                new String[][] {
                        {titleLine},
                        {invoiceNumberLine},
                        {issueDateLine},
                        {sellerNameLine},
                        {sellerTaxIdLine},
                        {buyerNameLine},
                        {buyerTaxIdLine},
                        headerTokenArray,
                        firstRowTokens
                },
                new String[][] {
                        headerTokenArray,
                        secondRowTokens,
                        {footerAnchor.text, "50.00"},
                        {taxLine},
                        {totalAmountUpperLine},
                        {totalAmountLowerLine},
                        {drawerLine},
                        {"? 2 ? ? 2 ?"}
                }), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.OFD);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("digital-toll");
        assertThat(result.metadata.ofdParseStrategy).isEqualTo("layout");
        assertThat(result.metadata.extractionMode).isEqualTo("ofd-layout");
        assertThat(result.metadata.degradedReasons).isEmpty();
        assertThat(result.document.lineItems).hasSize(2);
        assertThat(result.document.lineItems.get(1).travelDateEnd).isEqualTo("2024-01-07");
        assertThat(result.document.lineItems.get(1).amount).isEqualByComparingTo("30.00");
        assertThat(result.document.parseMetadata.fieldSources.get("lineItems").strategy).isEqualTo("layout-table");
    }

    @Test
    void shouldDecodeQrPayloadFromPdfInvoice() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "sample-with-qr.pdf";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;
        requestContext.templateId = "base-digital-normal";

        String qrPayloadPrefix = "01,32,,23442000000000130159,113.00,20240106,,";
        String expectedCrc = QrSupport.computePayloadPrefixCrc(qrPayloadPrefix);
        String qrPayload = qrPayloadPrefix + expectedCrc;

        ParseResult result = service.parse(buildPdfWithQr(qrPayload), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("base-digital-normal");
        assertThat(result.metadata.layoutProfileId).isEqualTo("base-digital-normal");
        assertThat(result.metadata.extractionMode).isEqualTo("pdf-layout");
        assertThat(result.metadata.evidenceFlags).contains("layout-pdf-tokenized");
        assertThat(result.document.documentInfo.qrInfo.rawPayload).isEqualTo(qrPayload);
        assertThat(result.document.documentInfo.qrInfo.version).isEqualTo("01");
        assertThat(result.document.documentInfo.qrInfo.invoiceTypeCode).isEqualTo("32");
        assertThat(result.document.documentInfo.qrInfo.invoiceNumber).isEqualTo("23442000000000130159");
        assertThat(result.document.documentInfo.qrInfo.amountIncludingTax).isEqualByComparingTo("113.00");
        assertThat(result.document.documentInfo.qrInfo.issueDate).isEqualTo("20240106");
        assertThat(result.document.documentInfo.qrInfo.crc).isEqualTo(expectedCrc);
        assertThat(completenessStatus(result, "documentInfo.qrInfo.invoiceCode")).isEqualTo("NOT_VISIBLE");
    }

    @Test
    void shouldDecodeQrPayloadFromStructuredOfdInvoice() throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = "sample-with-qr.ofd";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;
        requestContext.templateId = "base-digital-normal";

        String qrPayloadPrefix = "01,32,,23442000000000130158,113.00,20240106,,";
        String expectedCrc = QrSupport.computePayloadPrefixCrc(qrPayloadPrefix);
        String qrPayload = qrPayloadPrefix + expectedCrc;

        ParseResult result = service.parse(buildOfdWithStructuredLayoutAndQr(qrPayload,
                "电子发票（普通发票）",
                "发票号码:23442000000000130158",
                "开票日期:2024年1月6日",
                "销售方名称:SELLER LTD",
                "销售方统一社会信用代码/纳税人识别号:91440000SELLER0001",
                "购买方名称:BUYER LTD",
                "购买方统一社会信用代码/纳税人识别号:91310000BUYER00001",
                "项目名称",
                "*信息技术服务 1 100.00 100.00 13% 13.00",
                "合计 100.00",
                "税额 13.00",
                "价税合计（大写）壹佰壹拾叁元整",
                "价税合计（小写）113.00",
                "开票人:Drawer A"), requestContext);

        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.OFD);
        assertThat(result.metadata.matchedTemplateId).isEqualTo("base-digital-normal");
        assertThat(result.metadata.layoutProfileId).isEqualTo("base-digital-normal");
        assertThat(result.metadata.ofdParseStrategy).isEqualTo("layout");
        assertThat(result.metadata.extractionMode).isEqualTo("ofd-layout");
        assertThat(result.metadata.evidenceFlags).contains("layout-ofd-structured", "layout-ofd-qr-candidate",
                "layout-ofd-qr-decoded");
        assertThat(result.document.documentInfo.qrInfo.rawPayload).isEqualTo(qrPayload);
        assertThat(result.document.documentInfo.qrInfo.version).isEqualTo("01");
        assertThat(result.document.documentInfo.qrInfo.invoiceTypeCode).isEqualTo("32");
        assertThat(result.document.documentInfo.qrInfo.invoiceNumber).isEqualTo("23442000000000130158");
        assertThat(result.document.documentInfo.qrInfo.amountIncludingTax).isEqualByComparingTo("113.00");
        assertThat(result.document.documentInfo.qrInfo.issueDate).isEqualTo("20240106");
        assertThat(result.document.documentInfo.qrInfo.crc).isEqualTo(expectedCrc);
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.qrInfo.rawPayload").strategy)
                .isEqualTo("qr-code");
        assertThat(result.document.parseMetadata.fieldSources.get("documentInfo.qrInfo.crc").strategy)
                .isEqualTo("qr-code");
        assertThat(completenessStatus(result, "documentInfo.qrInfo.invoiceCode")).isEqualTo("NOT_VISIBLE");
    }

    private byte[] buildOfd(String xml) throws Exception {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        try (ZipOutputStream zipOutputStream = new ZipOutputStream(outputStream, StandardCharsets.UTF_8)) {
            zipOutputStream.putNextEntry(new ZipEntry("Doc_0/Attachs/original_invoice.xml"));
            zipOutputStream.write(xml.getBytes(StandardCharsets.UTF_8));
            zipOutputStream.closeEntry();
        }
        return outputStream.toByteArray();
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

    private byte[] buildOfdWithStructuredLayoutAndQr(String qrPayload, String... lines) throws Exception {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        try (ZipOutputStream zipOutputStream = new ZipOutputStream(outputStream, StandardCharsets.UTF_8)) {
            zipOutputStream.putNextEntry(new ZipEntry("Doc_0/Pages/Page_0/Content.xml"));
            zipOutputStream.write(buildStructuredOfdContentXmlWithImage(lines).getBytes(StandardCharsets.UTF_8));
            zipOutputStream.closeEntry();

            zipOutputStream.putNextEntry(new ZipEntry("Doc_0/Res/qr.png"));
            writeQrPng(qrPayload, zipOutputStream);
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

    private byte[] buildPagedStructuredOfdByTokens(String[][]... pages) throws Exception {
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

    private byte[] buildPagedStructuredOfdByPositionedTokens(PositionedToken[][]... pages) throws Exception {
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

    private String buildStructuredOfdContentXmlWithImage(String... lines) {
        StringBuilder builder = new StringBuilder();
        builder.append("""
                <?xml version="1.0" encoding="UTF-8"?>
                <ofd:Page xmlns:ofd="http://www.ofdspec.org/2016">
                  <ofd:Content>
                    <ofd:Layer ID="0">
                      <ofd:ImageObject ID="900" Boundary="18 690 120 120"/>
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

    private String buildStructuredOfdContentXml(String[][] linesByTokens) {
        StringBuilder builder = new StringBuilder();
        builder.append("""
                <?xml version="1.0" encoding="UTF-8"?>
                <ofd:Page xmlns:ofd="http://www.ofdspec.org/2016">
                  <ofd:Content>
                    <ofd:Layer ID="0">
                      <ofd:PathObject ID="900" Boundary="18 690 120 120"/>
                """);
        int objectId = 1;
        for (int lineIndex = 0; lineIndex < linesByTokens.length; lineIndex++) {
            float y = 40 + (lineIndex * 18);
            float x = 20;
            for (String token : linesByTokens[lineIndex]) {
                float width = Math.max(24, token.length() * 12);
                builder.append("      <ofd:TextObject ID=\"")
                        .append(objectId++)
                        .append("\" Boundary=\"")
                        .append(x)
                        .append(" ")
                        .append(y)
                        .append(" ")
                        .append(width)
                        .append(" 12\">")
                        .append("<ofd:TextCode X=\"0\" Y=\"0\">")
                        .append(escapeXml(token))
                        .append("</ofd:TextCode></ofd:TextObject>\n");
                x += width + 18;
            }
        }
        builder.append("""
                    </ofd:Layer>
                  </ofd:Content>
                </ofd:Page>
                """);
        return builder.toString();
    }

    private String buildStructuredOfdContentXml(PositionedToken[][] linesByTokens) {
        StringBuilder builder = new StringBuilder();
        builder.append("""
                <?xml version="1.0" encoding="UTF-8"?>
                <ofd:Page xmlns:ofd="http://www.ofdspec.org/2016">
                  <ofd:Content>
                    <ofd:Layer ID="0">
                      <ofd:PathObject ID="900" Boundary="18 690 120 120"/>
                """);
        int objectId = 1;
        for (int lineIndex = 0; lineIndex < linesByTokens.length; lineIndex++) {
            float y = 40 + (lineIndex * 18);
            for (PositionedToken token : linesByTokens[lineIndex]) {
                float width = Math.max(24, token.text.length() * 12);
                builder.append("      <ofd:TextObject ID=\"")
                        .append(objectId++)
                        .append("\" Boundary=\"")
                        .append(token.x)
                        .append(" ")
                        .append(y)
                        .append(" ")
                        .append(width)
                        .append(" 12\">")
                        .append("<ofd:TextCode X=\"0\" Y=\"0\">")
                        .append(escapeXml(token.text))
                        .append("</ofd:TextCode></ofd:TextObject>\n");
            }
        }
        builder.append("""
                    </ofd:Layer>
                  </ofd:Content>
                </ofd:Page>
                """);
        return builder.toString();
    }

    private SpecAssetModels.AnchorDefinition findAnchor(SpecAssetModels.PdfLayoutProfileDefinition profile, String anchorId) {
        return profile.anchors.stream()
                .filter(anchor -> anchorId.equals(anchor.id))
                .findFirst()
                .orElseThrow();
    }

    private SpecAssetModels.RegionDefinition findRegion(SpecAssetModels.PdfLayoutProfileDefinition profile, String regionId) {
        return profile.regions.stream()
                .filter(region -> regionId.equals(region.id))
                .findFirst()
                .orElseThrow();
    }

    private String splitTwoCharacterAnchor(String anchorText) {
        if (anchorText == null || anchorText.length() < 2) {
            return anchorText;
        }
        return anchorText.substring(0, 1) + " " + anchorText.substring(1);
    }

    private PositionedToken token(float x, String text) {
        return new PositionedToken(x, text);
    }

    private static final class PositionedToken {
        private final float x;
        private final String text;

        private PositionedToken(float x, String text) {
            this.x = x;
            this.text = text;
        }
    }

    private static final class SimpleStructuredLayoutFixture {
        private String profileId;
        private String fileStem;
        private String invoiceNumber = "23442000000000130999";
        private String lineItemName;
        private String lineItemAmountExcludingTax = "100.00";
        private String lineItemTaxRateDisplay = "13%";
        private String lineItemTaxAmount = "13.00";
        private String taxAmount = "13.00";
        private String amountIncludingTax = "113.00";
        private java.util.List<String> extraLines = java.util.List.of();
        private java.util.function.BiConsumer<ParseResult, ParseResult> extraAssertions = (left, right) -> {
        };

        private SimpleStructuredLayoutFixture withExtraLines(String... extraLines) {
            this.extraLines = java.util.List.of(extraLines);
            return this;
        }

        private SimpleStructuredLayoutFixture withLineItemAmountExcludingTax(String lineItemAmountExcludingTax) {
            this.lineItemAmountExcludingTax = lineItemAmountExcludingTax;
            return this;
        }

        private SimpleStructuredLayoutFixture withLineItemTaxAmount(String lineItemTaxAmount) {
            this.lineItemTaxAmount = lineItemTaxAmount;
            return this;
        }

        private SimpleStructuredLayoutFixture withTaxAmount(String taxAmount) {
            this.taxAmount = taxAmount;
            return this;
        }

        private SimpleStructuredLayoutFixture withAmountIncludingTax(String amountIncludingTax) {
            this.amountIncludingTax = amountIncludingTax;
            return this;
        }

        private SimpleStructuredLayoutFixture withExtraAssertions(
                java.util.function.BiConsumer<ParseResult, ParseResult> extraAssertions) {
            this.extraAssertions = extraAssertions;
            return this;
        }
    }

    private String escapeXml(String value) {
        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }

    private byte[] buildPdfWithQr(String qrPayload) throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                contentStream.drawImage(LosslessFactory.createFromImage(document, buildQrImage(qrPayload)), 20, 650, 110, 110);
            }
            document.save(outputStream);
            return outputStream.toByteArray();
        }
    }

    private BufferedImage buildQrImage(String qrPayload) throws WriterException {
        BitMatrix bitMatrix = new QRCodeWriter().encode(qrPayload, BarcodeFormat.QR_CODE, 160, 160);
        return MatrixToImageWriter.toBufferedImage(bitMatrix);
    }

    private byte[] buildStructuredPdfByPositionedTokens(PositionedToken[][] linesByTokens) throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PDType0Font font = TestFontSupport.loadChineseFont(document);

            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                float y = 760;
                for (PositionedToken[] line : linesByTokens) {
                    for (PositionedToken token : line) {
                        writeText(contentStream, font, token.x, y, token.text);
                    }
                    y -= 18;
                }
            }

            document.save(outputStream);
            return outputStream.toByteArray();
        }
    }

    private PositionedToken[][] buildStandardStructuredLayoutTokens(
            SpecAssetModels.PdfLayoutProfileDefinition profile,
            SimpleStructuredLayoutFixture fixture) {
        java.util.List<PositionedToken[]> lines = new java.util.ArrayList<>();
        SpecAssetModels.RegionDefinition region = profile.regions.stream()
                .filter(candidate -> "table".equals(candidate.mode))
                .findFirst()
                .orElseThrow();

        java.util.List<String> headerTokens = new java.util.ArrayList<>();
        headerTokens.add(findAnchor(profile, region.pageAnchorIds.get(0)).text);
        region.columns.stream()
                .map(column -> column.keywords.get(0))
                .forEach(headerTokens::add);

        lines.add(new PositionedToken[] {token(40, "电子发票（普通发票）")});
        lines.add(new PositionedToken[] {token(40, findAnchorBySuffix(profile, "-invoice-number-line").text + ":" + fixture.invoiceNumber)});
        lines.add(new PositionedToken[] {token(40, findAnchorBySuffix(profile, "-issue-date-line").text + ":2024-01-06")});
        lines.add(new PositionedToken[] {token(40, findAnchorBySuffix(profile, "-seller-name-line").text + ":SELLER LTD")});
        lines.add(new PositionedToken[] {token(40, findAnchorBySuffix(profile, "-seller-tax-id-line").text + ":91440000SELLER0001")});
        lines.add(new PositionedToken[] {token(40, findAnchorBySuffix(profile, "-buyer-name-line").text + ":BUYER LTD")});
        lines.add(new PositionedToken[] {token(40, findAnchorBySuffix(profile, "-buyer-tax-id-line").text + ":91310000BUYER00001")});
        String specializedKeywordLine = profile.detectionKeywords.size() > 4
                ? profile.detectionKeywords.stream()
                        .skip(4)
                        .findFirst()
                        .filter(keyword -> fixture.extraLines.stream().noneMatch(line -> line.contains(keyword)))
                        .orElse(null)
                : null;
        if (specializedKeywordLine != null) {
            lines.add(new PositionedToken[] {token(40, specializedKeywordLine)});
        }
        for (String extraLine : fixture.extraLines) {
            lines.add(new PositionedToken[] {token(40, extraLine)});
        }
        lines.add(new PositionedToken[] {
                token(40, headerTokens.get(0)),
                token(155, headerTokens.get(1)),
                token(235, headerTokens.get(2)),
                token(285, headerTokens.get(3)),
                token(335, headerTokens.get(4)),
                token(395, headerTokens.get(5)),
                token(455, headerTokens.get(6)),
                token(540, headerTokens.get(7))
        });
        lines.add(new PositionedToken[] {
                token(40, fixture.lineItemName),
                token(155, "MODEL-A"),
                token(235, "ITEM"),
                token(285, "1"),
                token(335, fixture.lineItemAmountExcludingTax),
                token(395, fixture.lineItemAmountExcludingTax),
                token(455, fixture.lineItemTaxRateDisplay),
                token(540, fixture.lineItemTaxAmount)
        });
        lines.add(new PositionedToken[] {
                token(40, findAnchorBySuffix(profile, "-total-line").text + " " + fixture.lineItemAmountExcludingTax)
        });
        SpecAssetModels.AnchorDefinition taxAnchor = findOptionalAnchorBySuffix(profile, "-tax-line");
        if (taxAnchor != null) {
            lines.add(new PositionedToken[] {token(40, taxAnchor.text + " " + fixture.taxAmount)});
        }
        lines.add(new PositionedToken[] {
                token(40, findAnchorBySuffix(profile, "-total-amount-upper-line").text + " UPPER-AMOUNT")
        });
        lines.add(new PositionedToken[] {
                token(40, findAnchorBySuffix(profile, "-total-amount-lower-line").text + fixture.amountIncludingTax)
        });
        lines.add(new PositionedToken[] {
                token(40, findAnchorBySuffix(profile, "-drawer-line").text + ":Drawer A")
        });
        return lines.toArray(PositionedToken[][]::new);
    }

    private byte[] buildBaseDigitalSpecialStructuredPdfLayoutSample(
            String titleLine,
            String issueDateLine,
            String partyNameLine,
            String partyTaxIdLine,
            java.util.List<String> headerTokens,
            String totalLine,
            String totalAmountLine,
            String buyerBankLine,
            String sellerBankLine,
            String payeeReviewerLine,
            String paymentLine,
            String drawerLine) throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PDType0Font font = TestFontSupport.loadChineseFont(document);

            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                writeText(contentStream, font, 40, 760, titleLine);
                writeText(contentStream, font, 40, 742, issueDateLine);
                writeText(contentStream, font, 40, 724, partyNameLine);
                writeText(contentStream, font, 40, 706, partyTaxIdLine);

                writeText(contentStream, font, 40, 620, headerTokens.get(0));
                writeText(contentStream, font, 155, 620, headerTokens.get(1));
                writeText(contentStream, font, 235, 620, headerTokens.get(2));
                writeText(contentStream, font, 285, 620, headerTokens.get(3));
                writeText(contentStream, font, 335, 620, headerTokens.get(4));
                writeText(contentStream, font, 395, 620, headerTokens.get(5));
                writeText(contentStream, font, 455, 620, headerTokens.get(6));
                writeText(contentStream, font, 540, 620, headerTokens.get(7));

                writeText(contentStream, font, 40, 602, "*CONSULTING");
                writeText(contentStream, font, 155, 602, "MODEL-A");
                writeText(contentStream, font, 235, 602, "ITEM");
                writeText(contentStream, font, 285, 602, "1");
                writeText(contentStream, font, 335, 602, "100.00");
                writeText(contentStream, font, 395, 602, "100.00");
                writeText(contentStream, font, 455, 602, "13%");
                writeText(contentStream, font, 540, 602, "13.00");

                writeText(contentStream, font, 40, 566, totalLine);
                writeText(contentStream, font, 40, 548, totalAmountLine);
                writeText(contentStream, font, 40, 530, buyerBankLine);
                writeText(contentStream, font, 40, 512, sellerBankLine);
                writeText(contentStream, font, 40, 494, payeeReviewerLine);
                writeText(contentStream, font, 40, 476, paymentLine);
                writeText(contentStream, font, 40, 458, drawerLine);
            }

            document.save(outputStream);
            return outputStream.toByteArray();
        }
    }

    private byte[] buildBaseDigitalNormalStructuredPdfLayoutSample(
            String titleLine,
            String invoiceNumberLine,
            String issueDateLine,
            String sellerNameLine,
            String sellerTaxIdLine,
            String buyerNameLine,
            String buyerTaxIdLine,
            java.util.List<String> headerTokens,
            String totalLine,
            String taxLine,
            String totalAmountUpperLine,
            String totalAmountLowerLine,
            String remarkHeaderLine,
            String buyerBankLine,
            String sellerBankLine,
            String payeeReviewerLine,
            String paymentLine,
            String drawerLine) throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PDType0Font font = TestFontSupport.loadChineseFont(document);

            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                writeText(contentStream, font, 40, 760, titleLine);
                writeText(contentStream, font, 40, 742, invoiceNumberLine);
                writeText(contentStream, font, 40, 724, issueDateLine);
                writeText(contentStream, font, 40, 706, sellerNameLine);
                writeText(contentStream, font, 40, 688, sellerTaxIdLine);
                writeText(contentStream, font, 40, 670, buyerNameLine);
                writeText(contentStream, font, 40, 652, buyerTaxIdLine);

                writeText(contentStream, font, 40, 620, headerTokens.get(0));
                writeText(contentStream, font, 155, 620, headerTokens.get(1));
                writeText(contentStream, font, 235, 620, headerTokens.get(2));
                writeText(contentStream, font, 285, 620, headerTokens.get(3));
                writeText(contentStream, font, 335, 620, headerTokens.get(4));
                writeText(contentStream, font, 395, 620, headerTokens.get(5));
                writeText(contentStream, font, 455, 620, headerTokens.get(6));
                writeText(contentStream, font, 540, 620, headerTokens.get(7));

                writeText(contentStream, font, 40, 602, "*SOFTWARE");
                writeText(contentStream, font, 155, 602, "MODEL-A");
                writeText(contentStream, font, 235, 602, "ITEM");
                writeText(contentStream, font, 285, 602, "1");
                writeText(contentStream, font, 335, 602, "100.00");
                writeText(contentStream, font, 395, 602, "100.00");
                writeText(contentStream, font, 455, 602, "13%");
                writeText(contentStream, font, 540, 602, "13.00");

                writeText(contentStream, font, 40, 566, totalLine);
                writeText(contentStream, font, 40, 548, taxLine);
                writeText(contentStream, font, 40, 530, totalAmountUpperLine);
                writeText(contentStream, font, 40, 512, totalAmountLowerLine);
                writeText(contentStream, font, 40, 494, remarkHeaderLine);
                writeText(contentStream, font, 40, 476, buyerBankLine);
                writeText(contentStream, font, 40, 458, sellerBankLine);
                writeText(contentStream, font, 40, 440, payeeReviewerLine);
                writeText(contentStream, font, 40, 422, paymentLine);
                writeText(contentStream, font, 40, 404, drawerLine);
            }

            document.save(outputStream);
            return outputStream.toByteArray();
        }
    }

    private byte[] buildPdfFromTextLines(String... lines) throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PDType0Font font = TestFontSupport.loadChineseFont(document);

            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                float y = 760;
                for (String line : lines) {
                    writeText(contentStream, font, 40, y, line);
                    y -= 18;
                }
            }

            document.save(outputStream);
            return outputStream.toByteArray();
        }
    }

    private byte[] buildRealEstateLeaseStructuredPdfLayoutSample(
            String titleLine,
            String labelLine,
            String invoiceNumberLine,
            String issueDateLine,
            String sellerNameLine,
            String sellerTaxIdLine,
            String buyerNameLine,
            String buyerTaxIdLine,
            String addressLabel,
            String termLabel,
            String crossRegionLabel,
            String warrantLabel,
            String plateLabel,
            java.util.List<String> headerTokens,
            String totalLine,
            String totalAmountUpperLine,
            String totalAmountLowerLine,
            String drawerLine) throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PDType0Font font = TestFontSupport.loadChineseFont(document);

            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                writeText(contentStream, font, 40, 760, titleLine);
                writeText(contentStream, font, 40, 742, labelLine);
                writeText(contentStream, font, 40, 724, invoiceNumberLine);
                writeText(contentStream, font, 40, 706, issueDateLine);
                writeText(contentStream, font, 40, 688, sellerNameLine);
                writeText(contentStream, font, 40, 670, sellerTaxIdLine);
                writeText(contentStream, font, 40, 652, buyerNameLine);
                writeText(contentStream, font, 40, 634, buyerTaxIdLine);

                writeText(contentStream, font, 40, 600, addressLabel);
                writeText(contentStream, font, 190, 600, "ADDR-003");
                writeText(contentStream, font, 40, 582, termLabel);
                writeText(contentStream, font, 190, 582, "2024-03-01 to 2025-02-28");
                writeText(contentStream, font, 40, 564, crossRegionLabel);
                writeText(contentStream, font, 190, 564, "Y");
                writeText(contentStream, font, 40, 546, warrantLabel);
                writeText(contentStream, font, 240, 546, "WARRANT-003");
                writeText(contentStream, font, 40, 528, plateLabel);
                writeText(contentStream, font, 190, 528, "PLATE-003");

                writeText(contentStream, font, 40, 492, headerTokens.get(0));
                writeText(contentStream, font, 155, 492, headerTokens.get(1));
                writeText(contentStream, font, 235, 492, headerTokens.get(2));
                writeText(contentStream, font, 285, 492, headerTokens.get(3));
                writeText(contentStream, font, 335, 492, headerTokens.get(4));
                writeText(contentStream, font, 395, 492, headerTokens.get(5));
                writeText(contentStream, font, 455, 492, headerTokens.get(6));
                writeText(contentStream, font, 540, 492, headerTokens.get(7));
                writeText(contentStream, font, 40, 474, "*LEASE-SERVICE");
                writeText(contentStream, font, 155, 474, "WARRANT-003");
                writeText(contentStream, font, 235, 474, "UNIT");
                writeText(contentStream, font, 285, 474, "1");
                writeText(contentStream, font, 335, 474, "300.00");
                writeText(contentStream, font, 395, 474, "300.00");
                writeText(contentStream, font, 455, 474, "9%");
                writeText(contentStream, font, 540, 474, "27.00");
                writeText(contentStream, font, 40, 438, totalLine);
                writeText(contentStream, font, 40, 420, "\u7a0e\u989d 27.00");
                writeText(contentStream, font, 40, 402, totalAmountUpperLine);
                writeText(contentStream, font, 40, 384, totalAmountLowerLine);
                writeText(contentStream, font, 40, 366, drawerLine);
            }

            document.save(outputStream);
            return outputStream.toByteArray();
        }
    }

    private byte[] buildRealEstateSaleStructuredPdfLayoutSample(
            String titleLine,
            String labelLine,
            String invoiceNumberLine,
            String issueDateLine,
            String sellerNameLine,
            String sellerTaxIdLine,
            String buyerNameLine,
            String buyerTaxIdLine,
            String unitNumberLabel,
            String addressLabel,
            String landProjectLabel,
            String crossRegionLabel,
            String approvedTaxPriceLabel,
            String actualTransactionLabel,
            String warrantLabel,
            java.util.List<String> headerTokens,
            String totalLine,
            String totalAmountUpperLine,
            String totalAmountLowerLine,
            String drawerLine) throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PDType0Font font = TestFontSupport.loadChineseFont(document);

            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                writeText(contentStream, font, 40, 760, titleLine);
                writeText(contentStream, font, 40, 742, labelLine);
                writeText(contentStream, font, 40, 724, invoiceNumberLine);
                writeText(contentStream, font, 40, 706, issueDateLine);
                writeText(contentStream, font, 40, 688, sellerNameLine);
                writeText(contentStream, font, 40, 670, sellerTaxIdLine);
                writeText(contentStream, font, 40, 652, buyerNameLine);
                writeText(contentStream, font, 40, 634, buyerTaxIdLine);

                writeText(contentStream, font, 40, 600, unitNumberLabel);
                writeText(contentStream, font, 250, 600, "UNIT-003");
                writeText(contentStream, font, 40, 582, addressLabel);
                writeText(contentStream, font, 190, 582, "ADDR-003");
                writeText(contentStream, font, 40, 564, landProjectLabel);
                writeText(contentStream, font, 230, 564, "LVAT-003");
                writeText(contentStream, font, 40, 546, crossRegionLabel);
                writeText(contentStream, font, 190, 546, "N");
                writeText(contentStream, font, 40, 528, approvedTaxPriceLabel);
                writeText(contentStream, font, 190, 528, "2880000.00");
                writeText(contentStream, font, 40, 510, actualTransactionLabel);
                writeText(contentStream, font, 250, 510, "3000000.00");
                writeText(contentStream, font, 40, 492, warrantLabel);
                writeText(contentStream, font, 240, 492, "WARRANT-003");

                writeText(contentStream, font, 40, 456, headerTokens.get(0));
                writeText(contentStream, font, 155, 456, headerTokens.get(1));
                writeText(contentStream, font, 235, 456, headerTokens.get(2));
                writeText(contentStream, font, 285, 456, headerTokens.get(3));
                writeText(contentStream, font, 335, 456, headerTokens.get(4));
                writeText(contentStream, font, 395, 456, headerTokens.get(5));
                writeText(contentStream, font, 455, 456, headerTokens.get(6));
                writeText(contentStream, font, 540, 456, headerTokens.get(7));
                writeText(contentStream, font, 40, 438, "*SALE-SERVICE");
                writeText(contentStream, font, 155, 438, "WARRANT-003");
                writeText(contentStream, font, 235, 438, "UNIT");
                writeText(contentStream, font, 285, 438, "1");
                writeText(contentStream, font, 335, 438, "300.00");
                writeText(contentStream, font, 395, 438, "300.00");
                writeText(contentStream, font, 455, 438, "9%");
                writeText(contentStream, font, 540, 438, "27.00");
                writeText(contentStream, font, 40, 402, totalLine);
                writeText(contentStream, font, 40, 384, "\u7a0e\u989d 27.00");
                writeText(contentStream, font, 40, 366, totalAmountUpperLine);
                writeText(contentStream, font, 40, 348, totalAmountLowerLine);
                writeText(contentStream, font, 40, 330, drawerLine);
            }

            document.save(outputStream);
            return outputStream.toByteArray();
        }
    }

    private void writeText(PDPageContentStream contentStream, PDType0Font font, float x, float y, String text)
            throws Exception {
        TestFontSupport.writeMixedText(contentStream, font, 12, x, y, text);
    }

    private void writeQrPng(String qrPayload, java.io.OutputStream outputStream) throws Exception {
        BitMatrix bitMatrix = new QRCodeWriter().encode(qrPayload, BarcodeFormat.QR_CODE, 160, 160);
        MatrixToImageWriter.writeToStream(bitMatrix, "PNG", outputStream);
    }

    private String completenessStatus(ParseResult result, String fieldKey) {
        return result.completeness.items.stream()
                .filter(item -> fieldKey.equals(item.fieldKey))
                .map(item -> item.status)
                .findFirst()
                .orElseThrow();
    }

    private ParseResult parseXmlSample(String fileName, String xml) {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = fileName;
        requestContext.requestedSourceFormat = SourceFormat.AUTO;
        return service.parse(xml.getBytes(StandardCharsets.UTF_8), requestContext);
    }

    private ParseResult parseOfdEmbeddedXmlSample(String fileName, String xml) throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = fileName;
        requestContext.requestedSourceFormat = SourceFormat.AUTO;
        return service.parse(buildOfd(xml), requestContext);
    }

    private ParseRequestContext parseLayoutRequest(String fileName, String templateId) {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.includeCompleteness = true;
        requestContext.includeValidation = true;
        requestContext.fileName = fileName;
        requestContext.requestedSourceFormat = SourceFormat.AUTO;
        requestContext.templateId = templateId;
        return requestContext;
    }

    private void assertSimpleStructuredLayoutParity(SimpleStructuredLayoutFixture fixture) throws Exception {
        SpecCatalog specCatalog = new SpecCatalog();
        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog.findPdfLayoutProfile(fixture.profileId)
                .orElseThrow();
        PositionedToken[][] lines = buildStandardStructuredLayoutTokens(profile, fixture);

        ParseResult pdfResult = service.parse(
                buildStructuredPdfByPositionedTokens(lines),
                parseLayoutRequest(fixture.fileStem + ".pdf", fixture.profileId));
        ParseResult ofdResult = service.parse(
                buildPagedStructuredOfdByPositionedTokens(lines),
                parseLayoutRequest(fixture.fileStem + ".ofd", fixture.profileId));

        assertCommonStandardStructuredLayoutParity(pdfResult, ofdResult, fixture.profileId);
        fixture.extraAssertions.accept(pdfResult, ofdResult);
    }

    private void assertOfdEmbeddedXml(ParseResult result) {
        assertThat(result.metadata.detectedSourceFormat).isEqualTo(SourceFormat.OFD);
        assertThat(result.metadata.ofdEmbeddedXmlEntry).endsWith("original_invoice.xml");
        assertThat(result.metadata.ofdParseStrategy).isEqualTo("embedded-xml");
        assertThat(result.metadata.extractionMode).isEqualTo("ofd-embedded-xml");
    }

    private void assertContainerOnlySpecificInfoRoots(ParseResult result) {
        assertThat(result.document.specificInfo.agriculturalProductsSales.present).isTrue();
        assertThat(result.document.specificInfo.agriculturalProductsPurchase.present).isTrue();
        assertThat(result.document.specificInfo.photovoltaicPurchase.present).isTrue();
        assertThat(result.document.specificInfo.rareEarth.present).isTrue();
        assertThat(result.document.specificInfo.refinedOil.present).isTrue();
        assertThat(result.document.specificInfo.tobacco.present).isTrue();
        assertThat(result.document.specificInfo.electronicTobacco.present).isTrue();
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "specificInfo.agriculturalProductsSales",
                        "specificInfo.agriculturalProductsPurchase",
                        "specificInfo.photovoltaicPurchase",
                        "specificInfo.rareEarth",
                        "specificInfo.refinedOil",
                        "specificInfo.tobacco",
                        "specificInfo.electronicTobacco");
        assertThat(result.document.parseMetadata.fieldSources.keySet())
                .noneMatch(fieldKey -> fieldKey.startsWith("specificInfo.agriculturalProductsSales."))
                .noneMatch(fieldKey -> fieldKey.startsWith("specificInfo.agriculturalProductsPurchase."))
                .noneMatch(fieldKey -> fieldKey.startsWith("specificInfo.photovoltaicPurchase."))
                .noneMatch(fieldKey -> fieldKey.startsWith("specificInfo.rareEarth."))
                .noneMatch(fieldKey -> fieldKey.startsWith("specificInfo.refinedOil."))
                .noneMatch(fieldKey -> fieldKey.startsWith("specificInfo.tobacco."))
                .noneMatch(fieldKey -> fieldKey.startsWith("specificInfo.electronicTobacco."));
    }

    private void assertStructuredCommonParity(ParseResult left, ParseResult right) {
        assertThat(right.document.documentInfo.invoiceNumber).isEqualTo(left.document.documentInfo.invoiceNumber);
        assertThat(right.document.documentInfo.invoiceTypeCode).isEqualTo(left.document.documentInfo.invoiceTypeCode);
        assertThat(right.document.documentInfo.invoiceTypeName).isEqualTo(left.document.documentInfo.invoiceTypeName);
        assertThat(right.document.documentInfo.title).isEqualTo(left.document.documentInfo.title);
        assertThat(right.document.documentInfo.platformNumber).isEqualTo(left.document.documentInfo.platformNumber);

        assertThat(right.document.buyer.name).isEqualTo(left.document.buyer.name);
        assertThat(right.document.buyer.taxId).isEqualTo(left.document.buyer.taxId);
        assertThat(right.document.seller.name).isEqualTo(left.document.seller.name);
        assertThat(right.document.seller.taxId).isEqualTo(left.document.seller.taxId);

        assertThat(right.document.totals.amountExcludingTax).isEqualByComparingTo(left.document.totals.amountExcludingTax);
        assertThat(right.document.totals.taxAmount).isEqualByComparingTo(left.document.totals.taxAmount);
        assertThat(right.document.totals.amountIncludingTax).isEqualByComparingTo(left.document.totals.amountIncludingTax);

        assertThat(right.document.additionalInfo.remark).isEqualTo(left.document.additionalInfo.remark);
        assertThat(right.document.remarks.paymentChannel).isEqualTo(left.document.remarks.paymentChannel);
        assertThat(right.document.remarks.transactionNumber).isEqualTo(left.document.remarks.transactionNumber);

        assertThat(right.document.lineItems).hasSize(left.document.lineItems.size());
        assertThat(right.document.lineItems.get(0).name).isEqualTo(left.document.lineItems.get(0).name);
        assertThat(right.document.lineItems.get(0).amount).isEqualByComparingTo(left.document.lineItems.get(0).amount);
        assertThat(right.document.lineItems.get(0).taxAmount).isEqualByComparingTo(left.document.lineItems.get(0).taxAmount);

        assertThat(right.document.specificInfo.differentialTaxation.deduction)
                .isEqualByComparingTo(left.document.specificInfo.differentialTaxation.deduction);
        assertThat(right.document.specificInfo.differentialTaxation.salesIncludingTax)
                .isEqualByComparingTo(left.document.specificInfo.differentialTaxation.salesIncludingTax);

        assertThat(right.document.documentInfo.qrInfo.version).isEqualTo(left.document.documentInfo.qrInfo.version);
        assertThat(right.document.documentInfo.qrInfo.invoiceTypeCode)
                .isEqualTo(left.document.documentInfo.qrInfo.invoiceTypeCode);
        assertThat(right.document.documentInfo.qrInfo.invoiceNumber)
                .isEqualTo(left.document.documentInfo.qrInfo.invoiceNumber);
        assertThat(right.document.documentInfo.qrInfo.amountIncludingTax)
                .isEqualByComparingTo(left.document.documentInfo.qrInfo.amountIncludingTax);
        assertThat(right.document.documentInfo.qrInfo.issueDate).isEqualTo(left.document.documentInfo.qrInfo.issueDate);
        assertThat(right.document.documentInfo.qrInfo.crc).isEqualTo(left.document.documentInfo.qrInfo.crc);

        assertThat(right.document.parseMetadata.fieldSources.get("documentInfo.qrInfo.version").strategy)
                .isEqualTo(left.document.parseMetadata.fieldSources.get("documentInfo.qrInfo.version").strategy);
        assertThat(right.document.parseMetadata.fieldSources.get("specificInfo.differentialTaxation").strategy)
                .isEqualTo(left.document.parseMetadata.fieldSources.get("specificInfo.differentialTaxation").strategy);

        assertThat(completenessStatus(right, "documentInfo.qrInfo.version"))
                .isEqualTo(completenessStatus(left, "documentInfo.qrInfo.version"));
        assertThat(completenessStatus(right, "documentInfo.qrInfo.crc"))
                .isEqualTo(completenessStatus(left, "documentInfo.qrInfo.crc"));
    }

    private void assertStructuredLayoutParity(ParseResult pdfResult, ParseResult ofdResult, String expectedProfileId,
            String expectedTransactionNumber) {
        assertThat(pdfResult.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(pdfResult.metadata.layoutProfileId).isEqualTo(expectedProfileId);
        assertThat(pdfResult.metadata.extractionMode).isEqualTo("pdf-layout");
        assertThat(pdfResult.metadata.degradedReasons).isEmpty();

        assertThat(ofdResult.metadata.detectedSourceFormat).isEqualTo(SourceFormat.OFD);
        assertThat(ofdResult.metadata.layoutProfileId).isEqualTo(expectedProfileId);
        assertThat(ofdResult.metadata.ofdParseStrategy).isEqualTo("layout");
        assertThat(ofdResult.metadata.extractionMode).isEqualTo("ofd-layout");
        assertThat(ofdResult.metadata.degradedReasons).isEmpty();

        assertThat(ofdResult.document.documentInfo.invoiceNumber).isEqualTo(pdfResult.document.documentInfo.invoiceNumber);
        assertThat(ofdResult.document.documentInfo.title).isEqualTo(pdfResult.document.documentInfo.title);
        assertThat(ofdResult.document.buyer.name).isEqualTo(pdfResult.document.buyer.name);
        assertThat(ofdResult.document.buyer.taxId).isEqualTo(pdfResult.document.buyer.taxId);
        assertThat(ofdResult.document.seller.name).isEqualTo(pdfResult.document.seller.name);
        assertThat(ofdResult.document.seller.taxId).isEqualTo(pdfResult.document.seller.taxId);
        assertThat(ofdResult.document.totals.amountExcludingTax)
                .isEqualByComparingTo(pdfResult.document.totals.amountExcludingTax);
        assertThat(ofdResult.document.totals.taxAmount).isEqualByComparingTo(pdfResult.document.totals.taxAmount);
        assertThat(ofdResult.document.totals.amountIncludingTaxUpper)
                .isEqualTo(pdfResult.document.totals.amountIncludingTaxUpper);
        assertThat(ofdResult.document.totals.amountIncludingTax)
                .isEqualByComparingTo(pdfResult.document.totals.amountIncludingTax);
        assertThat(ofdResult.document.lineItems).hasSize(pdfResult.document.lineItems.size());
        assertThat(ofdResult.document.lineItems.get(0).name).isEqualTo(pdfResult.document.lineItems.get(0).name);
        assertThat(ofdResult.document.lineItems.get(0).amount)
                .isEqualByComparingTo(pdfResult.document.lineItems.get(0).amount);
        assertThat(ofdResult.document.lineItems.get(0).taxAmount)
                .isEqualByComparingTo(pdfResult.document.lineItems.get(0).taxAmount);
        assertThat(ofdResult.document.remarks.payee).isEqualTo(pdfResult.document.remarks.payee);
        assertThat(ofdResult.document.remarks.reviewer).isEqualTo(pdfResult.document.remarks.reviewer);
        assertThat(ofdResult.document.remarks.drawer).isEqualTo(pdfResult.document.remarks.drawer);
        assertThat(ofdResult.document.remarks.paymentChannel).isEqualTo(pdfResult.document.remarks.paymentChannel);
        assertThat(ofdResult.document.remarks.transactionNumber).isEqualTo(pdfResult.document.remarks.transactionNumber);
        assertThat(pdfResult.document.remarks.transactionNumber).isEqualTo(expectedTransactionNumber);

        assertThat(pdfResult.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("lineItems").strategy).isEqualTo("layout-table");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("lineItems").strategy).isEqualTo("layout-table");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("remarks.payee").strategy)
                .isEqualTo("remark-section");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("remarks.payee").strategy)
                .isEqualTo("remark-section");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("remarks.reviewer").strategy)
                .isEqualTo("remark-section");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("remarks.reviewer").strategy)
                .isEqualTo("remark-section");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("remarks.paymentChannel").strategy)
                .isEqualTo("remark-section");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("remarks.paymentChannel").strategy)
                .isEqualTo("remark-section");
    }

    private void assertCommonStandardStructuredLayoutParity(ParseResult pdfResult, ParseResult ofdResult,
            String expectedProfileId) {
        assertThat(pdfResult.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(pdfResult.metadata.layoutProfileId).isEqualTo(expectedProfileId);
        assertThat(pdfResult.metadata.extractionMode).isEqualTo("pdf-layout");
        assertThat(pdfResult.metadata.degradedReasons).isEmpty();

        assertThat(ofdResult.metadata.detectedSourceFormat).isEqualTo(SourceFormat.OFD);
        assertThat(ofdResult.metadata.layoutProfileId).isEqualTo(expectedProfileId);
        assertThat(ofdResult.metadata.ofdParseStrategy).isEqualTo("layout");
        assertThat(ofdResult.metadata.extractionMode).isEqualTo("ofd-layout");
        assertThat(ofdResult.metadata.degradedReasons).isEmpty();

        assertThat(ofdResult.document.documentInfo.title).isEqualTo(pdfResult.document.documentInfo.title);
        assertThat(ofdResult.document.documentInfo.invoiceNumber).isEqualTo(pdfResult.document.documentInfo.invoiceNumber);
        assertThat(ofdResult.document.documentInfo.issueDate).isEqualTo(pdfResult.document.documentInfo.issueDate);
        assertThat(ofdResult.document.documentInfo.invoiceTypeName).isEqualTo(pdfResult.document.documentInfo.invoiceTypeName);
        if (pdfResult.document.documentInfo.label != null) {
            assertThat(ofdResult.document.documentInfo.label).isEqualTo(pdfResult.document.documentInfo.label);
        }
        assertThat(ofdResult.document.buyer.name).isEqualTo(pdfResult.document.buyer.name);
        assertThat(ofdResult.document.buyer.taxId).isEqualTo(pdfResult.document.buyer.taxId);
        assertThat(ofdResult.document.seller.name).isEqualTo(pdfResult.document.seller.name);
        assertThat(ofdResult.document.seller.taxId).isEqualTo(pdfResult.document.seller.taxId);
        assertThat(ofdResult.document.totals.amountExcludingTax)
                .isEqualByComparingTo(pdfResult.document.totals.amountExcludingTax);
        assertThat(ofdResult.document.totals.taxAmount).isEqualByComparingTo(pdfResult.document.totals.taxAmount);
        assertThat(ofdResult.document.totals.amountIncludingTaxUpper)
                .isEqualTo(pdfResult.document.totals.amountIncludingTaxUpper);
        assertThat(ofdResult.document.totals.amountIncludingTax)
                .isEqualByComparingTo(pdfResult.document.totals.amountIncludingTax);
        assertThat(ofdResult.document.remarks.drawer).isEqualTo(pdfResult.document.remarks.drawer);

        assertThat(ofdResult.document.lineItems).hasSize(pdfResult.document.lineItems.size());
        assertThat(ofdResult.document.lineItems.get(0).name).isEqualTo(pdfResult.document.lineItems.get(0).name);
        assertThat(ofdResult.document.lineItems.get(0).amount)
                .isEqualByComparingTo(pdfResult.document.lineItems.get(0).amount);
        assertThat(ofdResult.document.lineItems.get(0).taxAmount)
                .isEqualByComparingTo(pdfResult.document.lineItems.get(0).taxAmount);

        for (String fieldKey : java.util.List.of(
                "documentInfo.title",
                "documentInfo.invoiceNumber",
                "documentInfo.issueDate",
                "buyer.name",
                "buyer.taxId",
                "seller.name",
                "seller.taxId",
                "totals.amountExcludingTax",
                "totals.taxAmount",
                "totals.amountIncludingTaxUpper",
                "totals.amountIncludingTax",
                "remarks.drawer")) {
            assertThat(pdfResult.document.parseMetadata.fieldSources.get(fieldKey).strategy).isEqualTo("layout-anchor");
            assertThat(ofdResult.document.parseMetadata.fieldSources.get(fieldKey).strategy).isEqualTo("layout-anchor");
        }
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("lineItems").strategy).isEqualTo("layout-table");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("lineItems").strategy).isEqualTo("layout-table");
    }

    private SimpleStructuredLayoutFixture standardFixture(String profileId, String fileStem, String lineItemName) {
        SimpleStructuredLayoutFixture fixture = new SimpleStructuredLayoutFixture();
        fixture.profileId = profileId;
        fixture.fileStem = fileStem;
        fixture.lineItemName = lineItemName;
        return fixture;
    }

    private SpecAssetModels.AnchorDefinition findAnchorBySuffix(SpecAssetModels.PdfLayoutProfileDefinition profile,
            String... suffixes) {
        SpecAssetModels.AnchorDefinition anchor = findOptionalAnchorBySuffix(profile, suffixes);
        if (anchor == null) {
            throw new IllegalArgumentException("No anchor found for suffixes " + java.util.Arrays.toString(suffixes)
                    + " in profile " + profile.id);
        }
        return anchor;
    }

    private SpecAssetModels.AnchorDefinition findOptionalAnchorBySuffix(SpecAssetModels.PdfLayoutProfileDefinition profile,
            String... suffixes) {
        return profile.anchors.stream()
                .filter(anchor -> java.util.Arrays.stream(suffixes).anyMatch(anchor.id::endsWith))
                .findFirst()
                .orElse(null);
    }

    private void assertTollStructuredLayoutParity(ParseResult pdfResult, ParseResult ofdResult) {
        assertThat(pdfResult.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(pdfResult.metadata.layoutProfileId).isEqualTo("digital-toll");
        assertThat(pdfResult.metadata.extractionMode).isEqualTo("pdf-layout");
        assertThat(pdfResult.metadata.degradedReasons).isEmpty();

        assertThat(ofdResult.metadata.detectedSourceFormat).isEqualTo(SourceFormat.OFD);
        assertThat(ofdResult.metadata.layoutProfileId).isEqualTo("digital-toll");
        assertThat(ofdResult.metadata.ofdParseStrategy).isEqualTo("layout");
        assertThat(ofdResult.metadata.extractionMode).isEqualTo("ofd-layout");
        assertThat(ofdResult.metadata.degradedReasons).isEmpty();

        assertThat(ofdResult.document.documentInfo.invoiceNumber).isEqualTo(pdfResult.document.documentInfo.invoiceNumber);
        assertThat(ofdResult.document.documentInfo.title).isEqualTo(pdfResult.document.documentInfo.title);
        assertThat(ofdResult.document.documentInfo.label).isEqualTo(pdfResult.document.documentInfo.label);
        assertThat(ofdResult.document.documentInfo.issueDate).isEqualTo(pdfResult.document.documentInfo.issueDate);
        assertThat(ofdResult.document.buyer.name).isEqualTo(pdfResult.document.buyer.name);
        assertThat(ofdResult.document.buyer.taxId).isEqualTo(pdfResult.document.buyer.taxId);
        assertThat(ofdResult.document.seller.name).isEqualTo(pdfResult.document.seller.name);
        assertThat(ofdResult.document.seller.taxId).isEqualTo(pdfResult.document.seller.taxId);
        assertThat(ofdResult.document.totals.amountExcludingTax)
                .isEqualByComparingTo(pdfResult.document.totals.amountExcludingTax);
        assertThat(ofdResult.document.totals.taxAmount).isEqualByComparingTo(pdfResult.document.totals.taxAmount);
        assertThat(ofdResult.document.totals.amountIncludingTaxUpper)
                .isEqualTo(pdfResult.document.totals.amountIncludingTaxUpper);
        assertThat(ofdResult.document.totals.amountIncludingTax)
                .isEqualByComparingTo(pdfResult.document.totals.amountIncludingTax);
        assertThat(ofdResult.document.remarks.drawer).isEqualTo(pdfResult.document.remarks.drawer);

        assertThat(ofdResult.document.lineItems).hasSize(pdfResult.document.lineItems.size());
        assertThat(ofdResult.document.lineItems.get(0).name).isEqualTo(pdfResult.document.lineItems.get(0).name);
        assertThat(ofdResult.document.lineItems.get(0).plateNumber)
                .isEqualTo(pdfResult.document.lineItems.get(0).plateNumber);
        assertThat(ofdResult.document.lineItems.get(0).vehicleType)
                .isEqualTo(pdfResult.document.lineItems.get(0).vehicleType);
        assertThat(ofdResult.document.lineItems.get(0).travelDateStart)
                .isEqualTo(pdfResult.document.lineItems.get(0).travelDateStart);
        assertThat(ofdResult.document.lineItems.get(0).travelDateEnd)
                .isEqualTo(pdfResult.document.lineItems.get(0).travelDateEnd);
        assertThat(ofdResult.document.lineItems.get(0).amount)
                .isEqualByComparingTo(pdfResult.document.lineItems.get(0).amount);
        assertThat(ofdResult.document.lineItems.get(0).taxAmount)
                .isEqualByComparingTo(pdfResult.document.lineItems.get(0).taxAmount);

        assertThat(pdfResult.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("documentInfo.issueDate").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("documentInfo.issueDate").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("buyer.name").strategy).isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("buyer.name").strategy).isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("buyer.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("buyer.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("seller.name").strategy).isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("seller.name").strategy).isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("seller.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("seller.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("totals.amountExcludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("totals.amountExcludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("totals.taxAmount").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("totals.taxAmount").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("totals.amountIncludingTaxUpper").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("totals.amountIncludingTaxUpper").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("totals.amountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("totals.amountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("remarks.drawer").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("remarks.drawer").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("lineItems").strategy).isEqualTo("layout-table");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("lineItems").strategy).isEqualTo("layout-table");
    }

    private void assertConstructionServiceStructuredLayoutParity(ParseResult pdfResult, ParseResult ofdResult) {
        assertThat(pdfResult.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(pdfResult.metadata.layoutProfileId).isEqualTo("digital-construction-service");
        assertThat(pdfResult.metadata.extractionMode).isEqualTo("pdf-layout");
        assertThat(pdfResult.metadata.degradedReasons).isEmpty();

        assertThat(ofdResult.metadata.detectedSourceFormat).isEqualTo(SourceFormat.OFD);
        assertThat(ofdResult.metadata.layoutProfileId).isEqualTo("digital-construction-service");
        assertThat(ofdResult.metadata.ofdParseStrategy).isEqualTo("layout");
        assertThat(ofdResult.metadata.extractionMode).isEqualTo("ofd-layout");
        assertThat(ofdResult.metadata.degradedReasons).isEmpty();

        assertThat(ofdResult.document.documentInfo.invoiceNumber).isEqualTo(pdfResult.document.documentInfo.invoiceNumber);
        assertThat(ofdResult.document.documentInfo.title).isEqualTo(pdfResult.document.documentInfo.title);
        assertThat(ofdResult.document.documentInfo.label).isEqualTo(pdfResult.document.documentInfo.label);
        assertThat(ofdResult.document.buyer.name).isEqualTo(pdfResult.document.buyer.name);
        assertThat(ofdResult.document.buyer.taxId).isEqualTo(pdfResult.document.buyer.taxId);
        assertThat(ofdResult.document.seller.name).isEqualTo(pdfResult.document.seller.name);
        assertThat(ofdResult.document.seller.taxId).isEqualTo(pdfResult.document.seller.taxId);
        assertThat(ofdResult.document.totals.amountExcludingTax)
                .isEqualByComparingTo(pdfResult.document.totals.amountExcludingTax);
        assertThat(ofdResult.document.totals.taxAmount).isEqualByComparingTo(pdfResult.document.totals.taxAmount);
        assertThat(ofdResult.document.totals.amountIncludingTax)
                .isEqualByComparingTo(pdfResult.document.totals.amountIncludingTax);

        assertThat(ofdResult.document.lineItems).hasSize(pdfResult.document.lineItems.size());
        assertThat(ofdResult.document.lineItems.get(0).name).isEqualTo(pdfResult.document.lineItems.get(0).name);
        assertThat(ofdResult.document.lineItems.get(0).amount)
                .isEqualByComparingTo(pdfResult.document.lineItems.get(0).amount);
        assertThat(ofdResult.document.lineItems.get(0).taxAmount)
                .isEqualByComparingTo(pdfResult.document.lineItems.get(0).taxAmount);

        assertThat(ofdResult.document.specificInfo.constructionServices.occurredSite)
                .isEqualTo(pdfResult.document.specificInfo.constructionServices.occurredSite);
        assertThat(ofdResult.document.specificInfo.constructionServices.itemName)
                .isEqualTo(pdfResult.document.specificInfo.constructionServices.itemName);
        assertThat(ofdResult.document.specificInfo.constructionServices.landValueAddedTaxProjectNumber)
                .isEqualTo(pdfResult.document.specificInfo.constructionServices.landValueAddedTaxProjectNumber);
        assertThat(ofdResult.document.specificInfo.constructionServices.crossRegionIdentifier)
                .isEqualTo(pdfResult.document.specificInfo.constructionServices.crossRegionIdentifier);
        assertThat(ofdResult.document.specificInfo.constructionServices.details)
                .hasSize(pdfResult.document.specificInfo.constructionServices.details.size());
        assertThat(ofdResult.document.specificInfo.constructionServices.details.get(0).name)
                .isEqualTo(pdfResult.document.specificInfo.constructionServices.details.get(0).name);
        assertThat(ofdResult.document.specificInfo.constructionServices.details.get(0).occurredSite)
                .isEqualTo(pdfResult.document.specificInfo.constructionServices.details.get(0).occurredSite);
        assertThat(ofdResult.document.specificInfo.constructionServices.details.get(0).itemName)
                .isEqualTo(pdfResult.document.specificInfo.constructionServices.details.get(0).itemName);
        assertThat(ofdResult.document.specificInfo.constructionServices.details.get(0).amount)
                .isEqualByComparingTo(pdfResult.document.specificInfo.constructionServices.details.get(0).amount);

        assertThat(pdfResult.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("documentInfo.issueDate").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("documentInfo.issueDate").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("buyer.name").strategy).isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("buyer.name").strategy).isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("buyer.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("buyer.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("seller.name").strategy).isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("seller.name").strategy).isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("seller.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("seller.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("totals.amountExcludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("totals.amountExcludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("totals.taxAmount").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("totals.taxAmount").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("totals.amountIncludingTaxUpper").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("totals.amountIncludingTaxUpper").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("totals.amountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("totals.amountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("remarks.drawer").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("remarks.drawer").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("lineItems").strategy).isEqualTo("layout-table");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("lineItems").strategy).isEqualTo("layout-table");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("specificInfo.constructionServices.details").strategy)
                .isEqualTo("layout-table");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("specificInfo.constructionServices.details").strategy)
                .isEqualTo("layout-table");
    }

    private void assertRealEstateLeaseStructuredLayoutParity(ParseResult pdfResult, ParseResult ofdResult) {
        assertThat(pdfResult.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(pdfResult.metadata.layoutProfileId).isEqualTo("digital-real-estate-lease");
        assertThat(pdfResult.metadata.extractionMode).isEqualTo("pdf-layout");
        assertThat(pdfResult.metadata.degradedReasons).isEmpty();

        assertThat(ofdResult.metadata.detectedSourceFormat).isEqualTo(SourceFormat.OFD);
        assertThat(ofdResult.metadata.layoutProfileId).isEqualTo("digital-real-estate-lease");
        assertThat(ofdResult.metadata.ofdParseStrategy).isEqualTo("layout");
        assertThat(ofdResult.metadata.extractionMode).isEqualTo("ofd-layout");
        assertThat(ofdResult.metadata.degradedReasons).isEmpty();

        assertThat(ofdResult.document.documentInfo.invoiceNumber).isEqualTo(pdfResult.document.documentInfo.invoiceNumber);
        assertThat(ofdResult.document.documentInfo.title).isEqualTo(pdfResult.document.documentInfo.title);
        assertThat(ofdResult.document.documentInfo.label).isEqualTo(pdfResult.document.documentInfo.label);
        assertThat(ofdResult.document.documentInfo.issueDate).isEqualTo(pdfResult.document.documentInfo.issueDate);
        assertThat(ofdResult.document.buyer.name).isEqualTo(pdfResult.document.buyer.name);
        assertThat(ofdResult.document.buyer.taxId).isEqualTo(pdfResult.document.buyer.taxId);
        assertThat(ofdResult.document.seller.name).isEqualTo(pdfResult.document.seller.name);
        assertThat(ofdResult.document.seller.taxId).isEqualTo(pdfResult.document.seller.taxId);
        assertThat(ofdResult.document.totals.amountExcludingTax)
                .isEqualByComparingTo(pdfResult.document.totals.amountExcludingTax);
        assertThat(ofdResult.document.totals.taxAmount).isEqualByComparingTo(pdfResult.document.totals.taxAmount);
        assertThat(ofdResult.document.totals.amountIncludingTaxUpper)
                .isEqualTo(pdfResult.document.totals.amountIncludingTaxUpper);
        assertThat(ofdResult.document.totals.amountIncludingTax)
                .isEqualByComparingTo(pdfResult.document.totals.amountIncludingTax);
        assertThat(ofdResult.document.remarks.drawer).isEqualTo(pdfResult.document.remarks.drawer);

        assertThat(ofdResult.document.specificInfo.realEstateLease.realEstateAddress)
                .isEqualTo(pdfResult.document.specificInfo.realEstateLease.realEstateAddress);
        assertThat(ofdResult.document.specificInfo.realEstateLease.leaseTermBeginsAndEnds)
                .isEqualTo(pdfResult.document.specificInfo.realEstateLease.leaseTermBeginsAndEnds);
        assertThat(ofdResult.document.specificInfo.realEstateLease.crossRegionIdentifier)
                .isEqualTo(pdfResult.document.specificInfo.realEstateLease.crossRegionIdentifier);
        assertThat(ofdResult.document.specificInfo.realEstateLease.realEstateWarrantNumber)
                .isEqualTo(pdfResult.document.specificInfo.realEstateLease.realEstateWarrantNumber);
        assertThat(ofdResult.document.specificInfo.realEstateLease.plateNumber)
                .isEqualTo(pdfResult.document.specificInfo.realEstateLease.plateNumber);

        assertThat(ofdResult.document.lineItems).hasSize(pdfResult.document.lineItems.size());
        assertThat(ofdResult.document.lineItems.get(0).name).isEqualTo(pdfResult.document.lineItems.get(0).name);
        assertThat(ofdResult.document.lineItems.get(0).amount)
                .isEqualByComparingTo(pdfResult.document.lineItems.get(0).amount);
        assertThat(ofdResult.document.lineItems.get(0).taxAmount)
                .isEqualByComparingTo(pdfResult.document.lineItems.get(0).taxAmount);

        assertThat(pdfResult.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("documentInfo.issueDate").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("documentInfo.issueDate").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("buyer.name").strategy).isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("buyer.name").strategy).isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("buyer.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("buyer.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("seller.name").strategy).isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("seller.name").strategy).isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("seller.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("seller.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("totals.amountExcludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("totals.amountExcludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("totals.taxAmount").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("totals.taxAmount").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("totals.amountIncludingTaxUpper").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("totals.amountIncludingTaxUpper").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("totals.amountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("totals.amountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("remarks.drawer").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("remarks.drawer").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("specificInfo.realEstateLease.realEstateAddress").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("specificInfo.realEstateLease.realEstateAddress").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("specificInfo.realEstateLease.leaseTermBeginsAndEnds").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("specificInfo.realEstateLease.leaseTermBeginsAndEnds").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("specificInfo.realEstateLease.crossRegionIdentifier").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("specificInfo.realEstateLease.crossRegionIdentifier").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("specificInfo.realEstateLease.realEstateWarrantNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("specificInfo.realEstateLease.realEstateWarrantNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("specificInfo.realEstateLease.plateNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("specificInfo.realEstateLease.plateNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("lineItems").strategy).isEqualTo("layout-table");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("lineItems").strategy).isEqualTo("layout-table");
    }

    private void assertRealEstateSaleStructuredLayoutParity(ParseResult pdfResult, ParseResult ofdResult) {
        assertThat(pdfResult.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(pdfResult.metadata.layoutProfileId).isEqualTo("digital-real-estate-sale");
        assertThat(pdfResult.metadata.extractionMode).isEqualTo("pdf-layout");
        assertThat(pdfResult.metadata.degradedReasons).isEmpty();

        assertThat(ofdResult.metadata.detectedSourceFormat).isEqualTo(SourceFormat.OFD);
        assertThat(ofdResult.metadata.layoutProfileId).isEqualTo("digital-real-estate-sale");
        assertThat(ofdResult.metadata.ofdParseStrategy).isEqualTo("layout");
        assertThat(ofdResult.metadata.extractionMode).isEqualTo("ofd-layout");
        assertThat(ofdResult.metadata.degradedReasons).isEmpty();

        assertThat(ofdResult.document.documentInfo.invoiceNumber).isEqualTo(pdfResult.document.documentInfo.invoiceNumber);
        assertThat(ofdResult.document.documentInfo.title).isEqualTo(pdfResult.document.documentInfo.title);
        assertThat(ofdResult.document.documentInfo.label).isEqualTo(pdfResult.document.documentInfo.label);
        assertThat(ofdResult.document.documentInfo.issueDate).isEqualTo(pdfResult.document.documentInfo.issueDate);
        assertThat(ofdResult.document.buyer.name).isEqualTo(pdfResult.document.buyer.name);
        assertThat(ofdResult.document.buyer.taxId).isEqualTo(pdfResult.document.buyer.taxId);
        assertThat(ofdResult.document.seller.name).isEqualTo(pdfResult.document.seller.name);
        assertThat(ofdResult.document.seller.taxId).isEqualTo(pdfResult.document.seller.taxId);
        assertThat(ofdResult.document.totals.amountExcludingTax)
                .isEqualByComparingTo(pdfResult.document.totals.amountExcludingTax);
        assertThat(ofdResult.document.totals.taxAmount).isEqualByComparingTo(pdfResult.document.totals.taxAmount);
        assertThat(ofdResult.document.totals.amountIncludingTaxUpper)
                .isEqualTo(pdfResult.document.totals.amountIncludingTaxUpper);
        assertThat(ofdResult.document.totals.amountIncludingTax)
                .isEqualByComparingTo(pdfResult.document.totals.amountIncludingTax);
        assertThat(ofdResult.document.remarks.drawer).isEqualTo(pdfResult.document.remarks.drawer);

        assertThat(ofdResult.document.specificInfo.realEstateSales.realEstateUnitNumber)
                .isEqualTo(pdfResult.document.specificInfo.realEstateSales.realEstateUnitNumber);
        assertThat(ofdResult.document.specificInfo.realEstateSales.realEstateAddress)
                .isEqualTo(pdfResult.document.specificInfo.realEstateSales.realEstateAddress);
        assertThat(ofdResult.document.specificInfo.realEstateSales.landValueAddedTaxProjectNumber)
                .isEqualTo(pdfResult.document.specificInfo.realEstateSales.landValueAddedTaxProjectNumber);
        assertThat(ofdResult.document.specificInfo.realEstateSales.crossRegionIdentifier)
                .isEqualTo(pdfResult.document.specificInfo.realEstateSales.crossRegionIdentifier);
        assertThat(ofdResult.document.specificInfo.realEstateSales.approvedTaxPrice)
                .isEqualByComparingTo(pdfResult.document.specificInfo.realEstateSales.approvedTaxPrice);
        assertThat(ofdResult.document.specificInfo.realEstateSales.actualTransactionAmountIncludingTax)
                .isEqualByComparingTo(pdfResult.document.specificInfo.realEstateSales.actualTransactionAmountIncludingTax);
        assertThat(ofdResult.document.specificInfo.realEstateSales.realEstateWarrantNumber)
                .isEqualTo(pdfResult.document.specificInfo.realEstateSales.realEstateWarrantNumber);

        assertThat(ofdResult.document.lineItems).hasSize(pdfResult.document.lineItems.size());
        assertThat(ofdResult.document.lineItems.get(0).name).isEqualTo(pdfResult.document.lineItems.get(0).name);
        assertThat(ofdResult.document.lineItems.get(0).amount)
                .isEqualByComparingTo(pdfResult.document.lineItems.get(0).amount);
        assertThat(ofdResult.document.lineItems.get(0).taxAmount)
                .isEqualByComparingTo(pdfResult.document.lineItems.get(0).taxAmount);

        assertThat(pdfResult.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("documentInfo.issueDate").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("documentInfo.issueDate").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("buyer.name").strategy).isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("buyer.name").strategy).isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("buyer.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("buyer.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("seller.name").strategy).isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("seller.name").strategy).isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("seller.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("seller.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("totals.amountExcludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("totals.amountExcludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("totals.taxAmount").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("totals.taxAmount").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("totals.amountIncludingTaxUpper").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("totals.amountIncludingTaxUpper").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("totals.amountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("totals.amountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("remarks.drawer").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("remarks.drawer").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("specificInfo.realEstateSales.realEstateUnitNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("specificInfo.realEstateSales.realEstateUnitNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("specificInfo.realEstateSales.realEstateAddress").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("specificInfo.realEstateSales.realEstateAddress").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("specificInfo.realEstateSales.landValueAddedTaxProjectNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("specificInfo.realEstateSales.landValueAddedTaxProjectNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("specificInfo.realEstateSales.crossRegionIdentifier").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("specificInfo.realEstateSales.crossRegionIdentifier").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("specificInfo.realEstateSales.approvedTaxPrice").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("specificInfo.realEstateSales.approvedTaxPrice").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("specificInfo.realEstateSales.actualTransactionAmountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("specificInfo.realEstateSales.actualTransactionAmountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("specificInfo.realEstateSales.realEstateWarrantNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("specificInfo.realEstateSales.realEstateWarrantNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("lineItems").strategy).isEqualTo("layout-table");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("lineItems").strategy).isEqualTo("layout-table");
    }

    private void assertFreightStructuredLayoutParity(ParseResult pdfResult, ParseResult ofdResult) {
        assertThat(pdfResult.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(pdfResult.metadata.layoutProfileId).isEqualTo("digital-freight-transport");
        assertThat(pdfResult.metadata.extractionMode).isEqualTo("pdf-layout");
        assertThat(pdfResult.metadata.degradedReasons).isEmpty();

        assertThat(ofdResult.metadata.detectedSourceFormat).isEqualTo(SourceFormat.OFD);
        assertThat(ofdResult.metadata.layoutProfileId).isEqualTo("digital-freight-transport");
        assertThat(ofdResult.metadata.ofdParseStrategy).isEqualTo("layout");
        assertThat(ofdResult.metadata.extractionMode).isEqualTo("ofd-layout");
        assertThat(ofdResult.metadata.degradedReasons).isEmpty();

        assertThat(ofdResult.document.documentInfo.invoiceNumber).isEqualTo(pdfResult.document.documentInfo.invoiceNumber);
        assertThat(ofdResult.document.documentInfo.title).isEqualTo(pdfResult.document.documentInfo.title);
        assertThat(ofdResult.document.documentInfo.label).isEqualTo(pdfResult.document.documentInfo.label);
        assertThat(ofdResult.document.buyer.name).isEqualTo(pdfResult.document.buyer.name);
        assertThat(ofdResult.document.buyer.taxId).isEqualTo(pdfResult.document.buyer.taxId);
        assertThat(ofdResult.document.seller.name).isEqualTo(pdfResult.document.seller.name);
        assertThat(ofdResult.document.seller.taxId).isEqualTo(pdfResult.document.seller.taxId);
        assertThat(ofdResult.document.totals.amountExcludingTax)
                .isEqualByComparingTo(pdfResult.document.totals.amountExcludingTax);
        assertThat(ofdResult.document.totals.taxAmount).isEqualByComparingTo(pdfResult.document.totals.taxAmount);
        assertThat(ofdResult.document.totals.amountIncludingTax)
                .isEqualByComparingTo(pdfResult.document.totals.amountIncludingTax);

        assertThat(ofdResult.document.lineItems).hasSize(pdfResult.document.lineItems.size());
        assertThat(ofdResult.document.lineItems.get(0).name).isEqualTo(pdfResult.document.lineItems.get(0).name);
        assertThat(ofdResult.document.lineItems.get(0).amount)
                .isEqualByComparingTo(pdfResult.document.lineItems.get(0).amount);
        assertThat(ofdResult.document.lineItems.get(0).taxAmount)
                .isEqualByComparingTo(pdfResult.document.lineItems.get(0).taxAmount);

        assertThat(ofdResult.document.specificInfo.freightServices).hasSize(pdfResult.document.specificInfo.freightServices.size());
        assertThat(ofdResult.document.specificInfo.freightServices.get(0).typeOfTransportationMeans)
                .isEqualTo(pdfResult.document.specificInfo.freightServices.get(0).typeOfTransportationMeans);
        assertThat(ofdResult.document.specificInfo.freightServices.get(0).transportationMeansNo)
                .isEqualTo(pdfResult.document.specificInfo.freightServices.get(0).transportationMeansNo);
        assertThat(ofdResult.document.specificInfo.freightServices.get(0).departure)
                .isEqualTo(pdfResult.document.specificInfo.freightServices.get(0).departure);
        assertThat(ofdResult.document.specificInfo.freightServices.get(0).destination)
                .isEqualTo(pdfResult.document.specificInfo.freightServices.get(0).destination);
        assertThat(ofdResult.document.specificInfo.freightServices.get(0).nameOfGoodsTransported)
                .isEqualTo(pdfResult.document.specificInfo.freightServices.get(0).nameOfGoodsTransported);

        assertThat(pdfResult.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("documentInfo.issueDate").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("documentInfo.issueDate").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("buyer.name").strategy).isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("buyer.name").strategy).isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("buyer.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("buyer.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("seller.name").strategy).isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("seller.name").strategy).isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("seller.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("seller.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("totals.amountExcludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("totals.amountExcludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("totals.taxAmount").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("totals.taxAmount").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("totals.amountIncludingTaxUpper").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("totals.amountIncludingTaxUpper").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("totals.amountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("totals.amountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("remarks.drawer").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("remarks.drawer").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("lineItems").strategy).isEqualTo("layout-table");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("lineItems").strategy).isEqualTo("layout-table");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("specificInfo.freightServices").strategy)
                .isEqualTo("layout-table");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("specificInfo.freightServices").strategy)
                .isEqualTo("layout-table");
    }

    private void assertPassengerStructuredLayoutParity(ParseResult pdfResult, ParseResult ofdResult) {
        assertThat(pdfResult.metadata.detectedSourceFormat).isEqualTo(SourceFormat.PDF);
        assertThat(pdfResult.metadata.layoutProfileId).isEqualTo("digital-passenger-transport");
        assertThat(pdfResult.metadata.extractionMode).isEqualTo("pdf-layout");
        assertThat(pdfResult.metadata.degradedReasons).isEmpty();

        assertThat(ofdResult.metadata.detectedSourceFormat).isEqualTo(SourceFormat.OFD);
        assertThat(ofdResult.metadata.layoutProfileId).isEqualTo("digital-passenger-transport");
        assertThat(ofdResult.metadata.ofdParseStrategy).isEqualTo("layout");
        assertThat(ofdResult.metadata.extractionMode).isEqualTo("ofd-layout");
        assertThat(ofdResult.metadata.degradedReasons).isEmpty();

        assertThat(ofdResult.document.documentInfo.invoiceNumber).isEqualTo(pdfResult.document.documentInfo.invoiceNumber);
        assertThat(ofdResult.document.documentInfo.title).isEqualTo(pdfResult.document.documentInfo.title);
        assertThat(ofdResult.document.documentInfo.label).isEqualTo(pdfResult.document.documentInfo.label);
        assertThat(ofdResult.document.documentInfo.issueDate).isEqualTo(pdfResult.document.documentInfo.issueDate);
        assertThat(ofdResult.document.buyer.name).isEqualTo(pdfResult.document.buyer.name);
        assertThat(ofdResult.document.buyer.taxId).isEqualTo(pdfResult.document.buyer.taxId);
        assertThat(ofdResult.document.seller.name).isEqualTo(pdfResult.document.seller.name);
        assertThat(ofdResult.document.seller.taxId).isEqualTo(pdfResult.document.seller.taxId);
        assertThat(ofdResult.document.totals.amountExcludingTax)
                .isEqualByComparingTo(pdfResult.document.totals.amountExcludingTax);
        assertThat(ofdResult.document.totals.taxAmount).isEqualByComparingTo(pdfResult.document.totals.taxAmount);
        assertThat(ofdResult.document.totals.amountIncludingTaxUpper)
                .isEqualTo(pdfResult.document.totals.amountIncludingTaxUpper);
        assertThat(ofdResult.document.totals.amountIncludingTax)
                .isEqualByComparingTo(pdfResult.document.totals.amountIncludingTax);
        assertThat(ofdResult.document.remarks.drawer).isEqualTo(pdfResult.document.remarks.drawer);

        assertThat(ofdResult.document.lineItems).hasSize(pdfResult.document.lineItems.size());
        assertThat(ofdResult.document.lineItems.get(0).name).isEqualTo(pdfResult.document.lineItems.get(0).name);
        assertThat(ofdResult.document.lineItems.get(0).amount)
                .isEqualByComparingTo(pdfResult.document.lineItems.get(0).amount);
        assertThat(ofdResult.document.lineItems.get(0).taxAmount)
                .isEqualByComparingTo(pdfResult.document.lineItems.get(0).taxAmount);

        assertThat(ofdResult.document.specificInfo.passengerTransportations)
                .hasSize(pdfResult.document.specificInfo.passengerTransportations.size());
        assertThat(ofdResult.document.specificInfo.passengerTransportations.get(0).traveler)
                .isEqualTo(pdfResult.document.specificInfo.passengerTransportations.get(0).traveler);
        assertThat(ofdResult.document.specificInfo.passengerTransportations.get(0).validIdNumber)
                .isEqualTo(pdfResult.document.specificInfo.passengerTransportations.get(0).validIdNumber);
        assertThat(ofdResult.document.specificInfo.passengerTransportations.get(0).travelDate)
                .isEqualTo(pdfResult.document.specificInfo.passengerTransportations.get(0).travelDate);
        assertThat(ofdResult.document.specificInfo.passengerTransportations.get(0).departure)
                .isEqualTo(pdfResult.document.specificInfo.passengerTransportations.get(0).departure);
        assertThat(ofdResult.document.specificInfo.passengerTransportations.get(0).destination)
                .isEqualTo(pdfResult.document.specificInfo.passengerTransportations.get(0).destination);
        assertThat(ofdResult.document.specificInfo.passengerTransportations.get(0).grade)
                .isEqualTo(pdfResult.document.specificInfo.passengerTransportations.get(0).grade);
        assertThat(ofdResult.document.specificInfo.passengerTransportations.get(0).vehicleType)
                .isEqualTo(pdfResult.document.specificInfo.passengerTransportations.get(0).vehicleType);

        assertThat(pdfResult.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("documentInfo.title").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("documentInfo.invoiceNumber").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("documentInfo.issueDate").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("documentInfo.issueDate").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("buyer.name").strategy).isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("buyer.name").strategy).isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("buyer.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("buyer.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("seller.name").strategy).isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("seller.name").strategy).isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("seller.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("seller.taxId").strategy).isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("totals.amountExcludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("totals.amountExcludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("totals.taxAmount").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("totals.taxAmount").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("totals.amountIncludingTaxUpper").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("totals.amountIncludingTaxUpper").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("totals.amountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("totals.amountIncludingTax").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("remarks.drawer").strategy)
                .isEqualTo("layout-anchor");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("remarks.drawer").strategy)
                .isEqualTo("layout-anchor");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("lineItems").strategy).isEqualTo("layout-table");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("lineItems").strategy).isEqualTo("layout-table");
        assertThat(pdfResult.document.parseMetadata.fieldSources.get("specificInfo.passengerTransportations").strategy)
                .isEqualTo("layout-table");
        assertThat(ofdResult.document.parseMetadata.fieldSources.get("specificInfo.passengerTransportations").strategy)
                .isEqualTo("layout-table");
    }

    private void assertFreightServiceSpecificInfo(ParseResult result) {
        assertThat(result.document.specificInfo.freightServices).hasSize(2);
        assertThat(result.document.specificInfo.freightServices.get(0).typeOfTransportationMeans).isEqualTo("汽车");
        assertThat(result.document.specificInfo.freightServices.get(0).transportationMeansNo).isEqualTo("粤B12345");
        assertThat(result.document.specificInfo.freightServices.get(1).typeOfTransportationMeans).isEqualTo("轮船");
        assertThat(result.document.specificInfo.freightServices.get(1).transportationMeansNo).isEqualTo("船A-001");
        assertThat(result.document.parseMetadata.fieldSources).containsKey("specificInfo.freightServices");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.freightServices").strategy).isEqualTo("xml-subtree");
        assertThat(completenessStatus(result, "specificInfo.freightServices")).isEqualTo("PRESENT");
    }

    private void assertDifferentialTaxationSpecificInfo(ParseResult result) {
        assertThat(result.document.specificInfo.differentialTaxation.deduction).isEqualByComparingTo("10.00");
        assertThat(result.document.specificInfo.differentialTaxation.salesIncludingTax).isEqualByComparingTo("113.00");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "specificInfo.differentialTaxation",
                        "specificInfo.differentialTaxation.deduction",
                        "specificInfo.differentialTaxation.salesIncludingTax");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.differentialTaxation").strategy)
                .isEqualTo("xml-subtree");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.differentialTaxation.deduction").strategy)
                .isEqualTo("xml-subtree");
        assertThat(completenessStatus(result, "specificInfo.differentialTaxation.deduction")).isEqualTo("PRESENT");
        assertThat(completenessStatus(result, "specificInfo.differentialTaxation.salesIncludingTax")).isEqualTo("PRESENT");
    }

    private void assertRedEInvoiceSpecificInfo(ParseResult result) {
        assertThat(result.document.specificInfo.redEInvoice.originalInvoiceCode).isEqualTo("23442000000000130159");
        assertThat(result.document.specificInfo.redEInvoice.creditNoteNumber).isEqualTo("CN202411270001");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "specificInfo.redEInvoice",
                        "specificInfo.redEInvoice.originalInvoiceCode",
                        "specificInfo.redEInvoice.creditNoteNumber");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.redEInvoice").strategy)
                .isEqualTo("xml-subtree");
        assertThat(completenessStatus(result, "specificInfo.redEInvoice.originalInvoiceCode")).isEqualTo("PRESENT");
        assertThat(completenessStatus(result, "specificInfo.redEInvoice.creditNoteNumber")).isEqualTo("PRESENT");
    }

    private void assertRealEstateLeaseSpecificInfo(ParseResult result) {
        assertThat(result.document.specificInfo.realEstateLease.realEstateWarrantNumber).isEqualTo("LEASE-WARRANT-001");
        assertThat(result.document.specificInfo.realEstateLease.realEstateAddress).isEqualTo("Room 1201, Lease Tower");
        assertThat(result.document.specificInfo.realEstateLease.leaseTermBeginsAndEnds).isEqualTo("2024-01-01 2024-12-31");
        assertThat(result.document.specificInfo.realEstateLease.crossRegionIdentifier).isEqualTo("Y");
        assertThat(result.document.specificInfo.realEstateLease.plateNumber).isEqualTo("粤B12345");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "specificInfo.realEstateLease",
                        "specificInfo.realEstateLease.realEstateWarrantNumber",
                        "specificInfo.realEstateLease.realEstateAddress",
                        "specificInfo.realEstateLease.leaseTermBeginsAndEnds",
                        "specificInfo.realEstateLease.crossRegionIdentifier",
                        "specificInfo.realEstateLease.plateNumber");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.realEstateLease").strategy)
                .isEqualTo("xml-subtree");
        assertThat(completenessStatus(result, "specificInfo.realEstateLease.realEstateWarrantNumber")).isEqualTo("PRESENT");
        assertThat(completenessStatus(result, "specificInfo.realEstateLease.plateNumber")).isEqualTo("PRESENT");
    }

    private void assertPassengerTransportationSpecificInfo(ParseResult result) {
        assertThat(result.document.specificInfo.passengerTransportations).hasSize(2);
        assertThat(result.document.specificInfo.passengerTransportations.get(0).traveler).isEqualTo("TRAVELER-A");
        assertThat(result.document.specificInfo.passengerTransportations.get(0).vehicleType).isEqualTo("AIR");
        assertThat(result.document.specificInfo.passengerTransportations.get(0).validIdNumber).isEqualTo("ID-A");
        assertThat(result.document.specificInfo.passengerTransportations.get(1).traveler).isEqualTo("TRAVELER-B");
        assertThat(result.document.specificInfo.passengerTransportations.get(1).destination).isEqualTo("SHA");
        assertThat(result.document.parseMetadata.fieldSources).containsKey("specificInfo.passengerTransportations");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.passengerTransportations").strategy)
                .isEqualTo("xml-subtree");
        assertThat(completenessStatus(result, "specificInfo.passengerTransportations")).isEqualTo("PRESENT");
    }

    private void assertVehicleAndVesselUseTaxSpecificInfo(ParseResult result) {
        assertThat(result.document.specificInfo.taxationOfVehicleAndVesselUseTax.policyNo).isEqualTo("POLICY-001");
        assertThat(result.document.specificInfo.taxationOfVehicleAndVesselUseTax.classNo).isEqualTo("CLASS-001");
        assertThat(result.document.specificInfo.taxationOfVehicleAndVesselUseTax.taxPeriod).isEqualTo("202401-202412");
        assertThat(result.document.specificInfo.taxationOfVehicleAndVesselUseTax.amount).isEqualByComparingTo("100.00");
        assertThat(result.document.specificInfo.taxationOfVehicleAndVesselUseTax.lateFeeAmount).isEqualByComparingTo("5.00");
        assertThat(result.document.specificInfo.taxationOfVehicleAndVesselUseTax.totalAmount).isEqualByComparingTo("105.00");
        assertThat(result.document.specificInfo.taxationOfVehicleAndVesselUseTax.frameNumber).isEqualTo("FRAME-001");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "specificInfo.taxationOfVehicleAndVesselUseTax",
                        "specificInfo.taxationOfVehicleAndVesselUseTax.policyNo",
                        "specificInfo.taxationOfVehicleAndVesselUseTax.classNo",
                        "specificInfo.taxationOfVehicleAndVesselUseTax.taxPeriod",
                        "specificInfo.taxationOfVehicleAndVesselUseTax.amount",
                        "specificInfo.taxationOfVehicleAndVesselUseTax.lateFeeAmount",
                        "specificInfo.taxationOfVehicleAndVesselUseTax.totalAmount",
                        "specificInfo.taxationOfVehicleAndVesselUseTax.frameNumber");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.taxationOfVehicleAndVesselUseTax").strategy)
                .isEqualTo("xml-subtree");
        assertThat(completenessStatus(result, "specificInfo.taxationOfVehicleAndVesselUseTax.totalAmount"))
                .isEqualTo("PRESENT");
    }

    private void assertTractorAndHarvesterSpecificInfo(ParseResult result) {
        assertThat(result.document.specificInfo.tractorAndHarvester.engineCode).isEqualTo("ENGINE-001");
        assertThat(result.document.specificInfo.tractorAndHarvester.chassisCode).isEqualTo("CHASSIS-001");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "specificInfo.tractorAndHarvester",
                        "specificInfo.tractorAndHarvester.engineCode",
                        "specificInfo.tractorAndHarvester.chassisCode");
        assertThat(result.document.parseMetadata.fieldSources.get("specificInfo.tractorAndHarvester").strategy)
                .isEqualTo("xml-subtree");
        assertThat(completenessStatus(result, "specificInfo.tractorAndHarvester.engineCode")).isEqualTo("PRESENT");
        assertThat(completenessStatus(result, "specificInfo.tractorAndHarvester.chassisCode")).isEqualTo("PRESENT");
    }

    private void assertConstructionServiceSpecificInfo(ParseResult result) {
        assertThat(result.document.documentInfo.invoiceTypeCode).isEqualTo("02");
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo("建筑服务发票");
        assertThat(result.document.documentInfo.platformNumber).isEqualTo("PT012");
        assertThat(result.document.specificInfo.constructionServices.occurredSite).isEqualTo("深圳市南山区");
        assertThat(result.document.specificInfo.constructionServices.itemName).isEqualTo("科创园二期装修工程");
        assertThat(result.document.specificInfo.constructionServices.landValueAddedTaxProjectNumber)
                .isEqualTo("LVAT-CS-001");
        assertThat(result.document.specificInfo.constructionServices.crossRegionIdentifier).isEqualTo("N");
        assertThat(result.document.parseMetadata.fieldSources)
                .containsKeys(
                        "specificInfo.constructionServices",
                        "specificInfo.constructionServices.occurredSite",
                        "specificInfo.constructionServices.itemName",
                        "specificInfo.constructionServices.landValueAddedTaxProjectNumber",
                        "specificInfo.constructionServices.crossRegionIdentifier",
                        "documentInfo.platformNumber");
        assertThat(completenessStatus(result, "specificInfo.constructionServices.occurredSite"))
                .isEqualTo("PRESENT");
        assertThat(completenessStatus(result, "specificInfo.constructionServices.itemName"))
                .isEqualTo("PRESENT");
    }

    private String sampleXml() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <EInvoice>
                  <EInvoiceData>
                    <InvoiceNumber>23442000000000130159</InvoiceNumber>
                    <IssueTime>2024-11-26 10:11:12</IssueTime>
                    <InvoiceType>02</InvoiceType>
                    <InvoiceTitle>DIGITAL INVOICE</InvoiceTitle>
                    <BuyerName>BUYER LTD</BuyerName>
                    <BuyerTaxID>91310000BUYER00001</BuyerTaxID>
                    <BuyerFinancialAccount>BUYER BANK 6217000000000000000</BuyerFinancialAccount>
                    <SellerName>SELLER LTD</SellerName>
                    <SellerTaxID>91440000SELLER0001</SellerTaxID>
                    <SellerFinancialAccount>SELLER BANK 6222020202020202</SellerFinancialAccount>
                    <TaxExclusiveTotalAmount>100.00</TaxExclusiveTotalAmount>
                    <TaxTotalAmount>13.00</TaxTotalAmount>
                    <TaxInclusiveTotalAmount>113.00</TaxInclusiveTotalAmount>
                    <PriceTaxTotalAmountUpper>ONE HUNDRED THIRTEEN</PriceTaxTotalAmountUpper>
                    <Remark>Main remark</Remark>
                    <Payee>Payee A</Payee>
                    <Checker>Reviewer A</Checker>
                    <InvoiceClerk>Drawer A</InvoiceClerk>
                    <GoodsInfos>
                      <GoodsInfo>
                        <DetailSerialNumber>1</DetailSerialNumber>
                        <Item>Consulting Service</Item>
                        <Specification>MODEL-A</Specification>
                        <MeasurementDimension>item</MeasurementDimension>
                        <Quantity>1</Quantity>
                        <Price>100.00</Price>
                        <Amount>100.00</Amount>
                        <TaxRate>13%</TaxRate>
                        <TaxAmount>13.00</TaxAmount>
                        <TaxInclusiveAmount>113.00</TaxInclusiveAmount>
                        <TaxClassificationCode>3040300000000000000</TaxClassificationCode>
                        <LineNature>00</LineNature>
                        <PreferentialPolicyFlag>01</PreferentialPolicyFlag>
                      </GoodsInfo>
                    </GoodsInfos>
                    <SpecificInformation>
                      <DifferentialTaxation>
                        <Deduction>0.00</Deduction>
                        <SalesIncludingTax>113.00</SalesIncludingTax>
                      </DifferentialTaxation>
                    </SpecificInformation>
                    <AdditionalInformation>
                      <Remark>Additional remark</Remark>
                      <Additional>
                        <Information>附加要素</Information>
                        <InformationType>EXT</InformationType>
                        <InformationValue>VALUE-001</InformationValue>
                      </Additional>
                      <Transaction>
                        <TransactionRecord>
                          <PaymentChannel>BANK</PaymentChannel>
                          <TransactionNumber>TXN-001</TransactionNumber>
                        </TransactionRecord>
                      </Transaction>
                    </AdditionalInformation>
                    <TaxSupervisionInfo>
                      <InvoiceNumber>23442000000000130159</InvoiceNumber>
                      <IssueTime>2024-11-26</IssueTime>
                      <TaxBureauCode>14400000000</TaxBureauCode>
                      <TaxBureauName>Shenzhen Tax Bureau</TaxBureauName>
                    </TaxSupervisionInfo>
                    <ptbh>PT001</ptbh>
                  </EInvoiceData>
                </EInvoice>
                """;
    }

    private String sampleXmlWithMedicalStructuredLists() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <EInvoice>
                  <EInvoiceData>
                    <InvoiceNumber>23442000000000130164</InvoiceNumber>
                    <IssueTime>2024-11-26 10:11:12</IssueTime>
                    <InvoiceType>02</InvoiceType>
                    <InvoiceTitle>DIGITAL INVOICE</InvoiceTitle>
                    <BuyerName>BUYER LTD</BuyerName>
                    <BuyerTaxID>91310000BUYER00001</BuyerTaxID>
                    <SellerName>SELLER LTD</SellerName>
                    <SellerTaxID>91440000SELLER0001</SellerTaxID>
                    <TaxExclusiveTotalAmount>100.00</TaxExclusiveTotalAmount>
                    <TaxTotalAmount>13.00</TaxTotalAmount>
                    <TaxInclusiveTotalAmount>113.00</TaxInclusiveTotalAmount>
                    <PriceTaxTotalAmountUpper>ONE HUNDRED THIRTEEN</PriceTaxTotalAmountUpper>
                    <Remark>Main remark</Remark>
                    <Payee>Payee A</Payee>
                    <Checker>Reviewer A</Checker>
                    <InvoiceClerk>Drawer A</InvoiceClerk>
                    <GoodsInfos>
                      <GoodsInfo>
                        <DetailSerialNumber>1</DetailSerialNumber>
                        <Item>Medical Service</Item>
                        <Quantity>1</Quantity>
                        <Price>100.00</Price>
                        <Amount>100.00</Amount>
                        <TaxRate>13%</TaxRate>
                        <TaxAmount>13.00</TaxAmount>
                      </GoodsInfo>
                    </GoodsInfos>
                    <SpecificInformation>
                      <MedicalService-Outpatient>
                        <PatientNumber>OP-001</PatientNumber>
                        <QuantityOfProvinceCustomElement>1</QuantityOfProvinceCustomElement>
                        <ProvinceCustomElement>
                          <SerialNumberOfProvinceCustomElement>1</SerialNumberOfProvinceCustomElement>
                          <NameOfProvinceCustomElement>门诊扩展项</NameOfProvinceCustomElement>
                          <ContentOfProvinceCustomElement>门诊扩展值</ContentOfProvinceCustomElement>
                        </ProvinceCustomElement>
                        <OtherDetailsOfOutpatientClinic>
                          <DetailSerialNumber>1</DetailSerialNumber>
                          <Other>其他信息</Other>
                          <CostDetails>门诊费用</CostDetails>
                          <MIISCode>111</MIISCode>
                        </OtherDetailsOfOutpatientClinic>
                      </MedicalService-Outpatient>
                      <MedicalServices-Inpatient>
                        <CaseNumber>CASE-001</CaseNumber>
                        <QuantityOfProvinceCustomElement>1</QuantityOfProvinceCustomElement>
                        <ProvinceCustomElement>
                          <SerialNumberOfProvinceCustomElement>1</SerialNumberOfProvinceCustomElement>
                          <NameOfProvinceCustomElement>住院扩展项</NameOfProvinceCustomElement>
                          <ContentOfProvinceCustomElement>住院扩展值</ContentOfProvinceCustomElement>
                        </ProvinceCustomElement>
                        <FeeDetails>
                          <HospitalizationChargesDetailedSerialNumber>1</HospitalizationChargesDetailedSerialNumber>
                          <HospitalInvoiceDetailsSerialNumber>1</HospitalInvoiceDetailsSerialNumber>
                          <CostDetails>住院费用</CostDetails>
                          <MeaUnits>次</MeaUnits>
                          <Quantity>1</Quantity>
                          <Amount>100.00</Amount>
                          <ComTaxAm>0.00</ComTaxAm>
                          <TaxRate>免税</TaxRate>
                          <MIISCode>222</MIISCode>
                          <Remark>明细备注</Remark>
                        </FeeDetails>
                      </MedicalServices-Inpatient>
                    </SpecificInformation>
                    <ptbh>PT005</ptbh>
                  </EInvoiceData>
                </EInvoice>
                """;
    }

    private String sampleXmlWithRealEstateSaleSpecificInfo() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <EInvoice>
                  <EInvoiceData>
                    <InvoiceNumber>23442000000000130169</InvoiceNumber>
                    <IssueTime>2024-11-26 10:11:12</IssueTime>
                    <InvoiceType>02</InvoiceType>
                    <InvoiceTitle>电子发票（普通发票）</InvoiceTitle>
                    <BuyerName>BUYER LTD</BuyerName>
                    <BuyerTaxID>91310000BUYER00001</BuyerTaxID>
                    <SellerName>SELLER LTD</SellerName>
                    <SellerTaxID>91440000SELLER0001</SellerTaxID>
                    <TaxExclusiveTotalAmount>1000000.00</TaxExclusiveTotalAmount>
                    <TaxTotalAmount>90000.00</TaxTotalAmount>
                    <TaxInclusiveTotalAmount>1090000.00</TaxInclusiveTotalAmount>
                    <PriceTaxTotalAmountUpper>壹佰零玖万元整</PriceTaxTotalAmountUpper>
                    <InvoiceClerk>Drawer A</InvoiceClerk>
                    <GoodsInfos>
                      <GoodsInfo>
                        <DetailSerialNumber>1</DetailSerialNumber>
                        <Item>不动产销售</Item>
                        <Amount>1000000.00</Amount>
                        <TaxRate>9%%</TaxRate>
                        <TaxAmount>90000.00</TaxAmount>
                      </GoodsInfo>
                    </GoodsInfos>
                    <SpecificInformation>
                      <RealEstateSales>
                        <RealEstateWarrantNumber>粤(2024)深房权证003</RealEstateWarrantNumber>
                        <RealEstateAddress>深圳市南山区科技园3号</RealEstateAddress>
                        <RealEstateUnitNumber>440305001001GB00003</RealEstateUnitNumber>
                        <ActualTransactionAmountIncludingTax>1090000.00</ActualTransactionAmountIncludingTax>
                        <LandValueAddedTaxProjectNumber>LVAT-XML-003</LandValueAddedTaxProjectNumber>
                        <CrossRegionIdentifier>Y</CrossRegionIdentifier>
                        <ApprovedTaxPrice>980000.00</ApprovedTaxPrice>
                      </RealEstateSales>
                    </SpecificInformation>
                    <ptbh>PT010</ptbh>
                  </EInvoiceData>
                </EInvoice>
                """;
    }

    private String sampleXmlWithConstructionServiceSpecificInfo(String nodeName) {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <EInvoice>
                  <EInvoiceData>
                    <InvoiceNumber>23442000000000130171</InvoiceNumber>
                    <IssueTime>2024-11-26 10:11:12</IssueTime>
                    <InvoiceType>02</InvoiceType>
                    <InvoiceTitle>电子发票（普通发票）</InvoiceTitle>
                    <BuyerName>BUYER LTD</BuyerName>
                    <BuyerTaxID>91310000BUYER00001</BuyerTaxID>
                    <SellerName>SELLER LTD</SellerName>
                    <SellerTaxID>91440000SELLER0001</SellerTaxID>
                    <TaxExclusiveTotalAmount>100000.00</TaxExclusiveTotalAmount>
                    <TaxTotalAmount>9000.00</TaxTotalAmount>
                    <TaxInclusiveTotalAmount>109000.00</TaxInclusiveTotalAmount>
                    <PriceTaxTotalAmountUpper>壹拾万零玖仟元整</PriceTaxTotalAmountUpper>
                    <InvoiceClerk>Drawer A</InvoiceClerk>
                    <GoodsInfos>
                      <GoodsInfo>
                        <DetailSerialNumber>1</DetailSerialNumber>
                        <Item>建筑服务</Item>
                        <Amount>100000.00</Amount>
                        <TaxRate>9%%</TaxRate>
                        <TaxAmount>9000.00</TaxAmount>
                      </GoodsInfo>
                    </GoodsInfos>
                    <SpecificInformation>
                      <%s>
                        <OccurredSite>深圳市南山区</OccurredSite>
                        <ItemName>科创园二期装修工程</ItemName>
                        <LandValueAddedTaxProjectNumber>LVAT-CS-001</LandValueAddedTaxProjectNumber>
                        <CrossRegionIdentifier>N</CrossRegionIdentifier>
                      </%s>
                    </SpecificInformation>
                    <ptbh>PT012</ptbh>
                  </EInvoiceData>
                </EInvoice>
                """.formatted(nodeName, nodeName);
    }

    private String sampleXmlWithMedicalOutpatientSpecificInfo() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <EInvoice>
                  <EInvoiceData>
                    <InvoiceNumber>23442000000000130170</InvoiceNumber>
                    <IssueTime>2024-11-26 10:11:12</IssueTime>
                    <InvoiceType>02</InvoiceType>
                    <InvoiceTitle>电子发票（普通发票）</InvoiceTitle>
                    <BuyerName>BUYER LTD</BuyerName>
                    <BuyerTaxID>91310000BUYER00001</BuyerTaxID>
                    <SellerName>SELLER LTD</SellerName>
                    <SellerTaxID>91440000SELLER0001</SellerTaxID>
                    <TaxExclusiveTotalAmount>100.00</TaxExclusiveTotalAmount>
                    <TaxTotalAmount>0.00</TaxTotalAmount>
                    <TaxInclusiveTotalAmount>100.00</TaxInclusiveTotalAmount>
                    <PriceTaxTotalAmountUpper>壹佰元整</PriceTaxTotalAmountUpper>
                    <InvoiceClerk>Drawer A</InvoiceClerk>
                    <GoodsInfos>
                      <GoodsInfo>
                        <DetailSerialNumber>1</DetailSerialNumber>
                        <Item>门诊服务</Item>
                        <Amount>100.00</Amount>
                        <TaxRate>免税</TaxRate>
                        <TaxAmount>0.00</TaxAmount>
                      </GoodsInfo>
                    </GoodsInfos>
                    <SpecificInformation>
                      <MedicalService-Outpatient>
                        <BizCode>BIZ-OP-XML-001</BizCode>
                        <PatientNumber>OP-XML-001</PatientNumber>
                        <MedicalDate>2024-11-26 10:11:12</MedicalDate>
                        <OtherOrgType>互联网医院</OtherOrgType>
                        <OtherMedicalInsuranceType>商业保险</OtherMedicalInsuranceType>
                        <MedicalInsuranceId>YB-XML-001</MedicalInsuranceId>
                        <Gender>2</Gender>
                        <FundPayAmount>12.3400</FundPayAmount>
                        <OtherPayAmount>23.4500</OtherPayAmount>
                        <AccountPayAmount>34.5600</AccountPayAmount>
                        <OwnPayAmount>45.6700</OwnPayAmount>
                        <SelfpaymentAmount>5.6700</SelfpaymentAmount>
                        <SelfpaymentCost>4.5600</SelfpaymentCost>
                        <PatientName>李四</PatientName>
                        <PatientIDType>001</PatientIDType>
                        <PatientIDNumber>TESTPATIENT-XML-001</PatientIDNumber>
                        <QuantityOfProvinceCustomElement>1</QuantityOfProvinceCustomElement>
                        <ProvinceCustomElement>
                          <SerialNumberOfProvinceCustomElement>1</SerialNumberOfProvinceCustomElement>
                          <NameOfProvinceCustomElement>门诊扩展项</NameOfProvinceCustomElement>
                          <ContentOfProvinceCustomElement>门诊扩展值</ContentOfProvinceCustomElement>
                        </ProvinceCustomElement>
                        <OtherDetailsOfOutpatientClinic>
                          <DetailSerialNumber>1</DetailSerialNumber>
                          <Other>其他信息</Other>
                          <CostDetails>门诊费用</CostDetails>
                          <MIISCode>MIIS-XML-001</MIISCode>
                        </OtherDetailsOfOutpatientClinic>
                      </MedicalService-Outpatient>
                    </SpecificInformation>
                    <ptbh>PT011</ptbh>
                  </EInvoiceData>
                </EInvoice>
                """;
    }

    private String sampleXmlWithRegistrySpecificNodes() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <EInvoice>
                  <EInvoiceData>
                    <InvoiceNumber>23442000000000130161</InvoiceNumber>
                    <IssueTime>2024-11-26 10:11:12</IssueTime>
                    <InvoiceType>02</InvoiceType>
                    <InvoiceTitle>DIGITAL INVOICE</InvoiceTitle>
                    <BuyerName>BUYER LTD</BuyerName>
                    <BuyerTaxID>91310000BUYER00001</BuyerTaxID>
                    <SellerName>SELLER LTD</SellerName>
                    <SellerTaxID>91440000SELLER0001</SellerTaxID>
                    <TaxExclusiveTotalAmount>100.00</TaxExclusiveTotalAmount>
                    <TaxTotalAmount>13.00</TaxTotalAmount>
                    <TaxInclusiveTotalAmount>113.00</TaxInclusiveTotalAmount>
                    <PriceTaxTotalAmountUpper>ONE HUNDRED THIRTEEN</PriceTaxTotalAmountUpper>
                    <Remark>Main remark</Remark>
                    <Payee>Payee A</Payee>
                    <Checker>Reviewer A</Checker>
                    <InvoiceClerk>Drawer A</InvoiceClerk>
                    <GoodsInfos>
                      <GoodsInfo>
                        <DetailSerialNumber>1</DetailSerialNumber>
                        <Item>Consulting Service</Item>
                        <Quantity>1</Quantity>
                        <Price>100.00</Price>
                        <Amount>100.00</Amount>
                        <TaxRate>13%</TaxRate>
                        <TaxAmount>13.00</TaxAmount>
                      </GoodsInfo>
                    </GoodsInfos>
                    <SpecificInformation>
                      <AgriculturalProductsSales/>
                      <AgriculturalProductsPurchase/>
                      <PhotovoltaicPurchase/>
                      <RareEarth/>
                      <RefinedOil/>
                      <Tobacco/>
                      <ElectronicTobacco/>
                    </SpecificInformation>
                    <ptbh>PT002</ptbh>
                  </EInvoiceData>
                </EInvoice>
                """;
    }

    private String sampleXmlWithMultipleFreightServices() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <EInvoice>
                  <EInvoiceData>
                    <InvoiceNumber>23442000000000130165</InvoiceNumber>
                    <IssueTime>2024-11-26 10:11:12</IssueTime>
                    <InvoiceType>02</InvoiceType>
                    <InvoiceTitle>DIGITAL INVOICE</InvoiceTitle>
                    <BuyerName>BUYER LTD</BuyerName>
                    <BuyerTaxID>91310000BUYER00001</BuyerTaxID>
                    <SellerName>SELLER LTD</SellerName>
                    <SellerTaxID>91440000SELLER0001</SellerTaxID>
                    <TaxExclusiveTotalAmount>100.00</TaxExclusiveTotalAmount>
                    <TaxTotalAmount>9.00</TaxTotalAmount>
                    <TaxInclusiveTotalAmount>109.00</TaxInclusiveTotalAmount>
                    <PriceTaxTotalAmountUpper>ONE HUNDRED NINE</PriceTaxTotalAmountUpper>
                    <Remark>Main remark</Remark>
                    <Payee>Payee A</Payee>
                    <Checker>Reviewer A</Checker>
                    <InvoiceClerk>Drawer A</InvoiceClerk>
                    <GoodsInfos>
                      <GoodsInfo>
                        <DetailSerialNumber>1</DetailSerialNumber>
                        <Item>Transport Service</Item>
                        <MeasurementDimension>吨</MeasurementDimension>
                        <Quantity>1</Quantity>
                        <Price>100.00</Price>
                        <Amount>100.00</Amount>
                        <TaxRate>9%</TaxRate>
                        <TaxAmount>9.00</TaxAmount>
                      </GoodsInfo>
                    </GoodsInfos>
                    <SpecificInformation>
                      <FreightService>
                        <Departure>深圳</Departure>
                        <Destination>上海</Destination>
                        <TypeOfTransportationMeans>汽车</TypeOfTransportationMeans>
                        <TransportationMeansNo>粤B12345</TransportationMeansNo>
                        <NameOfGoodsTransported>电子产品</NameOfGoodsTransported>
                      </FreightService>
                      <FreightService>
                        <Departure>上海</Departure>
                        <Destination>天津</Destination>
                        <TypeOfTransportationMeans>轮船</TypeOfTransportationMeans>
                        <TransportationMeansNo>船A-001</TransportationMeansNo>
                        <NameOfGoodsTransported>机械设备</NameOfGoodsTransported>
                      </FreightService>
                    </SpecificInformation>
                    <ptbh>PT006</ptbh>
                  </EInvoiceData>
                </EInvoice>
                """;
    }

    private String sampleXmlWithDifferentialTaxationSpecificInfo() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <EInvoice>
                  <EInvoiceData>
                    <InvoiceNumber>23442000000000130180</InvoiceNumber>
                    <IssueTime>2024-11-26 10:11:12</IssueTime>
                    <InvoiceType>02</InvoiceType>
                    <InvoiceTitle>DIGITAL INVOICE</InvoiceTitle>
                    <BuyerName>BUYER LTD</BuyerName>
                    <BuyerTaxID>91310000BUYER00001</BuyerTaxID>
                    <SellerName>SELLER LTD</SellerName>
                    <SellerTaxID>91440000SELLER0001</SellerTaxID>
                    <TaxExclusiveTotalAmount>100.00</TaxExclusiveTotalAmount>
                    <TaxTotalAmount>3.00</TaxTotalAmount>
                    <TaxInclusiveTotalAmount>103.00</TaxInclusiveTotalAmount>
                    <PriceTaxTotalAmountUpper>ONE HUNDRED THREE</PriceTaxTotalAmountUpper>
                    <InvoiceClerk>Drawer A</InvoiceClerk>
                    <GoodsInfos>
                      <GoodsInfo>
                        <DetailSerialNumber>1</DetailSerialNumber>
                        <Item>Differential Tax Service</Item>
                        <Amount>100.00</Amount>
                        <TaxRate>3%</TaxRate>
                        <TaxAmount>3.00</TaxAmount>
                      </GoodsInfo>
                    </GoodsInfos>
                    <SpecificInformation>
                      <DifferentialTaxation>
                        <Deduction>10.00</Deduction>
                        <SalesIncludingTax>113.00</SalesIncludingTax>
                      </DifferentialTaxation>
                    </SpecificInformation>
                    <ptbh>PT013</ptbh>
                  </EInvoiceData>
                </EInvoice>
                """;
    }

    private String sampleXmlWithRedEInvoiceSpecificInfo() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <EInvoice>
                  <EInvoiceData>
                    <InvoiceNumber>23442000000000130181</InvoiceNumber>
                    <IssueTime>2024-11-26 10:11:12</IssueTime>
                    <InvoiceType>02</InvoiceType>
                    <InvoiceTitle>DIGITAL INVOICE</InvoiceTitle>
                    <BuyerName>BUYER LTD</BuyerName>
                    <BuyerTaxID>91310000BUYER00001</BuyerTaxID>
                    <SellerName>SELLER LTD</SellerName>
                    <SellerTaxID>91440000SELLER0001</SellerTaxID>
                    <TaxExclusiveTotalAmount>-100.00</TaxExclusiveTotalAmount>
                    <TaxTotalAmount>-13.00</TaxTotalAmount>
                    <TaxInclusiveTotalAmount>-113.00</TaxInclusiveTotalAmount>
                    <PriceTaxTotalAmountUpper>NEGATIVE ONE HUNDRED THIRTEEN</PriceTaxTotalAmountUpper>
                    <InvoiceClerk>Drawer A</InvoiceClerk>
                    <GoodsInfos>
                      <GoodsInfo>
                        <DetailSerialNumber>1</DetailSerialNumber>
                        <Item>Red Invoice Service</Item>
                        <Amount>-100.00</Amount>
                        <TaxRate>13%</TaxRate>
                        <TaxAmount>-13.00</TaxAmount>
                      </GoodsInfo>
                    </GoodsInfos>
                    <SpecificInformation>
                      <RedEInvoice>
                        <OriginalInvoiceCode>23442000000000130159</OriginalInvoiceCode>
                        <CreditNoteNumber>CN202411270001</CreditNoteNumber>
                      </RedEInvoice>
                    </SpecificInformation>
                    <ptbh>PT014</ptbh>
                  </EInvoiceData>
                </EInvoice>
                """;
    }

    private String sampleXmlWithRealEstateLeaseSpecificInfo() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <EInvoice>
                  <EInvoiceData>
                    <InvoiceNumber>23442000000000130182</InvoiceNumber>
                    <IssueTime>2024-11-26 10:11:12</IssueTime>
                    <InvoiceType>02</InvoiceType>
                    <InvoiceTitle>DIGITAL INVOICE</InvoiceTitle>
                    <BuyerName>BUYER LTD</BuyerName>
                    <BuyerTaxID>91310000BUYER00001</BuyerTaxID>
                    <SellerName>SELLER LTD</SellerName>
                    <SellerTaxID>91440000SELLER0001</SellerTaxID>
                    <TaxExclusiveTotalAmount>1000.00</TaxExclusiveTotalAmount>
                    <TaxTotalAmount>90.00</TaxTotalAmount>
                    <TaxInclusiveTotalAmount>1090.00</TaxInclusiveTotalAmount>
                    <PriceTaxTotalAmountUpper>ONE THOUSAND NINETY</PriceTaxTotalAmountUpper>
                    <InvoiceClerk>Drawer A</InvoiceClerk>
                    <GoodsInfos>
                      <GoodsInfo>
                        <DetailSerialNumber>1</DetailSerialNumber>
                        <Item>Real Estate Lease Service</Item>
                        <Amount>1000.00</Amount>
                        <TaxRate>9%%</TaxRate>
                        <TaxAmount>90.00</TaxAmount>
                      </GoodsInfo>
                    </GoodsInfos>
                    <SpecificInformation>
                      <RealEstateLease>
                        <RealEstateWarrantNumber>LEASE-WARRANT-001</RealEstateWarrantNumber>
                        <RealEstateAddress>Room 1201, Lease Tower</RealEstateAddress>
                        <TheLeaseTermBeginsAndEnds>2024-01-01 2024-12-31</TheLeaseTermBeginsAndEnds>
                        <CrossRegionIdentifier>Y</CrossRegionIdentifier>
                        <PlateNumber>粤B12345</PlateNumber>
                      </RealEstateLease>
                    </SpecificInformation>
                    <ptbh>PT015</ptbh>
                  </EInvoiceData>
                </EInvoice>
                """;
    }

    private String sampleXmlWithPassengerTransportationSpecificInfo(String nodeName) {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <EInvoice>
                  <EInvoiceData>
                    <InvoiceNumber>23442000000000130183</InvoiceNumber>
                    <IssueTime>2024-11-26 10:11:12</IssueTime>
                    <InvoiceType>02</InvoiceType>
                    <InvoiceTitle>DIGITAL INVOICE</InvoiceTitle>
                    <BuyerName>BUYER LTD</BuyerName>
                    <BuyerTaxID>91310000BUYER00001</BuyerTaxID>
                    <SellerName>SELLER LTD</SellerName>
                    <SellerTaxID>91440000SELLER0001</SellerTaxID>
                    <TaxExclusiveTotalAmount>200.00</TaxExclusiveTotalAmount>
                    <TaxTotalAmount>18.00</TaxTotalAmount>
                    <TaxInclusiveTotalAmount>218.00</TaxInclusiveTotalAmount>
                    <PriceTaxTotalAmountUpper>TWO HUNDRED EIGHTEEN</PriceTaxTotalAmountUpper>
                    <InvoiceClerk>Drawer A</InvoiceClerk>
                    <GoodsInfos>
                      <GoodsInfo>
                        <DetailSerialNumber>1</DetailSerialNumber>
                        <Item>Passenger Transport Service</Item>
                        <Amount>200.00</Amount>
                        <TaxRate>9%%</TaxRate>
                        <TaxAmount>18.00</TaxAmount>
                      </GoodsInfo>
                    </GoodsInfos>
                    <SpecificInformation>
                      <%s>
                        <Traveler>TRAVELER-A</Traveler>
                        <TravelDate>2024-11-26</TravelDate>
                        <Departure>SZX</Departure>
                        <Destination>PEK</Destination>
                        <Grade>BUSINESS</Grade>
                        <Vehicletype>AIR</Vehicletype>
                        <TypeOfPassengerDocument>ID</TypeOfPassengerDocument>
                        <ValidIdNumber>ID-A</ValidIdNumber>
                      </%s>
                      <%s>
                        <Traveler>TRAVELER-B</Traveler>
                        <TravelDate>2024-11-27</TravelDate>
                        <Departure>PEK</Departure>
                        <Destination>SHA</Destination>
                        <Grade>ECONOMY</Grade>
                        <Vehicletype>RAIL</Vehicletype>
                        <TypeOfPassengerDocument>PASSPORT</TypeOfPassengerDocument>
                        <ValidIdNumber>ID-B</ValidIdNumber>
                      </%s>
                    </SpecificInformation>
                    <ptbh>PT016</ptbh>
                  </EInvoiceData>
                </EInvoice>
                """.formatted(nodeName, nodeName, nodeName, nodeName);
    }

    private String sampleXmlWithVehicleAndVesselTaxSpecificInfo(String nodeName) {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <EInvoice>
                  <EInvoiceData>
                    <InvoiceNumber>23442000000000130184</InvoiceNumber>
                    <IssueTime>2024-11-26 10:11:12</IssueTime>
                    <InvoiceType>02</InvoiceType>
                    <InvoiceTitle>DIGITAL INVOICE</InvoiceTitle>
                    <BuyerName>BUYER LTD</BuyerName>
                    <BuyerTaxID>91310000BUYER00001</BuyerTaxID>
                    <SellerName>SELLER LTD</SellerName>
                    <SellerTaxID>91440000SELLER0001</SellerTaxID>
                    <TaxExclusiveTotalAmount>100.00</TaxExclusiveTotalAmount>
                    <TaxInclusiveTotalAmount>105.00</TaxInclusiveTotalAmount>
                    <PriceTaxTotalAmountUpper>ONE HUNDRED FIVE</PriceTaxTotalAmountUpper>
                    <InvoiceClerk>Drawer A</InvoiceClerk>
                    <GoodsInfos>
                      <GoodsInfo>
                        <DetailSerialNumber>1</DetailSerialNumber>
                        <Item>Vehicle Vessel Tax</Item>
                        <Amount>100.00</Amount>
                        <TaxRate>免税</TaxRate>
                      </GoodsInfo>
                    </GoodsInfos>
                    <SpecificInformation>
                      <%s>
                        <PolicyNo>POLICY-001</PolicyNo>
                        <ClassNO>CLASS-001</ClassNO>
                        <TaxPeriod>202401-202412</TaxPeriod>
                        <Amount>100.00</Amount>
                        <LateFeeAmount>5.00</LateFeeAmount>
                        <TotalAmount>105.00</TotalAmount>
                        <FrameNumber>FRAME-001</FrameNumber>
                      </%s>
                    </SpecificInformation>
                    <ptbh>PT017</ptbh>
                  </EInvoiceData>
                </EInvoice>
                """.formatted(nodeName, nodeName);
    }

    private String sampleXmlWithTractorAndHarvesterSpecificInfo() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <EInvoice>
                  <EInvoiceData>
                    <InvoiceNumber>23442000000000130185</InvoiceNumber>
                    <IssueTime>2024-11-26 10:11:12</IssueTime>
                    <InvoiceType>02</InvoiceType>
                    <InvoiceTitle>DIGITAL INVOICE</InvoiceTitle>
                    <BuyerName>BUYER LTD</BuyerName>
                    <BuyerTaxID>91310000BUYER00001</BuyerTaxID>
                    <SellerName>SELLER LTD</SellerName>
                    <SellerTaxID>91440000SELLER0001</SellerTaxID>
                    <TaxExclusiveTotalAmount>100.00</TaxExclusiveTotalAmount>
                    <TaxTotalAmount>13.00</TaxTotalAmount>
                    <TaxInclusiveTotalAmount>113.00</TaxInclusiveTotalAmount>
                    <PriceTaxTotalAmountUpper>ONE HUNDRED THIRTEEN</PriceTaxTotalAmountUpper>
                    <InvoiceClerk>Drawer A</InvoiceClerk>
                    <GoodsInfos>
                      <GoodsInfo>
                        <DetailSerialNumber>1</DetailSerialNumber>
                        <Item>Tractor Service</Item>
                        <Amount>100.00</Amount>
                        <TaxRate>13%</TaxRate>
                        <TaxAmount>13.00</TaxAmount>
                      </GoodsInfo>
                    </GoodsInfos>
                    <SpecificInformation>
                      <TractorandHarvester>
                        <EngineCode>ENGINE-001</EngineCode>
                        <ChassisCode>CHASSIS-001</ChassisCode>
                      </TractorandHarvester>
                    </SpecificInformation>
                    <ptbh>PT018</ptbh>
                  </EInvoiceData>
                </EInvoice>
                """;
    }

    private void assertHeaderOnlyStructuredBoundary(ParseResult result,
            SourceFormat expectedSourceFormat,
            String expectedVatCode,
            String expectedInvoiceTypeName) {
        assertThat(result.metadata.detectedSourceFormat).isEqualTo(expectedSourceFormat);
        assertThat(result.document.documentInfo.eInvoiceTypeCode).isEqualTo("01");
        assertThat(result.document.documentInfo.generalOrSpecialVatCode).isEqualTo(expectedVatCode);
        assertThat(result.document.documentInfo.generalOrSpecialVatName).isEqualTo(expectedInvoiceTypeName);
        assertThat(result.document.documentInfo.invoiceTypeName).isEqualTo(expectedInvoiceTypeName);
        assertThat(result.document.lineItems).isEmpty();
        assertThat(result.document.specificInfo.passengerTransportations).isEmpty();
        assertThat(result.document.parseMetadata.fieldSources.keySet())
                .noneMatch(fieldKey -> fieldKey.startsWith("lineItems")
                        || fieldKey.startsWith("specificInfo.")
                        || "specificInfo".equals(fieldKey));
    }

    private String sampleXmlWithSingleRefinedOilNode() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <EInvoice>
                  <EInvoiceData>
                    <InvoiceNumber>23442000000000130162</InvoiceNumber>
                    <IssueTime>2024-11-26 10:11:12</IssueTime>
                    <InvoiceType>02</InvoiceType>
                    <InvoiceTitle>\u7535\u5b50\u53d1\u7968\uff08\u666e\u901a\u53d1\u7968\uff09</InvoiceTitle>
                    <BuyerName>BUYER LTD</BuyerName>
                    <BuyerTaxID>91310000BUYER00001</BuyerTaxID>
                    <SellerName>SELLER LTD</SellerName>
                    <SellerTaxID>91440000SELLER0001</SellerTaxID>
                    <TaxExclusiveTotalAmount>100.00</TaxExclusiveTotalAmount>
                    <TaxTotalAmount>13.00</TaxTotalAmount>
                    <TaxInclusiveTotalAmount>113.00</TaxInclusiveTotalAmount>
                    <PriceTaxTotalAmountUpper>ONE HUNDRED THIRTEEN</PriceTaxTotalAmountUpper>
                    <Remark>Main remark</Remark>
                    <Payee>Payee A</Payee>
                    <Checker>Reviewer A</Checker>
                    <InvoiceClerk>Drawer A</InvoiceClerk>
                    <GoodsInfos>
                      <GoodsInfo>
                        <DetailSerialNumber>1</DetailSerialNumber>
                        <Item>Refined Oil Item</Item>
                        <Quantity>1</Quantity>
                        <Price>100.00</Price>
                        <Amount>100.00</Amount>
                        <TaxRate>13%</TaxRate>
                        <TaxAmount>13.00</TaxAmount>
                      </GoodsInfo>
                    </GoodsInfos>
                    <SpecificInformation>
                      <RefinedOil/>
                    </SpecificInformation>
                    <ptbh>PT003</ptbh>
                  </EInvoiceData>
                </EInvoice>
                """;
    }

    private String sampleXmlWithTollLineItems() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <EInvoice>
                  <EInvoiceData>
                    <InvoiceNumber>23442000000000130166</InvoiceNumber>
                    <IssueTime>2024-11-26 10:11:12</IssueTime>
                    <InvoiceType>02</InvoiceType>
                    <InvoiceTypeName>通行费发票</InvoiceTypeName>
                    <InvoiceTitle>电子发票（普通发票）</InvoiceTitle>
                    <BuyerName>BUYER LTD</BuyerName>
                    <BuyerTaxID>91310000BUYER00001</BuyerTaxID>
                    <SellerName>SELLER LTD</SellerName>
                    <SellerTaxID>91440000SELLER0001</SellerTaxID>
                    <TaxExclusiveTotalAmount>100.00</TaxExclusiveTotalAmount>
                    <TaxInclusiveTotalAmount>100.00</TaxInclusiveTotalAmount>
                    <PriceTaxTotalAmountUpper>壹佰元整</PriceTaxTotalAmountUpper>
                    <InvoiceClerk>Drawer A</InvoiceClerk>
                    <GoodsInfos>
                      <GoodsInfo>
                        <DetailSerialNumber>1</DetailSerialNumber>
                        <Item>高速公路通行服务</Item>
                        <PlateNumber>粤B12345</PlateNumber>
                        <Vehicletype>1类客车</Vehicletype>
                        <TravelDateStart>2024-11-26</TravelDateStart>
                        <TravelDateEnd>2024-11-27</TravelDateEnd>
                        <Amount>100.00</Amount>
                        <TaxRate>不征税</TaxRate>
                      </GoodsInfo>
                    </GoodsInfos>
                    <ptbh>PT007</ptbh>
                  </EInvoiceData>
                </EInvoice>
                """;
    }

    private String sampleBaseXmlWithoutSpecificInfo() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <EInvoice>
                  <EInvoiceData>
                    <InvoiceNumber>23442000000000130163</InvoiceNumber>
                    <IssueTime>2024-11-26 10:11:12</IssueTime>
                    <InvoiceType>02</InvoiceType>
                    <InvoiceTitle>DIGITAL INVOICE</InvoiceTitle>
                    <BuyerName>BUYER LTD</BuyerName>
                    <BuyerTaxID>91310000BUYER00001</BuyerTaxID>
                    <SellerName>SELLER LTD</SellerName>
                    <SellerTaxID>91440000SELLER0001</SellerTaxID>
                    <TaxExclusiveTotalAmount>100.00</TaxExclusiveTotalAmount>
                    <TaxTotalAmount>13.00</TaxTotalAmount>
                    <TaxInclusiveTotalAmount>113.00</TaxInclusiveTotalAmount>
                    <PriceTaxTotalAmountUpper>ONE HUNDRED THIRTEEN</PriceTaxTotalAmountUpper>
                    <Remark>Main remark</Remark>
                    <Payee>Payee A</Payee>
                    <Checker>Reviewer A</Checker>
                    <InvoiceClerk>Drawer A</InvoiceClerk>
                    <GoodsInfos>
                      <GoodsInfo>
                        <DetailSerialNumber>1</DetailSerialNumber>
                        <Item>General Item</Item>
                        <Quantity>1</Quantity>
                        <Price>100.00</Price>
                        <Amount>100.00</Amount>
                        <TaxRate>13%</TaxRate>
                        <TaxAmount>13.00</TaxAmount>
                      </GoodsInfo>
                    </GoodsInfos>
                    <ptbh>PT004</ptbh>
                  </EInvoiceData>
                </EInvoice>
                """;
    }

    private String sampleXmlWithRailwayHeaderTypes() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <EInvoice>
                  <EInvoiceData>
                    <InvoiceNumber>23442000000000130167</InvoiceNumber>
                    <IssueTime>2024-11-26 10:11:12</IssueTime>
                    <EInvoiceType>
                      <LabelCode>01</LabelCode>
                      <LabelName>电子发票</LabelName>
                    </EInvoiceType>
                    <GeneralOrSpecialVAT>
                      <LabelCode>05</LabelCode>
                      <LabelName>铁路电子客票</LabelName>
                    </GeneralOrSpecialVAT>
                    <BuyerName>BUYER LTD</BuyerName>
                    <BuyerTaxID>91310000BUYER00001</BuyerTaxID>
                    <SellerName>SELLER LTD</SellerName>
                    <SellerTaxID>91440000SELLER0001</SellerTaxID>
                    <TaxExclusiveTotalAmount>100.00</TaxExclusiveTotalAmount>
                    <TaxTotalAmount>0.00</TaxTotalAmount>
                    <TaxInclusiveTotalAmount>100.00</TaxInclusiveTotalAmount>
                    <PriceTaxTotalAmountUpper>壹佰元整</PriceTaxTotalAmountUpper>
                    <InvoiceClerk>Drawer A</InvoiceClerk>
                    <GoodsInfos>
                      <GoodsInfo>
                        <DetailSerialNumber>1</DetailSerialNumber>
                        <Item>铁路客运服务</Item>
                        <Quantity>1</Quantity>
                        <Price>100.00</Price>
                        <Amount>100.00</Amount>
                        <TaxRate>免税</TaxRate>
                        <TaxAmount>0.00</TaxAmount>
                      </GoodsInfo>
                    </GoodsInfos>
                    <ptbh>PT008</ptbh>
                  </EInvoiceData>
                </EInvoice>
                """;
    }

    private String sampleXmlWithBaseHeaderCodeOnly() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <EInvoice>
                  <EInvoiceData>
                    <InvoiceNumber>23442000000000130164</InvoiceNumber>
                    <IssueTime>2024-11-26 10:11:12</IssueTime>
                    <InvoiceType>02</InvoiceType>
                    <EInvoiceType>
                      <LabelCode>01</LabelCode>
                      <LabelName>电子发票</LabelName>
                    </EInvoiceType>
                    <BuyerName>BUYER LTD</BuyerName>
                    <BuyerTaxID>91310000BUYER00001</BuyerTaxID>
                    <SellerName>SELLER LTD</SellerName>
                    <SellerTaxID>91440000SELLER0001</SellerTaxID>
                    <TaxExclusiveTotalAmount>100.00</TaxExclusiveTotalAmount>
                    <TaxTotalAmount>13.00</TaxTotalAmount>
                    <TaxInclusiveTotalAmount>113.00</TaxInclusiveTotalAmount>
                    <PriceTaxTotalAmountUpper>壹佰壹拾叁元整</PriceTaxTotalAmountUpper>
                    <InvoiceClerk>Drawer A</InvoiceClerk>
                    <GoodsInfos>
                      <GoodsInfo>
                        <DetailSerialNumber>1</DetailSerialNumber>
                        <Item>General Item</Item>
                        <Quantity>1</Quantity>
                        <Price>100.00</Price>
                        <Amount>100.00</Amount>
                        <TaxRate>13%</TaxRate>
                        <TaxAmount>13.00</TaxAmount>
                      </GoodsInfo>
                    </GoodsInfos>
                    <ptbh>PT005</ptbh>
                  </EInvoiceData>
                </EInvoice>
                """;
    }

    private String sampleXmlWithRailwayHeaderCodeOnly() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <EInvoice>
                  <EInvoiceData>
                    <InvoiceNumber>23442000000000130168</InvoiceNumber>
                    <IssueTime>2024-11-26 10:11:12</IssueTime>
                    <InvoiceType>02</InvoiceType>
                    <EInvoiceType>
                      <LabelCode>01</LabelCode>
                      <LabelName>电子发票</LabelName>
                    </EInvoiceType>
                    <GeneralOrSpecialVAT>
                      <LabelCode>05</LabelCode>
                    </GeneralOrSpecialVAT>
                    <BuyerName>BUYER LTD</BuyerName>
                    <BuyerTaxID>91310000BUYER00001</BuyerTaxID>
                    <SellerName>SELLER LTD</SellerName>
                    <SellerTaxID>91440000SELLER0001</SellerTaxID>
                    <TaxExclusiveTotalAmount>100.00</TaxExclusiveTotalAmount>
                    <TaxTotalAmount>0.00</TaxTotalAmount>
                    <TaxInclusiveTotalAmount>100.00</TaxInclusiveTotalAmount>
                    <PriceTaxTotalAmountUpper>壹佰元整</PriceTaxTotalAmountUpper>
                    <InvoiceClerk>Drawer A</InvoiceClerk>
                    <GoodsInfos>
                      <GoodsInfo>
                        <DetailSerialNumber>1</DetailSerialNumber>
                        <Item>铁路客运服务</Item>
                        <Quantity>1</Quantity>
                        <Price>100.00</Price>
                        <Amount>100.00</Amount>
                        <TaxRate>免税</TaxRate>
                        <TaxAmount>0.00</TaxAmount>
                      </GoodsInfo>
                    </GoodsInfos>
                    <ptbh>PT009</ptbh>
                  </EInvoiceData>
                </EInvoice>
                """;
    }

    private String sampleXmlWithRailwayHeaderAndDetailLikeNodes() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <EInvoice>
                  <EInvoiceData>
                    <InvoiceNumber>23442000000000130170</InvoiceNumber>
                    <IssueTime>2024-11-26 10:11:12</IssueTime>
                    <EInvoiceType>
                      <LabelCode>01</LabelCode>
                      <LabelName>\u7535\u5b50\u53d1\u7968</LabelName>
                    </EInvoiceType>
                    <GeneralOrSpecialVAT>
                      <LabelCode>05</LabelCode>
                      <LabelName>\u94c1\u8def\u7535\u5b50\u5ba2\u7968</LabelName>
                    </GeneralOrSpecialVAT>
                    <InvoiceTitle>\u7535\u5b50\u53d1\u7968\uff08\u94c1\u8def\u7535\u5b50\u5ba2\u7968\uff09</InvoiceTitle>
                    <BuyerName>BUYER LTD</BuyerName>
                    <BuyerTaxID>91310000BUYER00001</BuyerTaxID>
                    <SellerName>SELLER LTD</SellerName>
                    <SellerTaxID>91440000SELLER0001</SellerTaxID>
                    <TaxExclusiveTotalAmount>100.00</TaxExclusiveTotalAmount>
                    <TaxTotalAmount>0.00</TaxTotalAmount>
                    <TaxInclusiveTotalAmount>100.00</TaxInclusiveTotalAmount>
                    <PriceTaxTotalAmountUpper>\u58f9\u4f70\u5143\u6574</PriceTaxTotalAmountUpper>
                    <InvoiceClerk>Drawer A</InvoiceClerk>
                    <GoodsInfos>
                      <GoodsInfo>
                        <DetailSerialNumber>1</DetailSerialNumber>
                        <Item>\u94c1\u8def\u5ba2\u8fd0\u670d\u52a1</Item>
                        <Quantity>1</Quantity>
                        <Price>100.00</Price>
                        <Amount>100.00</Amount>
                        <TaxRate>\u514d\u7a0e</TaxRate>
                        <TaxAmount>0.00</TaxAmount>
                      </GoodsInfo>
                    </GoodsInfos>
                    <SpecificInformation>
                      <PassengerTransportation>
                        <Traveler>TRAVELER A</Traveler>
                        <TravelDate>2024-11-27</TravelDate>
                        <Departure>\u6b66\u6c49</Departure>
                        <Destination>\u5317\u4eac</Destination>
                        <Grade>\u4e8c\u7b49\u5ea7</Grade>
                        <Vehicletype>\u94c1\u8def</Vehicletype>
                        <TypeOfPassengerDocument>\u8eab\u4efd\u8bc1</TypeOfPassengerDocument>
                        <ValidIDNumber>4201********1234</ValidIDNumber>
                      </PassengerTransportation>
                    </SpecificInformation>
                    <ptbh>PT010</ptbh>
                  </EInvoiceData>
                </EInvoice>
                """;
    }

    private String sampleXmlWithCivilAviationHeaderAndDetailLikeNodes() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <EInvoice>
                  <EInvoiceData>
                    <InvoiceNumber>23442000000000130171</InvoiceNumber>
                    <IssueTime>2024-11-26 10:11:12</IssueTime>
                    <EInvoiceType>
                      <LabelCode>01</LabelCode>
                      <LabelName>\u7535\u5b50\u53d1\u7968</LabelName>
                    </EInvoiceType>
                    <GeneralOrSpecialVAT>
                      <LabelCode>06</LabelCode>
                      <LabelName>\u822a\u7a7a\u8fd0\u8f93\u5ba2\u7968\u7535\u5b50\u884c\u7a0b\u5355</LabelName>
                    </GeneralOrSpecialVAT>
                    <InvoiceTitle>\u7535\u5b50\u53d1\u7968\uff08\u822a\u7a7a\u8fd0\u8f93\u5ba2\u7968\u7535\u5b50\u884c\u7a0b\u5355\uff09</InvoiceTitle>
                    <BuyerName>BUYER LTD</BuyerName>
                    <BuyerTaxID>91310000BUYER00001</BuyerTaxID>
                    <SellerName>SELLER LTD</SellerName>
                    <SellerTaxID>91440000SELLER0001</SellerTaxID>
                    <TaxExclusiveTotalAmount>1200.00</TaxExclusiveTotalAmount>
                    <TaxTotalAmount>0.00</TaxTotalAmount>
                    <TaxInclusiveTotalAmount>1200.00</TaxInclusiveTotalAmount>
                    <PriceTaxTotalAmountUpper>\u58f9\u4edf\u8d30\u4f70\u5143\u6574</PriceTaxTotalAmountUpper>
                    <InvoiceClerk>Drawer A</InvoiceClerk>
                    <GoodsInfos>
                      <GoodsInfo>
                        <DetailSerialNumber>1</DetailSerialNumber>
                        <Item>\u822a\u7a7a\u5ba2\u8fd0\u670d\u52a1</Item>
                        <Quantity>1</Quantity>
                        <Price>1200.00</Price>
                        <Amount>1200.00</Amount>
                        <TaxRate>\u514d\u7a0e</TaxRate>
                        <TaxAmount>0.00</TaxAmount>
                      </GoodsInfo>
                    </GoodsInfos>
                    <SpecificInformation>
                      <PassengerTransportation>
                        <Traveler>TRAVELER B</Traveler>
                        <TravelDate>2024-11-28</TravelDate>
                        <Departure>\u6b66\u6c49</Departure>
                        <Destination>\u5317\u4eac</Destination>
                        <Grade>\u7ecf\u6d4e\u8231</Grade>
                        <Vehicletype>\u98de\u673a</Vehicletype>
                        <TypeOfPassengerDocument>\u8eab\u4efd\u8bc1</TypeOfPassengerDocument>
                        <ValidIDNumber>4201********5678</ValidIDNumber>
                      </PassengerTransportation>
                    </SpecificInformation>
                    <ptbh>PT011</ptbh>
                  </EInvoiceData>
                </EInvoice>
                """;
    }
}


