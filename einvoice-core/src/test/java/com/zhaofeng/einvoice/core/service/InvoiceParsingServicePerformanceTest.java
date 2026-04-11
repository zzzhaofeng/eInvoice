package com.zhaofeng.einvoice.core.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.zhaofeng.einvoice.core.model.CompletenessReport;
import com.zhaofeng.einvoice.core.model.GenerationComplianceContext;
import com.zhaofeng.einvoice.core.model.InvoiceDocument;
import com.zhaofeng.einvoice.core.model.ParseRequestContext;
import com.zhaofeng.einvoice.core.model.ParseResult;
import com.zhaofeng.einvoice.core.model.SourceFormat;
import com.zhaofeng.einvoice.core.model.ValidationResult;
import com.zhaofeng.einvoice.core.model.ValidationScope;
import com.zhaofeng.einvoice.core.spec.SpecCatalog;

class InvoiceParsingServicePerformanceTest {

    @Test
    void shouldSkipCompletenessAndValidationWhenDiagnosticsAreDisabled() {
        SpecCatalog specCatalog = new SpecCatalog();
        CountingCompletenessAnalyzer completenessAnalyzer = new CountingCompletenessAnalyzer(specCatalog);
        CountingInvoiceValidationService validationService = new CountingInvoiceValidationService(specCatalog);
        InvoiceParsingService service = new InvoiceParsingService(specCatalog, completenessAnalyzer, validationService);

        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.fileName = "sample.xml";
        requestContext.requestedSourceFormat = SourceFormat.AUTO;
        requestContext.includeCompleteness = false;
        requestContext.includeValidation = false;

        ParseResult result = service.parse(sampleXml().getBytes(StandardCharsets.UTF_8), requestContext);

        assertThat(result.document.documentInfo.invoiceNumber).isEqualTo("23442000000000130159");
        assertThat(result.document.documentInfo.invoiceTypeCode).isEqualTo("02");
        assertThat(result.completeness).isNull();
        assertThat(result.validation).isNull();
        assertThat(completenessAnalyzer.invocationCount).isZero();
        assertThat(validationService.invocationCount).isZero();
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
                      </GoodsInfo>
                    </GoodsInfos>
                    <ptbh>PT001</ptbh>
                  </EInvoiceData>
                </EInvoice>
                """;
    }

    private static final class CountingCompletenessAnalyzer extends CompletenessAnalyzer {

        private int invocationCount;

        private CountingCompletenessAnalyzer(SpecCatalog specCatalog) {
            super(specCatalog);
        }

        @Override
        public CompletenessReport analyze(InvoiceDocument invoiceDocument) {
            invocationCount++;
            return super.analyze(invoiceDocument);
        }
    }

    private static final class CountingInvoiceValidationService extends InvoiceValidationService {

        private int invocationCount;

        private CountingInvoiceValidationService(SpecCatalog specCatalog) {
            super(specCatalog);
        }

        @Override
        public ValidationResult validate(InvoiceDocument invoiceDocument,
                GenerationComplianceContext generationComplianceContext,
                ValidationScope scope) {
            invocationCount++;
            return super.validate(invoiceDocument, generationComplianceContext, scope);
        }
    }
}
