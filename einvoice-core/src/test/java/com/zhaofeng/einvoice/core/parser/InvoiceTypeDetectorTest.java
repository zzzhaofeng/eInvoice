package com.zhaofeng.einvoice.core.parser;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.zhaofeng.einvoice.core.model.InvoiceDocument;
import com.zhaofeng.einvoice.core.spec.SpecCatalog;

class InvoiceTypeDetectorTest {

    private final InvoiceTypeDetector detector = new InvoiceTypeDetector(new SpecCatalog());

    @Test
    void shouldKeepHiddenLabelInvoiceTypesBehindRecognitionGateWhenOnlyWeakContextExists() {
        InvoiceDocument document = baseDigitalNormalDocument();
        document.documentInfo.invoiceTypeName = "数字化电子发票（普通发票）";
        document.parseMetadata.matchedTemplateId = "base-digital-normal";
        document.seller.name = "卷烟配送中心";
        document.remarks.remark = "卷烟配送服务说明，不构成商品标签识别依据";

        detector.detect(document, "销售方名称:卷烟配送中心\n备注\n卷烟配送服务说明，不构成商品标签识别依据");

        assertThat(document.documentInfo.invoiceTypeName).isEqualTo("数字化电子发票（普通发票）");
    }

    @Test
    void shouldPromoteHiddenLabelInvoiceTypeAfterPdfProfileRecognition() {
        InvoiceDocument document = baseDigitalNormalDocument();
        document.documentInfo.invoiceTypeName = "数字化电子发票（普通发票）";
        document.parseMetadata.matchedTemplateId = "digital-tobacco";

        detector.detect(document, "普通票面文本");

        assertThat(document.documentInfo.invoiceTypeName).isEqualTo("卷烟发票");
        assertThat(document.parseMetadata.invoiceTypeDetectedFrom).isEqualTo("registry");
    }

    @Test
    void shouldPromoteHiddenLabelInvoiceTypeWhenStructuredXmlMarkerExists() {
        InvoiceDocument document = baseDigitalNormalDocument();
        document.documentInfo.invoiceTypeName = "数字化电子发票（普通发票）";

        detector.detect(document,
                "<SpecificInformation><ElectronicTobacco><Flag>Y</Flag></ElectronicTobacco></SpecificInformation>");

        assertThat(document.documentInfo.invoiceTypeName).isEqualTo("电子烟发票");
        assertThat(document.parseMetadata.invoiceTypeDetectedFrom).isEqualTo("registry");
    }

    private InvoiceDocument baseDigitalNormalDocument() {
        InvoiceDocument document = new InvoiceDocument();
        document.documentInfo.title = "电子发票（普通发票）";
        document.documentInfo.generalOrSpecialVatCode = "02";
        document.documentInfo.invoiceTypeCode = "02";
        return document;
    }
}
