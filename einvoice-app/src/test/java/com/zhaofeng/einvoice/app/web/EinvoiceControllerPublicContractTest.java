package com.zhaofeng.einvoice.app.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import com.zhaofeng.einvoice.core.model.ParseRequestContext;
import com.zhaofeng.einvoice.core.model.ParseResult;
import com.zhaofeng.einvoice.core.service.InvoiceParsingService;
import com.zhaofeng.einvoice.core.service.InvoiceValidationService;

@WebMvcTest(EinvoiceController.class)
class EinvoiceControllerPublicContractTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private InvoiceParsingService invoiceParsingService;

    @MockBean
    private InvoiceValidationService invoiceValidationService;

    @Test
    void shouldOmitEvidenceGatedSpecificInfoFieldsFromDefaultParseResponse() throws Exception {
        ParseResult result = new ParseResult();
        result.document.documentInfo.invoiceNumber = "23442000000000130159";
        result.document.specificInfo.redEInvoice.originalInvoiceCode = "23442000000000130159";
        result.document.specificInfo.redEInvoice.creditNoteNumber = "CN202411270001";
        result.document.specificInfo.redEInvoice.creditNoteUuid = "UUID-SHOULD-NOT-LEAK";

        when(invoiceParsingService.parse(any(), any(ParseRequestContext.class))).thenReturn(result);

        MockMultipartFile file = new MockMultipartFile("file", "sample.xml", MediaType.APPLICATION_XML_VALUE,
                "<Invoice/>".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/v1/einvoices/parse")
                        .file(file)
                        .param("sourceFormat", "AUTO")
                .param("templateId", "AUTO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoice.documentInfo.invoiceNumber").value("23442000000000130159"))
                .andExpect(jsonPath("$.invoice.validationToken").isString())
                .andExpect(jsonPath("$.invoice.specificInfo.redEInvoice.originalInvoiceCode").value("23442000000000130159"))
                .andExpect(jsonPath("$.invoice.specificInfo.redEInvoice.creditNoteNumber").value("CN202411270001"))
                .andExpect(jsonPath("$.invoice.specificInfo.redEInvoice.creditNoteUuid").doesNotExist())
                .andExpect(jsonPath("$.diagnostics").doesNotExist());
    }

    @Test
    void shouldHideInternalExceptionMessageFromPublicResponse() throws Exception {
        when(invoiceParsingService.parse(any(), any(ParseRequestContext.class)))
                .thenThrow(new IllegalStateException("sensitive-internal-detail"));

        MockMultipartFile file = new MockMultipartFile("file", "sample.xml", MediaType.APPLICATION_XML_VALUE,
                "<Invoice/>".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/v1/einvoices/parse")
                        .file(file)
                        .param("sourceFormat", "AUTO")
                        .param("templateId", "AUTO"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("服务内部处理失败，请稍后重试"));
    }
}
