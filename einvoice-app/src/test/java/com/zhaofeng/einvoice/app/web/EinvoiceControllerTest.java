package com.zhaofeng.einvoice.app.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.zhaofeng.einvoice.app.dto.PublicInvoiceView;
import com.zhaofeng.einvoice.app.support.PublicValidationContextCodec;
import com.zhaofeng.einvoice.app.testing.TestFontSupport;
import com.zhaofeng.einvoice.core.model.InvoiceDocument;
import com.zhaofeng.einvoice.core.model.SourceFormat;

@SpringBootTest
@AutoConfigureMockMvc
class EinvoiceControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void shouldParseXmlMultipart() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "sample.xml", MediaType.APPLICATION_XML_VALUE,
                sampleXml().getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/v1/einvoices/parse")
                        .file(file)
                        .param("sourceFormat", "AUTO")
                        .param("templateId", "AUTO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoice.documentInfo.invoiceNumber").value("23442000000000130159"))
                .andExpect(jsonPath("$.invoice.documentInfo.invoiceTypeName").value("数字化电子发票（普通发票）"))
                .andExpect(jsonPath("$.invoice.validationToken").isString())
                .andExpect(jsonPath("$.invoice.documentInfo.qrInfo.version").value("01"))
                .andExpect(jsonPath("$.invoice.documentInfo.qrInfo.invoiceTypeCode").value("32"))
                .andExpect(jsonPath("$.invoice.documentInfo.qrInfo.invoiceNumber").value("23442000000000130159"))
                .andExpect(jsonPath("$.invoice.documentInfo.qrInfo.rawPayload").doesNotExist())
                .andExpect(jsonPath("$.invoice.documentInfo.qrInfo.checksum").doesNotExist())
                .andExpect(jsonPath("$.invoice.documentInfo.qrInfo.crc").doesNotExist())
                .andExpect(jsonPath("$.diagnostics").doesNotExist());
    }

    @Test
    void shouldIncludeDiagnosticsWhenRequested() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "sample.xml", MediaType.APPLICATION_XML_VALUE,
                sampleXml().getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/v1/einvoices/parse")
                        .file(file)
                        .param("sourceFormat", "AUTO")
                        .param("templateId", "AUTO")
                        .param("includeDiagnostics", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoice.documentInfo.invoiceNumber").value("23442000000000130159"))
                .andExpect(jsonPath("$.diagnostics.metadata.detectedSourceFormat").value("XML"))
                .andExpect(jsonPath("$.diagnostics.completeness.presentCount").isNumber())
                .andExpect(jsonPath("$.diagnostics.validation.scope").value("DOCUMENT_ONLY"));
    }

    @Test
    void shouldValidateDocumentJson() throws Exception {
        String payload = """
                {
                  "scope": "DOCUMENT_ONLY",
                  "document": {
                    "documentInfo": {
                      "invoiceNumber": "23442000000000130159",
                      "invoiceTypeName": "电子发票（普通发票）"
                    },
                    "seller": {
                      "name": "SELLER LTD",
                      "taxId": "91440000SELLER0001"
                    },
                    "buyer": {
                      "name": "BUYER LTD"
                    },
                    "totals": {
                      "amountExcludingTax": 100.00,
                      "taxAmount": 13.00,
                      "amountIncludingTax": 113.00
                    },
                    "remarks": {
                      "drawer": "Drawer A"
                    },
                    "parseMetadata": {
                      "sourceFormat": "XML",
                      "detectedSourceFormat": "XML"
                    }
                  }
                }
                """;

        mockMvc.perform(post("/api/v1/einvoices/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scope").value("DOCUMENT_ONLY"))
                .andExpect(jsonPath("$.executedRuleCount").isNumber())
                .andExpect(jsonPath("$.passed").isBoolean());
    }

    @Test
    void shouldValidatePublicInvoiceJson() throws Exception {
        ObjectNode invoiceNode = (ObjectNode) objectMapper.readTree("""
                {
                  "documentInfo": {
                    "invoiceNumber": "23442000000000130159",
                    "invoiceTypeName": "电子发票（普通发票）"
                  },
                  "seller": {
                    "name": "SELLER LTD",
                    "taxId": "91440000SELLER0001"
                  },
                  "buyer": {
                    "name": "BUYER LTD"
                  },
                  "totals": {
                    "amountExcludingTax": 100.00,
                    "taxAmount": 13.00,
                    "amountIncludingTax": 113.00
                  },
                  "remarks": {
                    "drawer": "Drawer A"
                  }
                }
                """);
        invoiceNode.put("validationToken", buildValidationToken(invoiceNode, SourceFormat.XML));
        String payload = objectMapper.writeValueAsString(objectMapper.createObjectNode()
                .put("scope", "DOCUMENT_ONLY")
                .set("invoice", invoiceNode));

        mockMvc.perform(post("/api/v1/einvoices/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scope").value("DOCUMENT_ONLY"))
                .andExpect(jsonPath("$.executedRuleCount").isNumber())
                .andExpect(jsonPath("$.passed").isBoolean());
    }

    @Test
    void shouldRejectPublicInvoiceValidationWithoutValidationToken() throws Exception {
        String payload = """
                {
                  "scope": "DOCUMENT_ONLY",
                  "invoice": {
                    "documentInfo": {
                      "invoiceNumber": "23442000000000130159"
                    }
                  }
                }
                """;

        mockMvc.perform(post("/api/v1/einvoices/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("公开票面校验必须提供 validationToken"));
    }

    @Test
    void shouldRejectTamperedPublicInvoiceValidationToken() throws Exception {
        ObjectNode invoiceNode = (ObjectNode) objectMapper.readTree("""
                {
                  "documentInfo": {
                    "invoiceNumber": "23442000000000130159",
                    "invoiceTypeName": "电子发票（普通发票）"
                  },
                  "seller": {
                    "name": "SELLER LTD"
                  },
                  "buyer": {
                    "name": "BUYER LTD"
                  },
                  "totals": {
                    "amountExcludingTax": 100.00,
                    "taxAmount": 13.00,
                    "amountIncludingTax": 113.00
                  }
                }
                """);
        invoiceNode.put("validationToken", buildValidationToken(invoiceNode, SourceFormat.XML));
        invoiceNode.with("documentInfo").put("invoiceNumber", "99999999999999999999");

        String payload = objectMapper.writeValueAsString(objectMapper.createObjectNode()
                .put("scope", "DOCUMENT_ONLY")
                .set("invoice", invoiceNode));

        mockMvc.perform(post("/api/v1/einvoices/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("validationToken 与当前 invoice 内容不匹配，请重新调用 /parse 获取最新结果"));
    }

    @Test
    void shouldKeepValidationResultEquivalentWhenReusingParseInvoice() throws Exception {
        MockMultipartFile publicFile = new MockMultipartFile("file", "sample.xml", MediaType.APPLICATION_XML_VALUE,
                sampleXml().getBytes(StandardCharsets.UTF_8));
        MvcResult publicParseResult = mockMvc.perform(multipart("/api/v1/einvoices/parse")
                        .file(publicFile)
                        .param("sourceFormat", "AUTO")
                        .param("templateId", "AUTO"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode publicParseBody = objectMapper
                .readTree(publicParseResult.getResponse().getContentAsString(StandardCharsets.UTF_8));

        MockMultipartFile diagnosticsFile = new MockMultipartFile("file", "sample.xml", MediaType.APPLICATION_XML_VALUE,
                sampleXml().getBytes(StandardCharsets.UTF_8));
        MvcResult diagnosticsParseResult = mockMvc.perform(multipart("/api/v1/einvoices/parse")
                        .file(diagnosticsFile)
                        .param("sourceFormat", "AUTO")
                        .param("templateId", "AUTO")
                        .param("includeDiagnostics", "true"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode diagnosticsParseBody = objectMapper
                .readTree(diagnosticsParseResult.getResponse().getContentAsString(StandardCharsets.UTF_8));

        String invoicePayload = objectMapper.writeValueAsString(objectMapper.createObjectNode()
                .put("scope", "DOCUMENT_ONLY")
                .set("invoice", publicParseBody.path("invoice")));
        String documentPayload = objectMapper.writeValueAsString(objectMapper.createObjectNode()
                .put("scope", "DOCUMENT_ONLY")
                .set("document", diagnosticsParseBody.path("diagnostics").path("document")));

        JsonNode invoiceValidation = objectMapper.readTree(mockMvc.perform(post("/api/v1/einvoices/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invoicePayload))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8));
        JsonNode documentValidation = objectMapper.readTree(mockMvc.perform(post("/api/v1/einvoices/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(documentPayload))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8));

        org.assertj.core.api.Assertions.assertThat(invoiceValidation).isEqualTo(documentValidation);
    }

    @Test
    void shouldRejectValidationRequestWithoutInvoiceOrDocument() throws Exception {
        mockMvc.perform(post("/api/v1/einvoices/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scope\":\"DOCUMENT_ONLY\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("校验请求必须提供 document 或 invoice"));
    }

    @Test
    void shouldRejectSourceFormatMismatch() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "sample.xml", MediaType.APPLICATION_XML_VALUE,
                sampleXml().getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/v1/einvoices/parse")
                        .file(file)
                        .param("sourceFormat", "OFD")
                        .param("templateId", "AUTO"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("请求的来源格式与识别出的文件格式不一致"));
    }

    @Test
    void shouldParsePdfMultipart() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "sample.pdf", MediaType.APPLICATION_PDF_VALUE,
                samplePdf());

        mockMvc.perform(multipart("/api/v1/einvoices/parse")
                        .file(file)
                        .param("sourceFormat", "AUTO")
                        .param("templateId", "AUTO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoice.documentInfo.invoiceNumber").value("23442000000000130159"))
                .andExpect(jsonPath("$.invoice.lineItems[0].name").value("咨询服务"))
                .andExpect(jsonPath("$.diagnostics").doesNotExist());
    }

    private byte[] samplePdf() throws Exception {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            document.addPage(page);
            PDType0Font font = TestFontSupport.loadChineseFont(document);
            try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                float y = 760;
                for (String line : new String[] {
                        "电子发票（普通发票）",
                        "发票号码 23442000000000130159",
                        "开票日期 2024年11月26日",
                        "销售方名称 SELLER LTD",
                        "销售方统一社会信用代码/纳税人识别号 91440000SELLER0001",
                        "购买方名称 BUYER LTD",
                        "购买方统一社会信用代码/纳税人识别号 91310000BUYER00001",
                        "项目名称",
                        "*咨询服务 型号A 项 1 100.00 100.00 13% 13.00",
                        "合计 100.00",
                        "税额 13.00",
                        "价税合计（大写）壹佰壹拾叁圆整",
                        "价税合计（小写）113.00",
                        "收款人 PayeeA",
                        "复核人 ReviewerA",
                        "开票人 DrawerA"
                }) {
                    TestFontSupport.writeMixedText(contentStream, font, 12, 40, y, line);
                    y -= 18;
                }
            }
            document.save(outputStream);
            return outputStream.toByteArray();
        }
    }

    private String buildValidationToken(ObjectNode invoiceNode, SourceFormat sourceFormat) throws Exception {
        PublicInvoiceView publicInvoice = objectMapper.treeToValue(invoiceNode, PublicInvoiceView.class);
        InvoiceDocument invoiceDocument = objectMapper.treeToValue(invoiceNode, InvoiceDocument.class);
        invoiceDocument.parseMetadata.sourceFormat = sourceFormat.name();
        invoiceDocument.parseMetadata.detectedSourceFormat = sourceFormat;
        invoiceDocument.documentInfo.sourceFormat = sourceFormat.name();
        return PublicValidationContextCodec.encode(invoiceDocument, publicInvoice, objectMapper, "dev-only-change-me");
    }

    private String sampleXml() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <EInvoice>
                  <EInvoiceData>
                    <InvoiceNumber>23442000000000130159</InvoiceNumber>
                    <IssueTime>2024-11-26 10:11:12</IssueTime>
                    <InvoiceType>02</InvoiceType>
                    <InvoiceTitle>电子发票（普通发票）</InvoiceTitle>
                    <BuyerName>BUYER LTD</BuyerName>
                    <BuyerTaxID>91310000BUYER00001</BuyerTaxID>
                    <SellerName>SELLER LTD</SellerName>
                    <SellerTaxID>91440000SELLER0001</SellerTaxID>
                    <TaxExclusiveTotalAmount>100.00</TaxExclusiveTotalAmount>
                    <TaxTotalAmount>13.00</TaxTotalAmount>
                    <TaxInclusiveTotalAmount>113.00</TaxInclusiveTotalAmount>
                    <PriceTaxTotalAmountUpper>壹佰壹拾叁圆整</PriceTaxTotalAmountUpper>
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
                    <AdditionalInformation>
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
                      <TaxBureauName>国家税务总局广东省税务局</TaxBureauName>
                    </TaxSupervisionInfo>
                    <ptbh>PT001</ptbh>
                  </EInvoiceData>
                </EInvoice>
                """;
    }
}

