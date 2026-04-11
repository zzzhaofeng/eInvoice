package com.zhaofeng.einvoice.core.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.zhaofeng.einvoice.core.model.CompletenessReport;
import com.zhaofeng.einvoice.core.model.InvoiceDocument;
import com.zhaofeng.einvoice.core.model.SourceFormat;
import com.zhaofeng.einvoice.core.spec.SpecCatalog;
import com.zhaofeng.einvoice.core.support.FieldPathAccessor;
import com.zhaofeng.einvoice.core.support.QrSupport;

class CompletenessAnalyzerTest {

    private final CompletenessAnalyzer completenessAnalyzer = new CompletenessAnalyzer(new SpecCatalog());

    @Test
    void shouldMarkPaymentInfoFieldsNotVisibleWhenRemarkHasNoPaymentMarkers() {
        InvoiceDocument document = basePdfDocument();
        document.remarks.remark = """
                购买方开户银行:BUYER BANK; 银行账号:6217000000000000000;
                销售方开户银行:SELLER BANK; 银行账号:6222020202020202;
                收款人:Payee A; 复核人:Reviewer A;
                """;

        CompletenessReport report = completenessAnalyzer.analyze(document);

        assertThat(status(report, "remarks.paymentChannel")).isEqualTo("NOT_VISIBLE");
        assertThat(status(report, "remarks.transactionNumber")).isEqualTo("NOT_VISIBLE");
    }

    @Test
    void shouldKeepMissingTransactionNumberWhenPaymentChannelAlreadyAppears() {
        InvoiceDocument document = basePdfDocument();
        document.remarks.remark = "支付渠道:BANK;";
        document.remarks.paymentChannel = "BANK";

        CompletenessReport report = completenessAnalyzer.analyze(document);

        assertThat(status(report, "remarks.paymentChannel")).isEqualTo("PRESENT");
        assertThat(status(report, "remarks.transactionNumber")).isEqualTo("MISSING");
    }

    @Test
    void shouldMarkXmlQrFieldsNotVisibleWhenXmlSourceHasNoVisibleQrInfo() {
        InvoiceDocument document = new InvoiceDocument();
        document.parseMetadata.detectedSourceFormat = SourceFormat.XML;
        document.parseMetadata.sourceFormat = SourceFormat.XML.name();

        CompletenessReport report = completenessAnalyzer.analyze(document);

        assertThat(status(report, "documentInfo.qrInfo.version")).isEqualTo("NOT_VISIBLE");
        assertThat(status(report, "documentInfo.qrInfo.crc")).isEqualTo("NOT_VISIBLE");
    }

    @Test
    void shouldMarkDirectMappedXmlQrFieldsPresentWhileLeavingCrcNotVisible() {
        InvoiceDocument document = new InvoiceDocument();
        document.parseMetadata.detectedSourceFormat = SourceFormat.XML;
        document.parseMetadata.sourceFormat = SourceFormat.XML.name();
        FieldPathAccessor.setValue(document, "documentInfo.qrInfo.version", "01", SourceFormat.XML, "xml-derived");
        FieldPathAccessor.setValue(document, "documentInfo.qrInfo.invoiceTypeCode", "32", SourceFormat.XML, "xml-derived");
        FieldPathAccessor.setValue(document, "documentInfo.qrInfo.invoiceNumber", "23442000000000130160",
                SourceFormat.XML, "xml-derived");
        FieldPathAccessor.setValue(document, "documentInfo.qrInfo.amountIncludingTax", "113.00", SourceFormat.XML,
                "xml-derived");
        FieldPathAccessor.setValue(document, "documentInfo.qrInfo.issueDate", "20241126", SourceFormat.XML,
                "xml-derived");

        CompletenessReport report = completenessAnalyzer.analyze(document);

        assertThat(status(report, "documentInfo.qrInfo.version")).isEqualTo("PRESENT");
        assertThat(status(report, "documentInfo.qrInfo.invoiceTypeCode")).isEqualTo("PRESENT");
        assertThat(status(report, "documentInfo.qrInfo.invoiceNumber")).isEqualTo("PRESENT");
        assertThat(status(report, "documentInfo.qrInfo.amountIncludingTax")).isEqualTo("PRESENT");
        assertThat(status(report, "documentInfo.qrInfo.issueDate")).isEqualTo("PRESENT");
        assertThat(status(report, "documentInfo.qrInfo.crc")).isEqualTo("NOT_VISIBLE");
    }

