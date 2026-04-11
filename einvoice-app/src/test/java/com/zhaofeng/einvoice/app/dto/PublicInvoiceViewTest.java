package com.zhaofeng.einvoice.app.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhaofeng.einvoice.core.model.InvoiceDocument;

class PublicInvoiceViewTest {

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @Test
    void shouldExposeStructuredQrFieldsWithoutInternalQrPayloadFields() throws Exception {
        InvoiceDocument document = new InvoiceDocument();
        document.documentInfo.invoiceNumber = "23442000000000130159";
        document.documentInfo.qrInfo.rawPayload = "01,32,,23442000000000130159,113.00,20241126,,ABCD";
        document.documentInfo.qrInfo.version = "01";
        document.documentInfo.qrInfo.invoiceTypeCode = "32";
        document.documentInfo.qrInfo.invoiceNumber = "23442000000000130159";
        document.documentInfo.qrInfo.amountIncludingTax = new BigDecimal("113.00");
        document.documentInfo.qrInfo.issueDate = "20241126";
        document.documentInfo.qrInfo.checksum = "SHOULD-NOT-LEAK";
        document.documentInfo.qrInfo.crc = "ABCD";

        PublicInvoiceView view = PublicInvoiceView.from(document);
        String json = objectMapper.writeValueAsString(view);

        assertThat(view.documentInfo.qrInfo).isNotNull();
        assertThat(view.documentInfo.qrInfo.version).isEqualTo("01");
        assertThat(view.documentInfo.qrInfo.invoiceTypeCode).isEqualTo("32");
        assertThat(view.documentInfo.qrInfo.invoiceNumber).isEqualTo("23442000000000130159");
        assertThat(view.documentInfo.qrInfo.amountIncludingTax).isEqualByComparingTo("113.00");
        assertThat(view.documentInfo.qrInfo.issueDate).isEqualTo("20241126");
        assertThat(view.documentInfo.qrInfo.crc).isEqualTo("ABCD");
        assertThat(json).contains("\"qrInfo\"");
        assertThat(json).doesNotContain("rawPayload");
        assertThat(json).doesNotContain("checksum");
    }

    @Test
    void shouldOmitContainerOnlySpecificInfoDebugFlagsFromPublicView() throws Exception {
        InvoiceDocument document = new InvoiceDocument();
        document.specificInfo.tobacco.present = true;
        document.specificInfo.tobacco.raw.put("node", "Tobacco");

        PublicInvoiceView view = PublicInvoiceView.from(document);
        String json = objectMapper.writeValueAsString(view);

        assertThat(view.specificInfo).isNull();
        assertThat(json).doesNotContain("tobacco");
        assertThat(json).doesNotContain("present");
        assertThat(json).doesNotContain("\"raw\"");
    }

    @Test
    void shouldKeepTypedSpecificInfoFieldsInPublicViewWithoutLeakingEvidenceGatedChildren() throws Exception {
        InvoiceDocument document = new InvoiceDocument();
        document.specificInfo.redEInvoice.originalInvoiceCode = "23442000000000130159";
        document.specificInfo.redEInvoice.creditNoteNumber = "CN202411270001";
        document.specificInfo.redEInvoice.creditNoteUuid = "UUID-SHOULD-NOT-LEAK";

        PublicInvoiceView view = PublicInvoiceView.from(document);
        String json = objectMapper.writeValueAsString(view);

        assertThat(view.specificInfo).isNotNull();
        assertThat(view.specificInfo.redEInvoice).isNotNull();
        assertThat(view.specificInfo.redEInvoice.originalInvoiceCode).isEqualTo("23442000000000130159");
        assertThat(view.specificInfo.redEInvoice.creditNoteNumber).isEqualTo("CN202411270001");
        assertThat(json).contains("redEInvoice");
        assertThat(json).contains("originalInvoiceCode");
        assertThat(json).contains("creditNoteNumber");
        assertThat(json).doesNotContain("creditNoteUuid");
    }
}