    @Test
    void shouldMarkOfdQrFieldsPresentWhenStructuredOfdCarriesDecodedQrPayload() {
        InvoiceDocument document = new InvoiceDocument();
        document.parseMetadata.detectedSourceFormat = SourceFormat.OFD;
        document.parseMetadata.sourceFormat = SourceFormat.OFD.name();
        document.parseMetadata.extractionMode = "ofd-layout";
        document.parseMetadata.ofdParseStrategy = "layout";
        QrSupport.populateFromRawPayload(document, "01,32,,23442000000000130160,113.00,20241126,,ABCD",
                SourceFormat.OFD, "qr-code");

        CompletenessReport report = completenessAnalyzer.analyze(document);

        assertThat(status(report, "documentInfo.qrInfo.version")).isEqualTo("PRESENT");
        assertThat(status(report, "documentInfo.qrInfo.crc")).isEqualTo("PRESENT");
    }

    @Test
    void shouldKeepXmlQrCrcNotVisibleWithoutDeclaredXmlDerivedSource() {
        InvoiceDocument document = new InvoiceDocument();
        document.parseMetadata.detectedSourceFormat = SourceFormat.XML;
        document.parseMetadata.sourceFormat = SourceFormat.XML.name();
        document.documentInfo.qrInfo.crc = "ABCD";

        CompletenessReport report = completenessAnalyzer.analyze(document);

        assertThat(status(report, "documentInfo.qrInfo.crc")).isEqualTo("NOT_VISIBLE");
    }

    @Test
    void shouldKeepOfdTextFallbackQrValuesNotVisibleWithoutQrSource() {
        InvoiceDocument document = new InvoiceDocument();
        document.parseMetadata.detectedSourceFormat = SourceFormat.OFD;
        document.parseMetadata.sourceFormat = SourceFormat.OFD.name();
        document.parseMetadata.ofdParseStrategy = "text-fallback";
        document.parseMetadata.extractionMode = "ofd-layout-text";
        document.documentInfo.qrInfo.version = "01";
        document.documentInfo.qrInfo.invoiceTypeCode = "32";
        document.documentInfo.qrInfo.invoiceNumber = "23442000000000130160";
        document.documentInfo.qrInfo.amountIncludingTax = new BigDecimal("113.00");
        document.documentInfo.qrInfo.issueDate = "20241126";
        document.documentInfo.qrInfo.crc = "ABCD";

        CompletenessReport report = completenessAnalyzer.analyze(document);

        assertThat(status(report, "documentInfo.qrInfo.version")).isEqualTo("NOT_VISIBLE");
        assertThat(status(report, "documentInfo.qrInfo.issueDate")).isEqualTo("NOT_VISIBLE");
        assertThat(status(report, "documentInfo.qrInfo.crc")).isEqualTo("NOT_VISIBLE");
    }

    @Test
    void shouldKeepOfdTextFallbackQrFieldsNotVisibleWithoutExplicitQrSources() {
        InvoiceDocument document = new InvoiceDocument();
        document.parseMetadata.detectedSourceFormat = SourceFormat.OFD;
        document.parseMetadata.sourceFormat = SourceFormat.OFD.name();
        document.parseMetadata.ofdParseStrategy = "text-fallback";
        document.parseMetadata.extractionMode = "ofd-layout-text";

        CompletenessReport report = completenessAnalyzer.analyze(document);

        assertThat(status(report, "documentInfo.qrInfo.version")).isEqualTo("NOT_VISIBLE");
        assertThat(status(report, "documentInfo.qrInfo.invoiceNumber")).isEqualTo("NOT_VISIBLE");
        assertThat(status(report, "documentInfo.qrInfo.crc")).isEqualTo("NOT_VISIBLE");
    }

    @Test
    void shouldExcludeNonApplicableSpecificFieldsFromBaseSpecialPdfCompleteness() {
        InvoiceDocument document = basePdfDocument();

        CompletenessReport report = completenessAnalyzer.analyze(document);

        assertThat(status(report, "specificInfo.realEstateLease.plateNumber")).isNull();
        assertThat(status(report, "specificInfo.taxationOfVehicleAndVesselUseTax.policyNo")).isNull();
        assertThat(status(report, "specificInfo.medicalServiceOutpatient.bizCode")).isNull();
    }

    private InvoiceDocument basePdfDocument() {
        InvoiceDocument document = new InvoiceDocument();
        document.parseMetadata.detectedSourceFormat = SourceFormat.PDF;
        document.parseMetadata.sourceFormat = SourceFormat.PDF.name();
        document.parseMetadata.matchedTemplateId = "base-digital-special";
        document.parseMetadata.layoutProfileId = "base-digital-special";
        document.documentInfo.invoiceTypeCode = "01";
        document.documentInfo.invoiceTypeName = "数字化电子发票（增值税专用发票）";
        return document;
    }

    private String status(CompletenessReport report, String fieldKey) {
        return report.items.stream()
                .filter(item -> fieldKey.equals(item.fieldKey))
                .map(item -> item.status)
                .findFirst()
                .orElse(null);
    }
}

