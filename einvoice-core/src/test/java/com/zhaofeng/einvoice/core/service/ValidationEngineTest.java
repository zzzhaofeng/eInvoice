package com.zhaofeng.einvoice.core.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.zhaofeng.einvoice.core.model.GenerationComplianceContext;
import com.zhaofeng.einvoice.core.model.InvoiceDocument;
import com.zhaofeng.einvoice.core.model.SourceFormat;
import com.zhaofeng.einvoice.core.model.ValidationResult;
import com.zhaofeng.einvoice.core.model.ValidationScope;
import com.zhaofeng.einvoice.core.spec.SpecCatalog;
import com.zhaofeng.einvoice.core.support.FieldPathAccessor;
import com.zhaofeng.einvoice.core.support.QrSupport;

class ValidationEngineTest {

    private final SpecCatalog specCatalog = new SpecCatalog();
    private final ValidationEngine validationEngine = new ValidationEngine(specCatalog);

    @Test
    void shouldReportFormatAndLineItemViolations() {
        InvoiceDocument document = baseDocument();
        document.documentInfo.issueDate = "2024/13/40";
        document.documentInfo.invoiceTypeCode = "99";
        document.documentInfo.redBlueFlag = "2";
        document.seller.taxId = "abc";
        document.buyer.naturalPersonFlag = "Y";
        document.buyer.name = "张三";

        document.lineItems.clear();
        document.lineItems.add(lineItem("1", "2.00", "50.00", "120.00", "13.00"));
        document.lineItems.add(lineItem("3", null, "10.00", "10.00", "0.00"));

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.passed).isFalse();
        assertThat(result.skippedRuleCount).isGreaterThanOrEqualTo(0);
        assertThat(result.findings).extracting(finding -> finding.ruleId)
                .contains(
                        "issue-date-format",
                        "invoice-type-code-range",
                        "red-blue-flag-range",
                        "tax-id-format",
                        "natural-person-buyer-name-suffix",
                        "line-item-amount-sum",
                        "line-item-amount-formula",
                        "line-item-quantity-price-pair",
                        "serial-number-increment");
    }

    @Test
    void shouldReportSpecialInvoiceAndAmountBalanceViolations() {
        InvoiceDocument document = baseDocument();
        document.documentInfo.invoiceTypeCode = "01";
        document.documentInfo.invoiceTypeName = "增值税专用发票";
        document.buyer.taxId = null;
        document.totals.amountExcludingTax = new BigDecimal("100.00");
        document.totals.taxAmount = new BigDecimal("13.00");
        document.totals.amountIncludingTax = new BigDecimal("112.00");

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.passed).isFalse();
        assertThat(result.findings).extracting(finding -> finding.ruleId)
                .contains("amount-balance", "buyer-tax-id-required-for-special");
    }

    @Test
    void shouldAcceptStructuredXmlVersion035ForParsedXmlDocuments() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.parserVersion = "test-parser";
        document.parseMetadata.xmlVersion = "0.35";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "xml-version-v4-035".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldAcceptStructuredXmlVersion035WithWhitespace() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.parserVersion = "test-parser";
        document.parseMetadata.xmlVersion = "0. 35";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "xml-version-v4-035".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldReportStructuredXmlVersionViolationForParsedXmlDocuments() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.parserVersion = "test-parser";
        document.parseMetadata.xmlVersion = "0.34";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "xml-version-v4-035".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey)
                .containsExactly("parseMetadata");
    }

    @Test
    void shouldSkipStructuredXmlVersionRuleForExternalJsonValidationRequests() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.xmlVersion = "0.34";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "xml-version-v4-035".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldApplyStructuredXmlVersionRuleToEmbeddedXmlOfdDocuments() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.sourceFormat = SourceFormat.OFD.name();
        document.parseMetadata.detectedSourceFormat = SourceFormat.OFD;
        document.parseMetadata.ofdParseStrategy = "embedded-xml";
        document.parseMetadata.extractionMode = "ofd-embedded-xml";
        document.parseMetadata.parserVersion = "test-parser";
        document.parseMetadata.xmlVersion = "0.34";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "xml-version-v4-035".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey)
                .containsExactly("parseMetadata");
    }

    @Test
    void shouldReportPartyContactFieldLengthViolations() {
        InvoiceDocument document = baseDocument();
        document.seller.name = "S".repeat(301);
        document.seller.address = "A".repeat(301);
        document.seller.phone = "1".repeat(61);
        document.seller.bankName = "B".repeat(121);
        document.seller.bankAccount = "2".repeat(51);
        document.buyer.name = "C".repeat(301);
        document.buyer.address = "D".repeat(301);
        document.buyer.phone = "3".repeat(61);
        document.buyer.bankName = "E".repeat(121);
        document.buyer.bankAccount = "4".repeat(51);

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "party-contact-field-length".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey)
                .containsExactlyInAnyOrder(
                        "seller.name",
                        "seller.address",
                        "seller.phone",
                        "seller.bankName",
                        "seller.bankAccount",
                        "buyer.name",
                        "buyer.address",
                        "buyer.phone",
                        "buyer.bankName",
                        "buyer.bankAccount");
    }

    @Test
    void shouldAcceptPartyContactFieldsAtSpecBoundary() {
        InvoiceDocument document = baseDocument();
        document.seller.name = "S".repeat(300);
        document.seller.address = "A".repeat(300);
        document.seller.phone = "1".repeat(60);
        document.seller.bankName = "B".repeat(120);
        document.seller.bankAccount = "2".repeat(50);
        document.buyer.name = "C".repeat(300);
        document.buyer.address = "D".repeat(300);
        document.buyer.phone = "3".repeat(60);
        document.buyer.bankName = "E".repeat(120);
        document.buyer.bankAccount = "4".repeat(50);

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "party-contact-field-length".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldReportPlatformNumberFieldLengthViolation() {
        InvoiceDocument document = baseDocument();
        document.documentInfo.platformNumber = "P".repeat(21);

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "platform-number-field-length".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey)
                .containsExactly("documentInfo.platformNumber");
    }

    @Test
    void shouldAcceptPlatformNumberFieldLengthAtSpecBoundary() {
        InvoiceDocument document = baseDocument();
        document.documentInfo.platformNumber = "P".repeat(20);

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "platform-number-field-length".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldReportConstructionServiceFieldFormatViolations() {
        InvoiceDocument document = baseDocument();
        document.specificInfo.constructionServices.occurredSite = "地".repeat(121);
        document.specificInfo.constructionServices.itemName = "项".repeat(81);
        document.specificInfo.constructionServices.landValueAddedTaxProjectNumber = "1".repeat(17);
        document.specificInfo.constructionServices.crossRegionIdentifier = "YN";
        InvoiceDocument.ConstructionServiceDetail detail = new InvoiceDocument.ConstructionServiceDetail();
        detail.occurredSite = "地".repeat(121);
        detail.itemName = "项".repeat(81);
        document.specificInfo.constructionServices.details.add(detail);

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "construction-service-field-format".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey)
                .containsExactlyInAnyOrder(
                        "specificInfo.constructionServices.occurredSite",
                        "specificInfo.constructionServices.itemName",
                        "specificInfo.constructionServices.landValueAddedTaxProjectNumber",
                        "specificInfo.constructionServices.crossRegionIdentifier",
                        "specificInfo.constructionServices.details.occurredSite",
                        "specificInfo.constructionServices.details.itemName");
    }

    @Test
    void shouldAcceptConstructionServiceFieldFormatAtSpecBoundary() {
        InvoiceDocument document = baseDocument();
        document.specificInfo.constructionServices.occurredSite = "地".repeat(120);
        document.specificInfo.constructionServices.itemName = "项".repeat(80);
        document.specificInfo.constructionServices.landValueAddedTaxProjectNumber = "1".repeat(16);
        document.specificInfo.constructionServices.crossRegionIdentifier = "Y";
        InvoiceDocument.ConstructionServiceDetail detail = new InvoiceDocument.ConstructionServiceDetail();
        detail.occurredSite = "地".repeat(120);
        detail.itemName = "项".repeat(80);
        document.specificInfo.constructionServices.details.add(detail);

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "construction-service-field-format".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldReportLineItemFieldFormatAndDictionaryViolations() {
        InvoiceDocument document = baseDocument();
        InvoiceDocument.LineItem lineItem = document.lineItems.get(0);
        lineItem.serialNumber = "000000001";
        lineItem.name = "N".repeat(601);
        lineItem.model = "M".repeat(151);
        lineItem.unit = "U".repeat(301);
        lineItem.amount = new BigDecimal("1.234");
        lineItem.taxRate = new BigDecimal("0.1234567");
        lineItem.taxAmount = new BigDecimal("0.123");
        lineItem.amountIncludingTax = new BigDecimal("1.234");
        lineItem.taxClassificationCode = "1".repeat(20);
        lineItem.correspondingBlueLineNumber = "123456789";
        lineItem.lineNature = "03";
        lineItem.preferentialPolicyFlag = "19";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "line-item-field-format".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey)
                .containsExactlyInAnyOrder(
                        "lineItems[0].serialNumber",
                        "lineItems[0].name",
                        "lineItems[0].model",
                        "lineItems[0].unit",
                        "lineItems[0].amount",
                        "lineItems[0].taxRate",
                        "lineItems[0].taxAmount",
                        "lineItems[0].amountIncludingTax",
                        "lineItems[0].taxClassificationCode",
                        "lineItems[0].correspondingBlueLineNumber");
        assertThat(result.findings)
                .filteredOn(finding -> "line-item-dictionary".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey)
                .containsExactlyInAnyOrder(
                        "lineItems[0].lineNature",
                        "lineItems[0].preferentialPolicyFlag");
    }

    @Test
    void shouldAcceptLineItemFieldFormatAndDictionaryAtSpecBoundary() {
        InvoiceDocument document = baseDocument();
        InvoiceDocument.LineItem lineItem = document.lineItems.get(0);
        lineItem.serialNumber = "12345678";
        lineItem.name = "N".repeat(600);
        lineItem.model = "M".repeat(150);
        lineItem.unit = "U".repeat(300);
        lineItem.amount = new BigDecimal("100.0000");
        lineItem.taxRate = new BigDecimal("0.130000");
        lineItem.taxAmount = new BigDecimal("13.000000");
        lineItem.amountIncludingTax = new BigDecimal("113.0000");
        lineItem.taxClassificationCode = "1".repeat(19);
        lineItem.correspondingBlueLineNumber = "12345678";
        lineItem.lineNature = "02";
        lineItem.preferentialPolicyFlag = "18";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "line-item-field-format".equals(finding.ruleId)
                        || "line-item-dictionary".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldReportLineItemAmountSumMismatch() {
        InvoiceDocument document = baseDocument();
        document.lineItems.clear();
        document.lineItems.add(lineItem("1", "1.00", "90.00", "90.00", "13.00"));
        document.totals.amountExcludingTax = new BigDecimal("100.00");
        document.totals.taxAmount = new BigDecimal("13.00");
        document.totals.amountIncludingTax = new BigDecimal("113.00");

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "line-item-amount-sum".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey, finding -> finding.severity)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("totals.amountExcludingTax", "ERROR"));
    }

    @Test
    void shouldWarnWhenLineItemTaxFormulaMismatch() {
        InvoiceDocument document = baseDocument();
        document.lineItems.get(0).taxRate = new BigDecimal("0.13");
        document.lineItems.get(0).taxRateDisplay = "13%";
        document.lineItems.get(0).taxAmount = new BigDecimal("20.00");
        document.totals.taxAmount = new BigDecimal("20.00");
        document.totals.amountIncludingTax = new BigDecimal("120.00");

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "line-item-tax-formula".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey, finding -> finding.severity)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("lineItems[0].taxAmount", "WARN"));
    }

    @Test
    void shouldWarnWhenLineItemTaxCalculationSumMismatch() {
        InvoiceDocument document = baseDocument();
        document.lineItems.get(0).taxRate = new BigDecimal("0.13");
        document.lineItems.get(0).taxRateDisplay = "13%";
        document.lineItems.get(0).taxAmount = new BigDecimal("20.00");
        document.totals.taxAmount = new BigDecimal("20.00");
        document.totals.amountIncludingTax = new BigDecimal("120.00");

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "line-item-tax-calculation-sum".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey, finding -> finding.severity)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("totals.taxAmount", "WARN"));
        assertThat(result.findings).extracting(finding -> finding.ruleId)
                .doesNotContain("line-item-tax-sum");
    }

    @Test
    void shouldTreatGeneralOrSpecialVatCodeAsSpecialInvoiceSignal() {
        InvoiceDocument document = baseDocument();
        document.documentInfo.invoiceTypeCode = null;
        document.documentInfo.invoiceTypeName = null;
        document.documentInfo.generalOrSpecialVatCode = "01";
        document.documentInfo.generalOrSpecialVatName = "增值税专用发票";
        document.documentInfo.title = "电子发票（增值税专用发票）";
        document.buyer.taxId = null;

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings).extracting(finding -> finding.ruleId)
                .contains("buyer-tax-id-required-for-special");
    }

    @Test
    void shouldAllowValidHeaderInvoiceTypeDictionaryValues() {
        InvoiceDocument document = baseDocument();
        document.documentInfo.invoiceTypeCode = null;
        document.documentInfo.invoiceTypeName = "铁路电子客票";
        document.documentInfo.title = "电子发票（铁路电子客票）";
        document.documentInfo.eInvoiceTypeCode = "01";
        document.documentInfo.eInvoiceTypeName = "电子发票";
        document.documentInfo.generalOrSpecialVatCode = "05";
        document.documentInfo.generalOrSpecialVatName = "铁路电子客票";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "header-invoice-type-dictionary".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldReportHeaderInvoiceTypeDictionaryViolations() {
        InvoiceDocument document = baseDocument();
        document.documentInfo.invoiceTypeCode = null;
        document.documentInfo.eInvoiceTypeCode = "01";
        document.documentInfo.eInvoiceTypeName = "机动车销售电子统一发票";
        document.documentInfo.generalOrSpecialVatCode = "05";
        document.documentInfo.generalOrSpecialVatName = null;

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "header-invoice-type-dictionary".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey)
                .contains("documentInfo.eInvoiceTypeName", "documentInfo.generalOrSpecialVatName");
    }

    @Test
    void shouldTreatRailwayHeaderTypeAsSpecificInvoiceSignal() {
        InvoiceDocument invalidDocument = baseDocument();
        invalidDocument.documentInfo.invoiceTypeCode = null;
        invalidDocument.documentInfo.invoiceTypeName = "普通发票";
        invalidDocument.documentInfo.title = "电子发票（普通发票）";
        invalidDocument.documentInfo.generalOrSpecialVatCode = "05";
        invalidDocument.documentInfo.generalOrSpecialVatName = "铁路电子客票";

        ValidationResult invalidResult = validationEngine.validate(invalidDocument, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(invalidResult.findings)
                .filteredOn(finding -> "specific-element-type-match".equals(finding.ruleId))
                .extracting(finding -> finding.message)
                .anyMatch(message -> message.contains("铁路电子客票"));

        InvoiceDocument validDocument = baseDocument();
        validDocument.documentInfo.invoiceTypeCode = null;
        validDocument.documentInfo.invoiceTypeName = "铁路电子客票";
        validDocument.documentInfo.title = "电子发票（铁路电子客票）";
        validDocument.documentInfo.generalOrSpecialVatCode = "05";
        validDocument.documentInfo.generalOrSpecialVatName = "铁路电子客票";

        ValidationResult validResult = validationEngine.validate(validDocument, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(validResult.findings)
                .filteredOn(finding -> "specific-element-type-match".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldTreatCivilAviationHeaderTypeAsSpecificInvoiceSignal() {
        InvoiceDocument invalidDocument = baseDocument();
        invalidDocument.documentInfo.invoiceTypeCode = null;
        invalidDocument.documentInfo.invoiceTypeName = "普通发票";
        invalidDocument.documentInfo.title = "电子发票（普通发票）";
        invalidDocument.documentInfo.generalOrSpecialVatCode = "06";
        invalidDocument.documentInfo.generalOrSpecialVatName = "航空运输客票电子行程单";

        ValidationResult invalidResult = validationEngine.validate(invalidDocument, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(invalidResult.findings)
                .filteredOn(finding -> "specific-element-type-match".equals(finding.ruleId))
                .extracting(finding -> finding.message)
                .anyMatch(message -> message.contains("航空运输客票电子行程单"));
    }

    @Test
    void shouldReportRedInvoiceAndVehicleTaxViolations() {
        InvoiceDocument document = baseDocument();
        document.specificInfo.redEInvoice.creditNoteNumber = "CN202411270001";
        document.totals.amountExcludingTax = new BigDecimal("100.00");
        document.totals.taxAmount = new BigDecimal("13.00");
        document.totals.amountIncludingTax = new BigDecimal("113.00");
        document.lineItems.clear();
        document.lineItems.add(lineItem("1", "1.00", "100.00", "100.00", "13.00"));
        document.specificInfo.taxationOfVehicleAndVesselUseTax.amount = new BigDecimal("100.00");
        document.specificInfo.taxationOfVehicleAndVesselUseTax.lateFeeAmount = new BigDecimal("5.00");
        document.specificInfo.taxationOfVehicleAndVesselUseTax.totalAmount = new BigDecimal("104.00");

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.passed).isFalse();
        assertThat(result.findings).extracting(finding -> finding.ruleId)
                .contains("red-invoice-core-fields", "red-invoice-negative-amount", "vehicle-vessel-tax-total-balance");
    }

    @Test
    void shouldReportRedInvoiceFieldLengthViolations() {
        InvoiceDocument document = redInvoiceDocument();
        document.specificInfo.redEInvoice.originalInvoiceCode = "1".repeat(21);
        document.specificInfo.redEInvoice.creditNoteNumber = "2".repeat(21);

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "red-invoice-field-length".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey)
                .containsExactlyInAnyOrder(
                        "specificInfo.redEInvoice.originalInvoiceCode",
                        "specificInfo.redEInvoice.creditNoteNumber");
    }

    @Test
    void shouldAcceptRedInvoiceFieldLengthAtSpecBoundary() {
        InvoiceDocument document = redInvoiceDocument();
        document.specificInfo.redEInvoice.originalInvoiceCode = "1".repeat(20);
        document.specificInfo.redEInvoice.creditNoteNumber = "2".repeat(20);

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "red-invoice-field-length".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldReportSpecificElementTypeMismatch() {
        InvoiceDocument document = baseDocument();
        document.specificInfo.differentialTaxation.deduction = new BigDecimal("10.00");
        document.specificInfo.differentialTaxation.salesIncludingTax = new BigDecimal("113.00");

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings).extracting(finding -> finding.ruleId)
                .contains("specific-element-type-match");
    }

    @Test
    void shouldWarnWhenVisibleLabelIsMissingOrHiddenLabelIsDisplayed() {
        InvoiceDocument visibleLabelDocument = baseDocument();
        visibleLabelDocument.specificInfo.differentialTaxation.deduction = new BigDecimal("10.00");
        visibleLabelDocument.specificInfo.differentialTaxation.salesIncludingTax = new BigDecimal("113.00");

        ValidationResult visibleLabelResult = validationEngine.validate(visibleLabelDocument, null,
                ValidationScope.DOCUMENT_ONLY);

        assertThat(visibleLabelResult.findings).extracting(finding -> finding.ruleId)
                .contains("label-rule");

        InvoiceDocument hiddenLabelDocument = baseDocument();
        hiddenLabelDocument.documentInfo.label = invoiceTypeTag("tobacco");
        hiddenLabelDocument.specificInfo.raw.put("Tobacco", Map.of("flag", "Y"));

        ValidationResult hiddenLabelResult = validationEngine.validate(hiddenLabelDocument, null,
                ValidationScope.DOCUMENT_ONLY);

        assertThat(hiddenLabelResult.findings)
                .filteredOn(finding -> "label-rule".equals(finding.ruleId))
                .extracting(finding -> finding.message)
                .anyMatch(message -> message.contains("隐性标签"));
    }

    @Test
    void shouldAcceptNormativeAgriculturalSaleLabelText() {
        InvoiceDocument document = baseDocument();
        document.documentInfo.label = "自产农产票销售";
        document.documentInfo.invoiceTypeName = "自产农产品销售发票";
        document.specificInfo.raw.put("AgriculturalProductsSales", Map.of("flag", "Y"));

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "label-rule".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldApplyConditionalLabelRuleForTollInvoices() {
        InvoiceDocument taxableTollDocument = baseDocument();
        taxableTollDocument.documentInfo.invoiceTypeName = "通行费发票";
        taxableTollDocument.documentInfo.title = "电子发票（通行费发票）";
        taxableTollDocument.lineItems.clear();

        InvoiceDocument.LineItem taxableLineItem = lineItem("1", null, null, "100.00", "9.00");
        taxableLineItem.plateNumber = "粤B12345";
        taxableLineItem.vehicleType = "1类客车";
        taxableLineItem.travelDateStart = "2024-11-26";
        taxableLineItem.travelDateEnd = "2024-11-27";
        taxableLineItem.taxRateDisplay = "9%";
        taxableTollDocument.lineItems.add(taxableLineItem);

        ValidationResult taxableResult = validationEngine.validate(taxableTollDocument, null,
                ValidationScope.DOCUMENT_ONLY);

        assertThat(taxableResult.findings)
                .filteredOn(finding -> "label-rule".equals(finding.ruleId))
                .extracting(finding -> finding.message)
                .anyMatch(message -> message.contains("通行费发票") && message.contains("通行费"));

        InvoiceDocument nonTaxTollDocument = baseDocument();
        nonTaxTollDocument.documentInfo.invoiceTypeName = "通行费发票";
        nonTaxTollDocument.documentInfo.title = "电子发票（通行费发票）";
        nonTaxTollDocument.totals.taxAmount = null;
        nonTaxTollDocument.totals.amountIncludingTax = new BigDecimal("100.00");
        nonTaxTollDocument.totals.specialTaxRateDescription = "不征税";
        nonTaxTollDocument.lineItems.clear();

        InvoiceDocument.LineItem nonTaxLineItem = lineItem("1", null, null, "100.00", null);
        nonTaxLineItem.plateNumber = "粤B12345";
        nonTaxLineItem.vehicleType = "1类客车";
        nonTaxLineItem.travelDateStart = "2024-11-26";
        nonTaxLineItem.travelDateEnd = "2024-11-27";
        nonTaxLineItem.taxRateDisplay = "不征税";
        nonTaxTollDocument.lineItems.add(nonTaxLineItem);

        ValidationResult nonTaxResult = validationEngine.validate(nonTaxTollDocument, null,
                ValidationScope.DOCUMENT_ONLY);

        assertThat(nonTaxResult.findings)
                .filteredOn(finding -> "label-rule".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldWarnWhenVehicleVesselTaxLabelIsMissing() {
        InvoiceDocument document = baseDocument();
        document.documentInfo.invoiceTypeName = "代收车船税发票";
        document.specificInfo.taxationOfVehicleAndVesselUseTax.policyNo = "POLICY-001";
        document.specificInfo.taxationOfVehicleAndVesselUseTax.classNo = "粤B12345";
        document.specificInfo.taxationOfVehicleAndVesselUseTax.amount = new BigDecimal("100.00");
        document.specificInfo.taxationOfVehicleAndVesselUseTax.lateFeeAmount = new BigDecimal("5.00");
        document.specificInfo.taxationOfVehicleAndVesselUseTax.totalAmount = new BigDecimal("105.00");

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "label-rule".equals(finding.ruleId))
                .extracting(finding -> finding.message)
                .anyMatch(message -> message.contains("代收车船税发票") && message.contains("代收车船税"));
    }

    @Test
    void shouldWarnWhenRealEstateSaleLabelIsMissing() {
        InvoiceDocument document = baseDocument();
        document.documentInfo.invoiceTypeName = "不动产销售服务发票";
        document.specificInfo.realEstateSales.realEstateAddress = "深圳市南山区科技园1号";
        document.specificInfo.realEstateSales.landValueAddedTaxProjectNumber = "LVAT-001";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "label-rule".equals(finding.ruleId))
                .extracting(finding -> finding.message)
                .anyMatch(message -> message.contains("不动产销售服务发票") && message.contains("不动产销售服务"));
    }

    @Test
    void shouldWarnWhenRealEstateLeaseLabelIsMissing() {
        InvoiceDocument document = baseDocument();
        document.documentInfo.invoiceTypeName = "不动产经营租赁服务发票";
        document.specificInfo.realEstateLease.realEstateAddress = "深圳市南山区科技园1号";
        document.specificInfo.realEstateLease.leaseTermBeginsAndEnds = "2024-01-01 2024-12-31";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "label-rule".equals(finding.ruleId))
                .extracting(finding -> finding.message)
                .anyMatch(message -> message.contains("不动产经营租赁服务发票") && message.contains("不动产经营租赁服务"));
    }

    @Test
    void shouldReportRealEstateLeaseFieldFormatViolations() {
        InvoiceDocument document = baseDocument();
        document.documentInfo.invoiceTypeName = "不动产经营租赁服务发票";
        document.specificInfo.realEstateLease.realEstateWarrantNumber = "A".repeat(29);
        document.specificInfo.realEstateLease.realEstateAddress = "地".repeat(121);
        document.specificInfo.realEstateLease.leaseTermBeginsAndEnds = "2024/01/01至2024/12/31";
        document.specificInfo.realEstateLease.crossRegionIdentifier = "YN";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "real-estate-lease-field-format".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey)
                .contains(
                        "specificInfo.realEstateLease.realEstateWarrantNumber",
                        "specificInfo.realEstateLease.realEstateAddress",
                        "specificInfo.realEstateLease.leaseTermBeginsAndEnds",
                        "specificInfo.realEstateLease.crossRegionIdentifier");
    }

    @Test
    void shouldAcceptRealEstateLeaseFieldFormatAtSpecBoundary() {
        InvoiceDocument document = baseDocument();
        document.documentInfo.invoiceTypeName = "不动产经营租赁服务发票";
        document.specificInfo.realEstateLease.realEstateWarrantNumber = "A".repeat(28);
        document.specificInfo.realEstateLease.realEstateAddress = "地".repeat(120);
        document.specificInfo.realEstateLease.leaseTermBeginsAndEnds = "2024-01-01 2024-12-31";
        document.specificInfo.realEstateLease.crossRegionIdentifier = "Y";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "real-estate-lease-field-format".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldAcceptRealEstateLeasePdfDisplayLeaseTerm() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.sourceFormat = SourceFormat.PDF.name();
        document.parseMetadata.detectedSourceFormat = SourceFormat.PDF;
        document.documentInfo.invoiceTypeName = "不动产经营租赁服务发票";
        document.specificInfo.realEstateLease.leaseTermBeginsAndEnds = "2024-01-01至2024-12-31";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "real-estate-lease-field-format".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldWarnWhenFreightTransportLabelIsMissing() {
        InvoiceDocument document = baseDocument();
        document.documentInfo.invoiceTypeName = "货物运输服务发票";
        InvoiceDocument.FreightService freightService = new InvoiceDocument.FreightService();
        freightService.departure = "深圳";
        freightService.destination = "上海";
        freightService.typeOfTransportationMeans = "汽车";
        document.specificInfo.freightServices.add(freightService);

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "label-rule".equals(finding.ruleId))
                .extracting(finding -> finding.message)
                .anyMatch(message -> message.contains("货物运输服务发票") && message.contains("货物运输服务"));
    }

    @Test
    void shouldWarnWhenPassengerTransportLabelIsMissing() {
        InvoiceDocument document = baseDocument();
        document.documentInfo.invoiceTypeName = "旅客运输服务发票";
        InvoiceDocument.PassengerTransportation passengerTransportation = new InvoiceDocument.PassengerTransportation();
        passengerTransportation.traveler = "张三";
        passengerTransportation.departure = "深圳";
        passengerTransportation.destination = "北京";
        document.specificInfo.passengerTransportations.add(passengerTransportation);

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "label-rule".equals(finding.ruleId))
                .extracting(finding -> finding.message)
                .anyMatch(message -> message.contains("旅客运输服务发票") && message.contains("旅客运输服务"));
    }

    @Test
    void shouldWarnWhenConstructionServiceLabelIsMissing() {
        InvoiceDocument document = baseDocument();
        document.documentInfo.invoiceTypeName = "建筑服务发票";
        document.specificInfo.constructionServices.occurredSite = "深圳市南山区";
        document.specificInfo.constructionServices.itemName = "科技园改造项目";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "label-rule".equals(finding.ruleId))
                .extracting(finding -> finding.message)
                .anyMatch(message -> message.contains("建筑服务发票") && message.contains("建筑服务"));
    }

    @Test
    void shouldWarnWhenScrapProductPurchaseLabelIsMissingForPdfProfile() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.sourceFormat = SourceFormat.PDF.name();
        document.parseMetadata.detectedSourceFormat = SourceFormat.PDF;
        document.parseMetadata.matchedTemplateId = "digital-scrap-product-purchase";
        document.documentInfo.invoiceTypeName = "报废产品收购发票";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "label-rule".equals(finding.ruleId))
                .extracting(finding -> finding.message)
                .anyMatch(message -> message.contains("报废产品收购发票") && message.contains("报废产品收购"));
    }

    @Test
    void shouldRequireActualTransactionAmountWhenApprovedTaxPriceExistsForRealEstateSale() {
        InvoiceDocument missingDocument = baseDocument();
        missingDocument.documentInfo.invoiceTypeName = "不动产销售服务发票";
        missingDocument.specificInfo.realEstateSales.approvedTaxPrice = new BigDecimal("980000.00");

        ValidationResult missingResult = validationEngine.validate(missingDocument, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(missingResult.findings)
                .filteredOn(finding -> "real-estate-sale-approved-tax-price-required-fields".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey)
                .contains("specificInfo.realEstateSales.actualTransactionAmountIncludingTax");

        InvoiceDocument completeDocument = baseDocument();
        completeDocument.documentInfo.invoiceTypeName = "不动产销售服务发票";
        completeDocument.specificInfo.realEstateSales.approvedTaxPrice = new BigDecimal("980000.00");
        completeDocument.specificInfo.realEstateSales.actualTransactionAmountIncludingTax = new BigDecimal("1090000.00");

        ValidationResult completeResult = validationEngine.validate(completeDocument, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(completeResult.findings)
                .filteredOn(finding -> "real-estate-sale-approved-tax-price-required-fields".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldReportRealEstateSaleFieldFormatViolations() {
        InvoiceDocument document = baseDocument();
        document.documentInfo.invoiceTypeName = "不动产销售服务发票";
        document.specificInfo.realEstateSales.realEstateWarrantNumber = "A".repeat(29);
        document.specificInfo.realEstateSales.realEstateAddress = "地".repeat(121);
        document.specificInfo.realEstateSales.realEstateUnitNumber = "B".repeat(29);
        document.specificInfo.realEstateSales.actualTransactionAmountIncludingTax = new BigDecimal("12345678901234567.891");
        document.specificInfo.realEstateSales.landValueAddedTaxProjectNumber = "C".repeat(17);
        document.specificInfo.realEstateSales.crossRegionIdentifier = "YN";
        document.specificInfo.realEstateSales.approvedTaxPrice = new BigDecimal("1234567890123456.789");

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "real-estate-sale-field-format".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey)
                .contains(
                        "specificInfo.realEstateSales.realEstateWarrantNumber",
                        "specificInfo.realEstateSales.realEstateAddress",
                        "specificInfo.realEstateSales.realEstateUnitNumber",
                        "specificInfo.realEstateSales.actualTransactionAmountIncludingTax",
                        "specificInfo.realEstateSales.landValueAddedTaxProjectNumber",
                        "specificInfo.realEstateSales.crossRegionIdentifier",
                        "specificInfo.realEstateSales.approvedTaxPrice");
    }

    @Test
    void shouldAcceptRealEstateSaleFieldFormatAtSpecBoundaries() {
        InvoiceDocument document = baseDocument();
        document.documentInfo.invoiceTypeName = "不动产销售服务发票";
        document.specificInfo.realEstateSales.realEstateWarrantNumber = "A".repeat(28);
        document.specificInfo.realEstateSales.realEstateAddress = "地".repeat(120);
        document.specificInfo.realEstateSales.realEstateUnitNumber = "B".repeat(28);
        document.specificInfo.realEstateSales.actualTransactionAmountIncludingTax = new BigDecimal("1234567890123456.78");
        document.specificInfo.realEstateSales.landValueAddedTaxProjectNumber = "C".repeat(16);
        document.specificInfo.realEstateSales.crossRegionIdentifier = "Y";
        document.specificInfo.realEstateSales.approvedTaxPrice = new BigDecimal("9999999999999999.99");

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "real-estate-sale-field-format".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldWarnWhenMedicalOutpatientLabelIsMissing() {
        InvoiceDocument document = baseDocument();
        document.documentInfo.invoiceTypeName = "医疗服务（门诊）发票";
        document.specificInfo.medicalServiceOutpatient.patientNumber = "OP-001";
        document.specificInfo.medicalServiceOutpatient.patientName = "张三";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "label-rule".equals(finding.ruleId))
                .extracting(finding -> finding.message)
                .anyMatch(message -> message.contains("医疗服务（门诊）发票") && message.contains("医疗服务（门诊）"));
    }

    @Test
    void shouldWarnWhenMedicalInpatientLabelIsMissing() {
        InvoiceDocument document = baseDocument();
        document.documentInfo.invoiceTypeName = "医疗服务（住院）发票";
        document.specificInfo.medicalServicesInpatient.hospitalizationNumber = "IP-001";
        document.specificInfo.medicalServicesInpatient.patientName = "李四";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "label-rule".equals(finding.ruleId))
                .extracting(finding -> finding.message)
                .anyMatch(message -> message.contains("医疗服务（住院）发票") && message.contains("医疗服务（住院）"));
    }

    @Test
    void shouldReportMedicalProvinceCustomElementCountMismatch() {
        InvoiceDocument document = baseDocument();
        document.specificInfo.medicalServiceOutpatient.patientNumber = "OP-001";
        document.specificInfo.medicalServiceOutpatient.provinceCustomElementCount = new BigDecimal("2");
        document.specificInfo.medicalServiceOutpatient.provinceCustomElements.add(new InvoiceDocument.ProvinceCustomElement());

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-province-custom-element-count-match".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey, finding -> finding.message)
                .contains(org.assertj.core.groups.Tuple.tuple(
                        "specificInfo.medicalServiceOutpatient.provinceCustomElementCount",
                        "门诊省市自定义要素数量与列表条数不一致"));
    }

    @Test
    void shouldReportMedicalProvinceCustomElementCountAsNonInteger() {
        InvoiceDocument document = baseDocument();
        document.specificInfo.medicalServicesInpatient.hospitalizationNumber = "IP-001";
        document.specificInfo.medicalServicesInpatient.provinceCustomElementCount = new BigDecimal("1.5");
        document.specificInfo.medicalServicesInpatient.provinceCustomElements.add(new InvoiceDocument.ProvinceCustomElement());

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-province-custom-element-count-match".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey, finding -> finding.message)
                .contains(org.assertj.core.groups.Tuple.tuple(
                        "specificInfo.medicalServicesInpatient.provinceCustomElementCount",
                        "住院省市自定义要素数量必须为 0 到 99 的整数"));
    }

    @Test
    void shouldReportMedicalProvinceCustomElementCountExceedingNumber2() {
        InvoiceDocument document = baseDocument();
        document.specificInfo.medicalServiceOutpatient.patientNumber = "OP-001";
        document.specificInfo.medicalServiceOutpatient.provinceCustomElementCount = new BigDecimal("100");

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-province-custom-element-count-match".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey, finding -> finding.message)
                .contains(org.assertj.core.groups.Tuple.tuple(
                        "specificInfo.medicalServiceOutpatient.provinceCustomElementCount",
                        "门诊省市自定义要素数量必须为 0 到 99 的整数"));
    }

    @Test
    void shouldAcceptMedicalProvinceCustomElementCountWithinNumber2WhenMatchesListSize() {
        InvoiceDocument document = baseDocument();
        document.specificInfo.medicalServicesInpatient.hospitalizationNumber = "IP-001";
        document.specificInfo.medicalServicesInpatient.provinceCustomElementCount = new BigDecimal("2");
        document.specificInfo.medicalServicesInpatient.provinceCustomElements.add(new InvoiceDocument.ProvinceCustomElement());
        document.specificInfo.medicalServicesInpatient.provinceCustomElements.add(new InvoiceDocument.ProvinceCustomElement());

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-province-custom-element-count-match".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldReportMedicalProvinceCustomElementNameContentPairViolations() {
        InvoiceDocument document = baseDocument();
        document.specificInfo.medicalServiceOutpatient.patientNumber = "OP-001";
        document.specificInfo.medicalServicesInpatient.hospitalizationNumber = "IP-001";

        InvoiceDocument.ProvinceCustomElement outpatientElement = new InvoiceDocument.ProvinceCustomElement();
        outpatientElement.content = "门诊扩展信息";
        document.specificInfo.medicalServiceOutpatient.provinceCustomElements.add(outpatientElement);

        InvoiceDocument.ProvinceCustomElement inpatientElement = new InvoiceDocument.ProvinceCustomElement();
        inpatientElement.name = "住院扩展字段";
        document.specificInfo.medicalServicesInpatient.provinceCustomElements.add(inpatientElement);

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-province-custom-element-name-content-pair".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey, finding -> finding.message)
                .contains(
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServiceOutpatient.provinceCustomElements[0].name",
                                "门诊省市自定义要素内容不为空时，名称不能为空"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.provinceCustomElements[0].content",
                                "住院省市自定义要素名称不为空时，内容不能为空"));
    }

    @Test
    void shouldReportMedicalOrgTypeMutualExclusiveViolations() {
        InvoiceDocument document = baseDocument();
        document.specificInfo.medicalServiceOutpatient.orgType = "01";
        document.specificInfo.medicalServiceOutpatient.otherOrgType = "其他门诊机构";
        document.specificInfo.medicalServicesInpatient.orgType = "02";
        document.specificInfo.medicalServicesInpatient.otherOrgType = "其他住院机构";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-org-type-mutual-exclusive".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey)
                .contains(
                        "specificInfo.medicalServiceOutpatient.otherOrgType",
                        "specificInfo.medicalServicesInpatient.otherOrgType");
    }

    @Test
    void shouldReportMedicalInsuranceTypeMutualExclusiveViolations() {
        InvoiceDocument document = baseDocument();
        document.specificInfo.medicalServiceOutpatient.medicalInsuranceType = "01";
        document.specificInfo.medicalServiceOutpatient.otherMedicalInsuranceType = "其他门诊医保";
        document.specificInfo.medicalServicesInpatient.medicalInsuranceType = "04";
        document.specificInfo.medicalServicesInpatient.otherMedicalInsuranceType = "其他住院医保";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-insurance-type-mutual-exclusive".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey, finding -> finding.message)
                .contains(
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServiceOutpatient.otherMedicalInsuranceType",
                                "门诊医保类型代码和其他医保类型只能填写一个"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.otherMedicalInsuranceType",
                                "住院医保类型代码和其他医保类型只能填写一个"));
    }

    @Test
    void shouldReportMedicalInsuranceTypeRangeViolations() {
        InvoiceDocument document = baseDocument();
        document.specificInfo.medicalServiceOutpatient.medicalInsuranceType = "99";
        document.specificInfo.medicalServicesInpatient.medicalInsuranceType = "00";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-insurance-type-range".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey, finding -> finding.message)
                .contains(
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServiceOutpatient.medicalInsuranceType",
                                "门诊医保类型代码取值范围应为 01、02、03、04、05"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.medicalInsuranceType",
                                "住院医保类型代码取值范围应为 01、02、03、04、05"));
    }

    @Test
    void shouldReportMedicalGenderRangeViolations() {
        InvoiceDocument document = baseDocument();
        document.specificInfo.medicalServiceOutpatient.gender = "3";
        document.specificInfo.medicalServicesInpatient.gender = "0";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-gender-range".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey, finding -> finding.message)
                .contains(
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServiceOutpatient.gender",
                                "门诊性别代码取值范围应为 1 或 2"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.gender",
                                "住院性别代码取值范围应为 1 或 2"));
    }

    @Test
    void shouldReportMedicalDateFormatViolations() {
        InvoiceDocument document = baseDocument();
        document.specificInfo.medicalServiceOutpatient.medicalDate = "2024/01/06 10:11:12";
        document.specificInfo.medicalServicesInpatient.inHospitalDate = "2024-01-01";
        document.specificInfo.medicalServicesInpatient.outHospitalDate = "20240132";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-date-format".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey, finding -> finding.message)
                .contains(
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServiceOutpatient.medicalDate",
                                "门诊就诊时间必须符合 yyyy-MM-dd HH:mm:ss"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.inHospitalDate",
                                "住院时间起必须符合 yyyyMMdd"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.outHospitalDate",
                                "住院时间止必须符合 yyyyMMdd"));
    }

    @Test
    void shouldAcceptValidMedicalDateFormats() {
        InvoiceDocument document = baseDocument();
        document.specificInfo.medicalServiceOutpatient.medicalDate = "2024-01-06 10:11:12";
        document.specificInfo.medicalServicesInpatient.inHospitalDate = "20240101";
        document.specificInfo.medicalServicesInpatient.outHospitalDate = "20240106";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-date-format".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldReportMedicalIdFieldLengthViolations() {
        InvoiceDocument document = baseDocument();
        document.specificInfo.medicalServiceOutpatient.medicalInsuranceId = "123456789012345678901";
        document.specificInfo.medicalServiceOutpatient.patientIdType = "1234";
        document.specificInfo.medicalServiceOutpatient.patientIdNumber = "1234567890123456789012345678901";
        document.specificInfo.medicalServicesInpatient.medicalInsuranceId = "ABCDEFGHIJABCDEFGHIJ1";
        document.specificInfo.medicalServicesInpatient.patientIdType = "ABCD";
        document.specificInfo.medicalServicesInpatient.patientIdNumber = "ABCDEFGHIJABCDEFGHIJABCDEFGHIJ1";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-id-field-length".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey, finding -> finding.message)
                .contains(
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServiceOutpatient.medicalInsuranceId",
                                "门诊医保编号长度不能超过 20"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServiceOutpatient.patientIdType",
                                "门诊患者身份证件类型长度不能超过 3"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServiceOutpatient.patientIdNumber",
                                "门诊患者身份证件号码长度不能超过 30"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.medicalInsuranceId",
                                "住院医保编号长度不能超过 20"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.patientIdType",
                                "住院患者身份证件类型长度不能超过 3"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.patientIdNumber",
                                "住院患者身份证件号码长度不能超过 30"));
    }

    @Test
    void shouldAcceptMedicalIdFieldsWithinLengthLimit() {
        InvoiceDocument document = baseDocument();
        document.specificInfo.medicalServiceOutpatient.medicalInsuranceId = "12345678901234567890";
        document.specificInfo.medicalServiceOutpatient.patientIdType = "001";
        document.specificInfo.medicalServiceOutpatient.patientIdNumber = "123456789012345678901234567890";
        document.specificInfo.medicalServicesInpatient.medicalInsuranceId = "ABCDEFGHIJABCDEFGHIJ";
        document.specificInfo.medicalServicesInpatient.patientIdType = "002";
        document.specificInfo.medicalServicesInpatient.patientIdNumber = "ABCDEFGHIJABCDEFGHIJABCDEFGHIJ";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-id-field-length".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldReportMedicalBasicFieldLengthViolations() {
        InvoiceDocument document = baseDocument();
        document.specificInfo.medicalServiceOutpatient.bizCode = "A".repeat(41);
        document.specificInfo.medicalServiceOutpatient.patientNumber = "B".repeat(17);
        document.specificInfo.medicalServiceOutpatient.orgType = "C".repeat(5);
        document.specificInfo.medicalServiceOutpatient.otherOrgType = "D".repeat(101);
        document.specificInfo.medicalServiceOutpatient.otherMedicalInsuranceType = "E".repeat(101);
        document.specificInfo.medicalServiceOutpatient.patientName = "F".repeat(151);
        document.specificInfo.medicalServicesInpatient.bizCode = "G".repeat(41);
        document.specificInfo.medicalServicesInpatient.caseNumber = "H".repeat(21);
        document.specificInfo.medicalServicesInpatient.hospitalizationNumber = "I".repeat(21);
        document.specificInfo.medicalServicesInpatient.departmentName = "J".repeat(101);
        document.specificInfo.medicalServicesInpatient.orgType = "K".repeat(5);
        document.specificInfo.medicalServicesInpatient.otherOrgType = "L".repeat(101);
        document.specificInfo.medicalServicesInpatient.otherMedicalInsuranceType = "M".repeat(101);
        document.specificInfo.medicalServicesInpatient.patientName = "N".repeat(151);
        document.specificInfo.medicalServicesInpatient.payerParty = "O".repeat(101);
        document.specificInfo.medicalServicesInpatient.payee = "P".repeat(101);

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-basic-field-length".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey)
                .contains(
                        "specificInfo.medicalServiceOutpatient.bizCode",
                        "specificInfo.medicalServiceOutpatient.patientNumber",
                        "specificInfo.medicalServiceOutpatient.orgType",
                        "specificInfo.medicalServiceOutpatient.otherOrgType",
                        "specificInfo.medicalServiceOutpatient.otherMedicalInsuranceType",
                        "specificInfo.medicalServiceOutpatient.patientName",
                        "specificInfo.medicalServicesInpatient.bizCode",
                        "specificInfo.medicalServicesInpatient.caseNumber",
                        "specificInfo.medicalServicesInpatient.hospitalizationNumber",
                        "specificInfo.medicalServicesInpatient.departmentName",
                        "specificInfo.medicalServicesInpatient.orgType",
                        "specificInfo.medicalServicesInpatient.otherOrgType",
                        "specificInfo.medicalServicesInpatient.otherMedicalInsuranceType",
                        "specificInfo.medicalServicesInpatient.patientName",
                        "specificInfo.medicalServicesInpatient.payerParty",
                        "specificInfo.medicalServicesInpatient.payee");
    }

    @Test
    void shouldAcceptMedicalBasicFieldsWithinLengthLimit() {
        InvoiceDocument document = baseDocument();
        document.specificInfo.medicalServiceOutpatient.bizCode = "A".repeat(40);
        document.specificInfo.medicalServiceOutpatient.patientNumber = "B".repeat(16);
        document.specificInfo.medicalServiceOutpatient.orgType = "0001";
        document.specificInfo.medicalServiceOutpatient.otherOrgType = "C".repeat(100);
        document.specificInfo.medicalServiceOutpatient.otherMedicalInsuranceType = "D".repeat(100);
        document.specificInfo.medicalServiceOutpatient.patientName = "E".repeat(150);
        document.specificInfo.medicalServicesInpatient.bizCode = "F".repeat(40);
        document.specificInfo.medicalServicesInpatient.caseNumber = "G".repeat(20);
        document.specificInfo.medicalServicesInpatient.hospitalizationNumber = "H".repeat(20);
        document.specificInfo.medicalServicesInpatient.departmentName = "I".repeat(100);
        document.specificInfo.medicalServicesInpatient.orgType = "0002";
        document.specificInfo.medicalServicesInpatient.otherOrgType = "J".repeat(100);
        document.specificInfo.medicalServicesInpatient.otherMedicalInsuranceType = "K".repeat(100);
        document.specificInfo.medicalServicesInpatient.patientName = "L".repeat(150);
        document.specificInfo.medicalServicesInpatient.payerParty = "M".repeat(100);
        document.specificInfo.medicalServicesInpatient.payee = "N".repeat(100);

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-basic-field-length".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldReportMedicalPaymentAmountFormatViolations() {
        InvoiceDocument document = baseDocument();
        document.specificInfo.medicalServiceOutpatient.fundPayAmount = new BigDecimal("1.12345");
        document.specificInfo.medicalServiceOutpatient.selfpaymentCost = new BigDecimal("123456789012345.0000");
        document.specificInfo.medicalServicesInpatient.prepayAmount = new BigDecimal("2.12345");
        document.specificInfo.medicalServicesInpatient.refundAmount = new BigDecimal("123456789012345.0000");

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-payment-amount-format".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey, finding -> finding.message)
                .contains(
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServiceOutpatient.fundPayAmount",
                                "门诊医保统筹基金支付必须符合 number(18,4)"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServiceOutpatient.selfpaymentCost",
                                "门诊个人自费必须符合 number(18,4)"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.prepayAmount",
                                "住院预缴金额必须符合 number(18,4)"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.refundAmount",
                                "住院退费金额必须符合 number(18,4)"));
    }

    @Test
    void shouldAcceptMedicalPaymentAmountsWithinFormatLimit() {
        InvoiceDocument document = baseDocument();
        document.specificInfo.medicalServiceOutpatient.fundPayAmount = new BigDecimal("12345678901234.5678");
        document.specificInfo.medicalServicesInpatient.prepayAmount = new BigDecimal("99999999999999.9999");
        document.specificInfo.medicalServicesInpatient.selfpaymentCost = new BigDecimal("0.0000");

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-payment-amount-format".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldReportMedicalListFieldFormatViolations() {
        InvoiceDocument document = baseDocument();

        InvoiceDocument.OutpatientOtherDetail outpatientDetail = new InvoiceDocument.OutpatientOtherDetail();
        outpatientDetail.detailSerialNumber = "123456789";
        outpatientDetail.other = "A".repeat(101);
        outpatientDetail.costDetails = "B".repeat(101);
        outpatientDetail.miisCode = "C".repeat(51);
        document.specificInfo.medicalServiceOutpatient.otherDetails.add(outpatientDetail);

        InvoiceDocument.ProvinceCustomElement outpatientElement = new InvoiceDocument.ProvinceCustomElement();
        outpatientElement.serialNumber = "123";
        outpatientElement.name = "P".repeat(101);
        outpatientElement.content = "Q".repeat(101);
        document.specificInfo.medicalServiceOutpatient.provinceCustomElements.add(outpatientElement);

        InvoiceDocument.HospitalizationOtherDetail inpatientOtherDetail = new InvoiceDocument.HospitalizationOtherDetail();
        inpatientOtherDetail.serialNumber = "123456789";
        inpatientOtherDetail.remark = "D".repeat(101);
        document.specificInfo.medicalServicesInpatient.otherDetails.add(inpatientOtherDetail);

        InvoiceDocument.ProvinceCustomElement inpatientElement = new InvoiceDocument.ProvinceCustomElement();
        inpatientElement.serialNumber = "456";
        inpatientElement.name = "R".repeat(101);
        inpatientElement.content = "S".repeat(101);
        document.specificInfo.medicalServicesInpatient.provinceCustomElements.add(inpatientElement);

        InvoiceDocument.MedicalFeeDetail feeDetail = new InvoiceDocument.MedicalFeeDetail();
        feeDetail.hospitalizationChargesDetailedSerialNumber = "123456789";
        feeDetail.hospitalInvoiceDetailsSerialNumber = "987654321";
        feeDetail.costDetails = "E".repeat(101);
        feeDetail.meaUnits = "F".repeat(301);
        feeDetail.amount = new BigDecimal("1.234");
        feeDetail.comTaxAm = new BigDecimal("1234567890123456789.00");
        feeDetail.taxRate = new BigDecimal("0.1234567");
        feeDetail.miisCode = "G".repeat(51);
        feeDetail.remark = "H".repeat(101);
        document.specificInfo.medicalServicesInpatient.feeDetails.add(feeDetail);

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-list-field-format".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey, finding -> finding.message)
                .contains(
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServiceOutpatient.otherDetails[0].detailSerialNumber",
                                "门诊其他明细序号长度不能超过 8"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServiceOutpatient.provinceCustomElements[0].serialNumber",
                                "门诊省市自定义要素序号长度不能超过 2"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServiceOutpatient.provinceCustomElements[0].name",
                                "门诊省市自定义要素名称长度不能超过 100"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServiceOutpatient.provinceCustomElements[0].content",
                                "门诊省市自定义要素内容长度不能超过 100"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServiceOutpatient.otherDetails[0].other",
                                "门诊其他明细“其他”长度不能超过 100"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServiceOutpatient.otherDetails[0].costDetails",
                                "门诊其他明细费用明细长度不能超过 100"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServiceOutpatient.otherDetails[0].miisCode",
                                "门诊其他明细贯标码长度不能超过 50"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.otherDetails[0].serialNumber",
                                "住院其他明细序号长度不能超过 8"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.provinceCustomElements[0].serialNumber",
                                "住院省市自定义要素序号长度不能超过 2"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.provinceCustomElements[0].name",
                                "住院省市自定义要素名称长度不能超过 100"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.provinceCustomElements[0].content",
                                "住院省市自定义要素内容长度不能超过 100"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.otherDetails[0].remark",
                                "住院其他明细备注长度不能超过 100"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.feeDetails[0].hospitalizationChargesDetailedSerialNumber",
                                "住院收费明细序号长度不能超过 8"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.feeDetails[0].hospitalInvoiceDetailsSerialNumber",
                                "住院发票明细序号长度不能超过 8"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.feeDetails[0].costDetails",
                                "住院收费明细费用明细长度不能超过 100"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.feeDetails[0].meaUnits",
                                "住院收费明细单位长度不能超过 300"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.feeDetails[0].amount",
                                "住院收费明细金额必须符合 number(18,2)"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.feeDetails[0].comTaxAm",
                                "住院收费明细税额必须符合 number(18,2)"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.feeDetails[0].taxRate",
                                "住院收费明细税率必须符合 number(16,6)"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.feeDetails[0].miisCode",
                                "住院收费明细贯标码长度不能超过 50"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.feeDetails[0].remark",
                                "住院收费明细备注长度不能超过 100"));
    }

    @Test
    void shouldAcceptMedicalListFieldsWithinFormatLimit() {
        InvoiceDocument document = baseDocument();

        InvoiceDocument.OutpatientOtherDetail outpatientDetail = new InvoiceDocument.OutpatientOtherDetail();
        outpatientDetail.detailSerialNumber = "1";
        outpatientDetail.other = "A".repeat(100);
        outpatientDetail.costDetails = "B".repeat(100);
        outpatientDetail.miisCode = "C".repeat(50);
        document.specificInfo.medicalServiceOutpatient.otherDetails.add(outpatientDetail);

        InvoiceDocument.ProvinceCustomElement outpatientElement = new InvoiceDocument.ProvinceCustomElement();
        outpatientElement.serialNumber = "1";
        outpatientElement.name = "P".repeat(100);
        outpatientElement.content = "Q".repeat(100);
        document.specificInfo.medicalServiceOutpatient.provinceCustomElements.add(outpatientElement);

        InvoiceDocument.HospitalizationOtherDetail inpatientOtherDetail = new InvoiceDocument.HospitalizationOtherDetail();
        inpatientOtherDetail.serialNumber = "1";
        inpatientOtherDetail.remark = "D".repeat(100);
        document.specificInfo.medicalServicesInpatient.otherDetails.add(inpatientOtherDetail);

        InvoiceDocument.ProvinceCustomElement inpatientElement = new InvoiceDocument.ProvinceCustomElement();
        inpatientElement.serialNumber = "2";
        inpatientElement.name = "R".repeat(100);
        inpatientElement.content = "S".repeat(100);
        document.specificInfo.medicalServicesInpatient.provinceCustomElements.add(inpatientElement);

        InvoiceDocument.MedicalFeeDetail feeDetail = new InvoiceDocument.MedicalFeeDetail();
        feeDetail.hospitalizationChargesDetailedSerialNumber = "1";
        feeDetail.hospitalInvoiceDetailsSerialNumber = "1";
        feeDetail.costDetails = "E".repeat(100);
        feeDetail.meaUnits = "F".repeat(300);
        feeDetail.amount = new BigDecimal("1234567890123456.78");
        feeDetail.comTaxAm = new BigDecimal("9999999999999999.99");
        feeDetail.taxRate = new BigDecimal("1234567890.123456");
        feeDetail.miisCode = "G".repeat(50);
        feeDetail.remark = "H".repeat(100);
        document.specificInfo.medicalServicesInpatient.feeDetails.add(feeDetail);

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-list-field-format".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldReportMedicalInvoiceDetailFieldFormatViolations() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.sourceFormat = SourceFormat.PDF.name();
        document.parseMetadata.detectedSourceFormat = SourceFormat.PDF;

        InvoiceDocument.OutpatientInvoiceDetail outpatientDetail = new InvoiceDocument.OutpatientInvoiceDetail();
        outpatientDetail.itemName = "门".repeat(601);
        outpatientDetail.unit = "次".repeat(301);
        outpatientDetail.quantityDisplay = "1".repeat(26);
        outpatientDetail.amount = new BigDecimal("1.234");
        outpatientDetail.taxAmount = new BigDecimal("1234567890123456789.00");
        document.specificInfo.medicalServiceOutpatient.invoiceDetails.add(outpatientDetail);

        InvoiceDocument.InpatientInvoiceDetail inpatientDetail = new InvoiceDocument.InpatientInvoiceDetail();
        inpatientDetail.serialNumber = "1";
        inpatientDetail.itemName = "住".repeat(601);
        inpatientDetail.amount = new BigDecimal("1.234");
        inpatientDetail.taxAmount = new BigDecimal("1234567890123456789.00");
        document.specificInfo.medicalServicesInpatient.invoiceDetails.add(inpatientDetail);

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-list-field-format".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey, finding -> finding.message)
                .contains(
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServiceOutpatient.invoiceDetails[0].itemName",
                                "门诊发票明细项目名称长度不能超过 600"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServiceOutpatient.invoiceDetails[0].unit",
                                "门诊发票明细单位长度不能超过 300"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServiceOutpatient.invoiceDetails[0].quantityDisplay",
                                "门诊发票明细数量原文长度不能超过 25"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServiceOutpatient.invoiceDetails[0].amount",
                                "门诊发票明细金额必须符合 number(18,2)"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServiceOutpatient.invoiceDetails[0].taxAmount",
                                "门诊发票明细税额必须符合 number(18,2)"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.invoiceDetails[0].itemName",
                                "住院发票明细项目名称长度不能超过 600"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.invoiceDetails[0].amount",
                                "住院发票明细金额必须符合 number(18,2)"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.invoiceDetails[0].taxAmount",
                                "住院发票明细税额必须符合 number(18,2)"));
    }

    @Test
    void shouldAcceptMedicalInvoiceDetailFieldsWithinFormatLimit() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.sourceFormat = SourceFormat.PDF.name();
        document.parseMetadata.detectedSourceFormat = SourceFormat.PDF;

        InvoiceDocument.OutpatientInvoiceDetail outpatientDetail = new InvoiceDocument.OutpatientInvoiceDetail();
        outpatientDetail.itemName = "门".repeat(600);
        outpatientDetail.unit = "次".repeat(300);
        outpatientDetail.quantityDisplay = "1".repeat(25);
        outpatientDetail.amount = new BigDecimal("9999999999999999.99");
        outpatientDetail.taxAmount = new BigDecimal("9999999999999999.99");
        document.specificInfo.medicalServiceOutpatient.invoiceDetails.add(outpatientDetail);

        InvoiceDocument.InpatientInvoiceDetail inpatientDetail = new InvoiceDocument.InpatientInvoiceDetail();
        inpatientDetail.serialNumber = "1";
        inpatientDetail.itemName = "住".repeat(600);
        inpatientDetail.amount = new BigDecimal("9999999999999999.99");
        inpatientDetail.taxAmount = new BigDecimal("9999999999999999.99");
        document.specificInfo.medicalServicesInpatient.invoiceDetails.add(inpatientDetail);

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-list-field-format".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldReportMedicalInpatientFeeDetailQuantityLengthViolationForXml() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.sourceFormat = SourceFormat.XML.name();
        document.parseMetadata.detectedSourceFormat = SourceFormat.XML;

        InvoiceDocument.MedicalFeeDetail feeDetail = new InvoiceDocument.MedicalFeeDetail();
        feeDetail.hospitalizationChargesDetailedSerialNumber = "1";
        feeDetail.hospitalInvoiceDetailsSerialNumber = "1";
        feeDetail.costDetails = "住院费用";
        feeDetail.quantityDisplay = "1".repeat(26);
        feeDetail.quantityValueDisplay = "1".repeat(26);
        feeDetail.amount = new BigDecimal("100.00");
        document.specificInfo.medicalServicesInpatient.feeDetails.add(feeDetail);

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-inpatient-fee-detail-quantity-length".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey, finding -> finding.message)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(
                        "specificInfo.medicalServicesInpatient.feeDetails[0].quantityValueDisplay",
                        "住院收费明细数量原文长度不能超过 25"));
    }

    @Test
    void shouldReportMedicalInpatientFeeDetailQuantityLengthViolationForPdf() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.sourceFormat = SourceFormat.PDF.name();
        document.parseMetadata.detectedSourceFormat = SourceFormat.PDF;

        InvoiceDocument.MedicalFeeDetail feeDetail = new InvoiceDocument.MedicalFeeDetail();
        feeDetail.hospitalizationChargesDetailedSerialNumber = "1";
        feeDetail.hospitalInvoiceDetailsSerialNumber = "1";
        feeDetail.costDetails = "住院费用";
        feeDetail.quantityDisplay = "1/次";
        feeDetail.quantityValueDisplay = "1".repeat(26);
        feeDetail.amount = new BigDecimal("100.00");
        document.specificInfo.medicalServicesInpatient.feeDetails.add(feeDetail);

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-inpatient-fee-detail-quantity-length".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey, finding -> finding.message)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(
                        "specificInfo.medicalServicesInpatient.feeDetails[0].quantityValueDisplay",
                        "住院收费明细数量原文长度不能超过 25"));
    }

    @Test
    void shouldReportMedicalListSerialNumberViolations() {
        InvoiceDocument document = baseDocument();
        document.specificInfo.medicalServiceOutpatient.patientNumber = "OP-001";

        InvoiceDocument.OutpatientOtherDetail outpatientDetail1 = new InvoiceDocument.OutpatientOtherDetail();
        outpatientDetail1.detailSerialNumber = "1";
        outpatientDetail1.costDetails = "门诊费用";
        document.specificInfo.medicalServiceOutpatient.otherDetails.add(outpatientDetail1);

        InvoiceDocument.OutpatientOtherDetail outpatientDetail2 = new InvoiceDocument.OutpatientOtherDetail();
        outpatientDetail2.detailSerialNumber = "3";
        outpatientDetail2.costDetails = "门诊费用二";
        document.specificInfo.medicalServiceOutpatient.otherDetails.add(outpatientDetail2);

        InvoiceDocument.MedicalFeeDetail feeDetail = new InvoiceDocument.MedicalFeeDetail();
        feeDetail.hospitalizationChargesDetailedSerialNumber = "1";
        feeDetail.hospitalInvoiceDetailsSerialNumber = "0";
        feeDetail.costDetails = "住院费用";
        feeDetail.amount = new BigDecimal("100.00");
        document.specificInfo.medicalServicesInpatient.feeDetails.add(feeDetail);

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-list-serial-number-check".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey, finding -> finding.message)
                .contains(
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServiceOutpatient.otherDetails[1].detailSerialNumber",
                                "门诊其他明细序号应从 1 开始按 1 递增"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.feeDetails[0].hospitalInvoiceDetailsSerialNumber",
                                "住院发票明细序号必须为正整数"));
    }

    @Test
    void shouldReportMedicalInpatientFeeDetailReferenceMismatch() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.sourceFormat = SourceFormat.PDF.name();
        document.parseMetadata.detectedSourceFormat = SourceFormat.PDF;
        document.lineItems.clear();

        InvoiceDocument.InpatientInvoiceDetail invoiceDetail1 = new InvoiceDocument.InpatientInvoiceDetail();
        invoiceDetail1.serialNumber = "1";
        invoiceDetail1.itemName = "西药费";
        invoiceDetail1.amount = new BigDecimal("50.00");
        document.specificInfo.medicalServicesInpatient.invoiceDetails.add(invoiceDetail1);

        InvoiceDocument.InpatientInvoiceDetail invoiceDetail2 = new InvoiceDocument.InpatientInvoiceDetail();
        invoiceDetail2.serialNumber = "2";
        invoiceDetail2.itemName = "床位费";
        invoiceDetail2.amount = new BigDecimal("50.00");
        document.specificInfo.medicalServicesInpatient.invoiceDetails.add(invoiceDetail2);

        InvoiceDocument.MedicalFeeDetail feeDetail = new InvoiceDocument.MedicalFeeDetail();
        feeDetail.hospitalizationChargesDetailedSerialNumber = "1";
        feeDetail.hospitalInvoiceDetailsSerialNumber = "3";
        feeDetail.costDetails = "住院费用";
        feeDetail.amount = new BigDecimal("50.00");
        document.specificInfo.medicalServicesInpatient.feeDetails.add(feeDetail);

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-inpatient-fee-detail-reference-match".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey, finding -> finding.message)
                .contains(org.assertj.core.groups.Tuple.tuple(
                        "specificInfo.medicalServicesInpatient.feeDetails[0].hospitalInvoiceDetailsSerialNumber",
                        "住院收费明细中的住院发票明细序号未匹配到主票发票明细序号"));
    }

    @Test
    void shouldReportMedicalInpatientFeeDetailAmountMismatchAgainstPdfInvoiceDetails() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.sourceFormat = SourceFormat.PDF.name();
        document.parseMetadata.detectedSourceFormat = SourceFormat.PDF;
        document.lineItems.clear();

        InvoiceDocument.InpatientInvoiceDetail invoiceDetail = new InvoiceDocument.InpatientInvoiceDetail();
        invoiceDetail.serialNumber = "1";
        invoiceDetail.itemName = "西药费";
        invoiceDetail.amount = new BigDecimal("50.00");
        invoiceDetail.taxAmount = new BigDecimal("0.00");
        document.specificInfo.medicalServicesInpatient.invoiceDetails.add(invoiceDetail);

        InvoiceDocument.MedicalFeeDetail feeDetail = new InvoiceDocument.MedicalFeeDetail();
        feeDetail.hospitalizationChargesDetailedSerialNumber = "1";
        feeDetail.hospitalInvoiceDetailsSerialNumber = "1";
        feeDetail.costDetails = "西药费";
        feeDetail.amount = new BigDecimal("40.00");
        feeDetail.comTaxAm = new BigDecimal("1.00");
        document.specificInfo.medicalServicesInpatient.feeDetails.add(feeDetail);

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-inpatient-fee-detail-amount-match".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey, finding -> finding.message)
                .contains(
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.invoiceDetails[0].amount",
                                "住院收费明细按住院发票明细序号汇总后的金额应与主票发票明细金额一致"),
                        org.assertj.core.groups.Tuple.tuple(
                                "specificInfo.medicalServicesInpatient.invoiceDetails[0].taxAmount",
                                "住院收费明细按住院发票明细序号汇总后的税额应与主票发票明细税额一致"));
    }

    @Test
    void shouldReportMedicalInpatientFeeDetailAmountMismatchAgainstXmlLineItems() {
        InvoiceDocument document = baseDocument();
        document.specificInfo.medicalServicesInpatient.hospitalizationNumber = "IP-001";

        InvoiceDocument.MedicalFeeDetail feeDetail = new InvoiceDocument.MedicalFeeDetail();
        feeDetail.hospitalizationChargesDetailedSerialNumber = "1";
        feeDetail.hospitalInvoiceDetailsSerialNumber = "1";
        feeDetail.costDetails = "service";
        feeDetail.amount = new BigDecimal("99.00");
        feeDetail.comTaxAm = new BigDecimal("12.00");
        document.specificInfo.medicalServicesInpatient.feeDetails.add(feeDetail);

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-inpatient-fee-detail-amount-match".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey)
                .contains("lineItems[0].amount", "lineItems[0].taxAmount");
    }

    @Test
    void shouldReportMedicalOutpatientInvoiceDetailAmountSumMismatch() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.sourceFormat = SourceFormat.PDF.name();
        document.parseMetadata.detectedSourceFormat = SourceFormat.PDF;
        document.lineItems.clear();
        document.totals.amountExcludingTax = new BigDecimal("100.00");
        document.totals.taxAmount = new BigDecimal("0.00");
        document.totals.amountIncludingTax = new BigDecimal("100.00");

        InvoiceDocument.OutpatientInvoiceDetail detail = new InvoiceDocument.OutpatientInvoiceDetail();
        detail.itemName = "门诊检查";
        detail.amount = new BigDecimal("80.00");
        detail.taxAmount = new BigDecimal("0.00");
        document.specificInfo.medicalServiceOutpatient.invoiceDetails.add(detail);

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-invoice-detail-amount-sum-match".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey, finding -> finding.severity)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("totals.amountExcludingTax", "ERROR"));
        assertThat(result.findings).extracting(finding -> finding.ruleId)
                .doesNotContain("medical-invoice-detail-tax-sum-match");
    }

    @Test
    void shouldWarnWhenMedicalInpatientInvoiceDetailTaxSumMismatch() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.sourceFormat = SourceFormat.PDF.name();
        document.parseMetadata.detectedSourceFormat = SourceFormat.PDF;
        document.lineItems.clear();
        document.totals.amountExcludingTax = new BigDecimal("100.00");
        document.totals.taxAmount = new BigDecimal("3.00");
        document.totals.amountIncludingTax = new BigDecimal("103.00");

        InvoiceDocument.InpatientInvoiceDetail detail1 = new InvoiceDocument.InpatientInvoiceDetail();
        detail1.serialNumber = "1";
        detail1.itemName = "西药费";
        detail1.amount = new BigDecimal("60.00");
        detail1.taxAmount = new BigDecimal("0.50");
        document.specificInfo.medicalServicesInpatient.invoiceDetails.add(detail1);

        InvoiceDocument.InpatientInvoiceDetail detail2 = new InvoiceDocument.InpatientInvoiceDetail();
        detail2.serialNumber = "2";
        detail2.itemName = "床位费";
        detail2.amount = new BigDecimal("40.00");
        detail2.taxAmount = new BigDecimal("0.50");
        document.specificInfo.medicalServicesInpatient.invoiceDetails.add(detail2);

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "medical-invoice-detail-tax-sum-match".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey, finding -> finding.severity)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("totals.taxAmount", "WARN"));
        assertThat(result.findings).extracting(finding -> finding.ruleId)
                .doesNotContain("medical-invoice-detail-amount-sum-match");
    }

    @Test
    void shouldReportVehicleVesselTaxBalanceViolationForPdfSource() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.sourceFormat = SourceFormat.PDF.name();
        document.parseMetadata.detectedSourceFormat = SourceFormat.PDF;
        document.documentInfo.invoiceTypeName = "代收车船税发票";
        document.specificInfo.taxationOfVehicleAndVesselUseTax.policyNo = "POLICY-001";
        document.specificInfo.taxationOfVehicleAndVesselUseTax.classNo = "粤B12345";
        document.specificInfo.taxationOfVehicleAndVesselUseTax.amount = new BigDecimal("100.00");
        document.specificInfo.taxationOfVehicleAndVesselUseTax.lateFeeAmount = new BigDecimal("5.00");
        document.specificInfo.taxationOfVehicleAndVesselUseTax.totalAmount = new BigDecimal("104.00");

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "vehicle-vessel-tax-total-balance".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey)
                .contains("specificInfo.taxationOfVehicleAndVesselUseTax.totalAmount");
    }

    @Test
    void shouldAllowDifferentialTaxationDisplayWithNormalTaxAmount() {
        InvoiceDocument document = baseDocument();
        document.documentInfo.label = "差额征税-差额开票";
        document.specificInfo.differentialTaxation.deduction = new BigDecimal("10.00");
        document.specificInfo.differentialTaxation.salesIncludingTax = new BigDecimal("113.00");
        document.lineItems.clear();

        InvoiceDocument.LineItem lineItem = lineItem("1", "1.00", "100.00", "100.00", "3.00");
        lineItem.taxRateDisplay = "***";
        document.lineItems.add(lineItem);
        document.totals.taxAmount = new BigDecimal("3.00");
        document.totals.amountIncludingTax = new BigDecimal("103.00");

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "special-tax-rate-display".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldWarnWhenDifferentialTaxLineTaxFormulaMismatch() {
        InvoiceDocument document = baseDocument();
        document.documentInfo.label = "差额征税-差额开票";
        document.specificInfo.differentialTaxation.deduction = new BigDecimal("10.00");
        document.specificInfo.differentialTaxation.salesIncludingTax = new BigDecimal("113.00");
        document.lineItems.clear();

        InvoiceDocument.LineItem lineItem = lineItem("1", "1.00", "100.00", "100.00", "10.00");
        lineItem.taxRateDisplay = "3%";
        lineItem.taxRate = new BigDecimal("0.03");
        document.lineItems.add(lineItem);
        document.totals.taxAmount = new BigDecimal("10.00");
        document.totals.amountIncludingTax = new BigDecimal("110.00");

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "differential-tax-line-tax-formula".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey, finding -> finding.severity)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("lineItems[0].taxAmount", "WARN"));
    }

    @Test
    void shouldWarnWhenDifferentialTaxLineTaxFormulaMismatchForPdfSource() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.sourceFormat = SourceFormat.PDF.name();
        document.parseMetadata.detectedSourceFormat = SourceFormat.PDF;
        document.documentInfo.label = "差额征税-差额开票";
        document.specificInfo.differentialTaxation.deduction = new BigDecimal("10.00");
        document.specificInfo.differentialTaxation.salesIncludingTax = new BigDecimal("113.00");
        document.lineItems.clear();

        InvoiceDocument.LineItem lineItem = lineItem("1", "1.00", "100.00", "100.00", "10.00");
        lineItem.taxRateDisplay = "3%";
        lineItem.taxRate = new BigDecimal("0.03");
        document.lineItems.add(lineItem);
        document.totals.taxAmount = new BigDecimal("10.00");
        document.totals.amountIncludingTax = new BigDecimal("110.00");

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "differential-tax-line-tax-formula".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey, finding -> finding.severity)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("lineItems[0].taxAmount", "WARN"));
    }

    @Test
    void shouldIgnoreDeductionWhenDifferentialTaxationLabelIsFullAmountInvoice() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.sourceFormat = SourceFormat.PDF.name();
        document.parseMetadata.detectedSourceFormat = SourceFormat.PDF;
        document.documentInfo.label = "差额征税-全额开票";
        document.specificInfo.differentialTaxation.deduction = new BigDecimal("10.00");
        document.specificInfo.differentialTaxation.salesIncludingTax = new BigDecimal("113.00");
        document.lineItems.clear();

        InvoiceDocument.LineItem lineItem = lineItem("1", "1.00", "100.00", "100.00", "13.00");
        lineItem.taxRateDisplay = "13%";
        lineItem.taxRate = new BigDecimal("0.13");
        document.lineItems.add(lineItem);
        document.totals.taxAmount = new BigDecimal("13.00");
        document.totals.amountIncludingTax = new BigDecimal("113.00");

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "differential-tax-line-tax-formula".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldWarnWhenZeroRateTaxAmountIsNonZero() {
        InvoiceDocument document = baseDocument();
        document.lineItems.clear();

        InvoiceDocument.LineItem lineItem = lineItem("1", "1.00", "100.00", "100.00", "1.00");
        lineItem.taxRateDisplay = "0%";
        document.lineItems.add(lineItem);
        document.totals.taxAmount = new BigDecimal("1.00");
        document.totals.amountIncludingTax = new BigDecimal("101.00");

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "special-tax-rate-display".equals(finding.ruleId))
                .isNotEmpty();
    }

    @Test
    void shouldWarnWhenPaymentInfoPairIsIncompleteForSupportedInvoiceType() {
        InvoiceDocument document = baseDocument();
        document.remarks.paymentChannel = "BANK";
        document.remarks.transactionNumber = null;

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "payment-info-remark-rule".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey)
                .contains("remarks.transactionNumber");
    }

    @Test
    void shouldSkipPaymentInfoRuleForUnsupportedSpecificType() {
        InvoiceDocument document = baseDocument();
        InvoiceDocument.FreightService freightService = new InvoiceDocument.FreightService();
        freightService.departure = "Shenzhen";
        freightService.destination = "Shanghai";
        document.specificInfo.freightServices.add(freightService);
        document.remarks.paymentChannel = "BANK";
        document.remarks.transactionNumber = null;

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings).extracting(finding -> finding.ruleId)
                .doesNotContain("payment-info-remark-rule");
    }

    @Test
    void shouldRequireBankInfosWhenDisplayFlagsAreEnabledInFullCompliance() {
        InvoiceDocument missingBankInfoDocument = baseDocument();
        GenerationComplianceContext generationContext = new GenerationComplianceContext();
        generationContext.flags.showBuyerBankInfoFlag = "Y";
        generationContext.flags.showSellerBankInfoFlag = "Y";

        ValidationResult missingBankInfoResult = validationEngine.validate(missingBankInfoDocument, generationContext,
                ValidationScope.FULL_COMPLIANCE);

        assertThat(missingBankInfoResult.findings)
                .filteredOn(finding -> "bank-info-remark-rule".equals(finding.ruleId))
                .extracting(finding -> finding.severity)
                .contains("ERROR");

        InvoiceDocument completeBankInfoDocument = baseDocument();
        completeBankInfoDocument.remarks.bankInfos.add(bankInfo("buyer", "BUYER BANK", "6217000000000000000"));
        completeBankInfoDocument.remarks.bankInfos.add(bankInfo("seller", "SELLER BANK", "6222020202020202"));

        ValidationResult completeBankInfoResult = validationEngine.validate(completeBankInfoDocument, generationContext,
                ValidationScope.FULL_COMPLIANCE);

        assertThat(completeBankInfoResult.findings)
                .filteredOn(finding -> "bank-info-remark-rule".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldReportRemarkCoreFieldLengthViolations() {
        InvoiceDocument document = baseDocument();
        document.remarks.remark = "R".repeat(451);
        document.remarks.payee = "P".repeat(151);
        document.remarks.reviewer = "V".repeat(76);
        document.remarks.drawer = "D".repeat(301);

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "remark-core-field-length".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey)
                .containsExactlyInAnyOrder("remarks.remark", "remarks.payee", "remarks.reviewer", "remarks.drawer");
    }

    @Test
    void shouldAcceptRemarkCoreFieldsAtSpecBoundary() {
        InvoiceDocument document = baseDocument();
        document.remarks.remark = "R".repeat(450);
        document.remarks.payee = "P".repeat(150);
        document.remarks.reviewer = "V".repeat(75);
        document.remarks.drawer = "D".repeat(300);

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "remark-core-field-length".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldWarnWhenRemarkLayoutOrderIsInvalid() {
        InvoiceDocument document = baseDocument();
        document.remarks.payee = "Payee A";
        document.remarks.reviewer = "Reviewer A";
        document.remarks.paymentChannel = "BANK";
        document.remarks.transactionNumber = "TXN-001";
        document.remarks.remark = """
                Payment Channel:BANK; Transaction Number:TXN-001;
                Payee: Payee A; Reviewer: Reviewer A;
                """;

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings).extracting(finding -> finding.ruleId)
                .contains("remark-layout-order-rule");
    }

    @Test
    void shouldSkipRemarkLayoutOrderCheckWhenOnlyActorsExistWithoutRemarkBlock() {
        InvoiceDocument document = baseDocument();
        document.remarks.payee = "Payee A";
        document.remarks.reviewer = "Reviewer A";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "remark-layout-order-rule".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldWarnWhenQrCrcDoesNotMatchPayload() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.sourceFormat = SourceFormat.PDF.name();
        document.parseMetadata.detectedSourceFormat = SourceFormat.PDF;

        String qrPayloadPrefix = "01,32,,23442000000000130160,113.00,20241126,,";
        String validCrc = QrSupport.computePayloadPrefixCrc(qrPayloadPrefix);
        document.documentInfo.qrInfo.rawPayload = qrPayloadPrefix + validCrc;
        document.documentInfo.qrInfo.version = "01";
        document.documentInfo.qrInfo.invoiceTypeCode = "32";
        document.documentInfo.qrInfo.invoiceNumber = "23442000000000130160";
        document.documentInfo.qrInfo.amountIncludingTax = new BigDecimal("113.00");
        document.documentInfo.qrInfo.issueDate = "20241126";
        document.documentInfo.qrInfo.crc = "FFFF";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings).extracting(finding -> finding.ruleId)
                .contains("qr-crc-format");
    }

    @Test
    void shouldExplainPendingEvidenceGateWhenRealSampleQrCrcDoesNotMatch() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.fileName = "digital-special-gold-baseline.pdf";
        document.parseMetadata.sourceFormat = SourceFormat.PDF.name();
        document.parseMetadata.detectedSourceFormat = SourceFormat.PDF;

        document.documentInfo.qrInfo.rawPayload = "01,31,,24922000000041487378,1122000.00,20240801,,82E6";
        document.documentInfo.qrInfo.version = "01";
        document.documentInfo.qrInfo.invoiceTypeCode = "31";
        document.documentInfo.qrInfo.invoiceNumber = "24922000000041487378";
        document.documentInfo.qrInfo.amountIncludingTax = new BigDecimal("1122000.00");
        document.documentInfo.qrInfo.issueDate = "20240801";
        document.documentInfo.qrInfo.crc = "82E6";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "qr-crc-format".equals(finding.ruleId))
                .singleElement()
                .satisfies(finding -> assertThat(finding.message).contains("证据待补"));
    }

    @Test
    void shouldWarnWhenPdfQrIsMissing() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.sourceFormat = SourceFormat.PDF.name();
        document.parseMetadata.detectedSourceFormat = SourceFormat.PDF;

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "qr-core-fields".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey)
                .contains("documentInfo.qrInfo");
    }

    @Test
    void shouldSkipQrRulesWhenXmlSourceHasNoVisibleQrInfo() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.sourceFormat = SourceFormat.XML.name();
        document.parseMetadata.detectedSourceFormat = SourceFormat.XML;

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "qr-core-fields".equals(finding.ruleId) || "qr-crc-format".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldNotWarnForNonVisibleXmlQrFieldsWhenStructuredSubsetIsPresent() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.sourceFormat = SourceFormat.XML.name();
        document.parseMetadata.detectedSourceFormat = SourceFormat.XML;
        FieldPathAccessor.setValue(document, "documentInfo.qrInfo.version", "01", SourceFormat.XML, "xml-derived");
        FieldPathAccessor.setValue(document, "documentInfo.qrInfo.invoiceTypeCode", "32", SourceFormat.XML,
                "xml-derived");
        FieldPathAccessor.setValue(document, "documentInfo.qrInfo.invoiceNumber", "23442000000000130160",
                SourceFormat.XML, "xml-derived");
        FieldPathAccessor.setValue(document, "documentInfo.qrInfo.amountIncludingTax", "113.00", SourceFormat.XML,
                "xml-derived");
        FieldPathAccessor.setValue(document, "documentInfo.qrInfo.issueDate", "20241126", SourceFormat.XML,
                "xml-derived");

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "qr-core-fields".equals(finding.ruleId) || "qr-crc-format".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldSkipQrRulesWhenOfdSourceHasNoVisibleQrInfo() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.sourceFormat = SourceFormat.OFD.name();
        document.parseMetadata.detectedSourceFormat = SourceFormat.OFD;
        document.parseMetadata.ofdParseStrategy = "embedded-xml";
        document.parseMetadata.extractionMode = "ofd-embedded-xml";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "qr-core-fields".equals(finding.ruleId) || "qr-crc-format".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldIgnoreUndeclaredXmlQrCrcValuesOutsideDirectMappedSubset() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.sourceFormat = SourceFormat.XML.name();
        document.parseMetadata.detectedSourceFormat = SourceFormat.XML;
        FieldPathAccessor.setValue(document, "documentInfo.qrInfo.version", "01", SourceFormat.XML, "xml-derived");
        FieldPathAccessor.setValue(document, "documentInfo.qrInfo.invoiceTypeCode", "32", SourceFormat.XML,
                "xml-derived");
        FieldPathAccessor.setValue(document, "documentInfo.qrInfo.invoiceNumber", "23442000000000130160",
                SourceFormat.XML, "xml-derived");
        FieldPathAccessor.setValue(document, "documentInfo.qrInfo.amountIncludingTax", "113.00", SourceFormat.XML,
                "xml-derived");
        FieldPathAccessor.setValue(document, "documentInfo.qrInfo.issueDate", "20241126", SourceFormat.XML,
                "xml-derived");
        document.documentInfo.qrInfo.crc = "ZZZZ";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "qr-core-fields".equals(finding.ruleId) || "qr-crc-format".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldValidateQrRulesWhenOfdSourceCarriesQrFields() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.sourceFormat = SourceFormat.OFD.name();
        document.parseMetadata.detectedSourceFormat = SourceFormat.OFD;
        document.parseMetadata.ofdParseStrategy = "layout";
        document.parseMetadata.extractionMode = "ofd-layout";
        String qrPayloadPrefix = "01,32,,23442000000000130160,113.00,20241126,,";
        String validCrc = QrSupport.computePayloadPrefixCrc(qrPayloadPrefix);
        QrSupport.populateFromRawPayload(document, qrPayloadPrefix + validCrc, SourceFormat.OFD, "qr-code");
        document.documentInfo.qrInfo.crc = "ZZZZ";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "qr-crc-format".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey)
                .contains("documentInfo.qrInfo.crc");
    }

    @Test
    void shouldIgnoreUndeclaredOfdEmbeddedXmlQrCrcValuesOutsideDirectMappedSubset() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.sourceFormat = SourceFormat.OFD.name();
        document.parseMetadata.detectedSourceFormat = SourceFormat.OFD;
        document.parseMetadata.ofdParseStrategy = "embedded-xml";
        document.parseMetadata.extractionMode = "ofd-embedded-xml";
        FieldPathAccessor.setValue(document, "documentInfo.qrInfo.version", "01", SourceFormat.OFD, "xml-derived");
        FieldPathAccessor.setValue(document, "documentInfo.qrInfo.invoiceTypeCode", "32", SourceFormat.OFD,
                "xml-derived");
        FieldPathAccessor.setValue(document, "documentInfo.qrInfo.invoiceNumber", "23442000000000130160",
                SourceFormat.OFD, "xml-derived");
        FieldPathAccessor.setValue(document, "documentInfo.qrInfo.amountIncludingTax", "113.00", SourceFormat.OFD,
                "xml-derived");
        FieldPathAccessor.setValue(document, "documentInfo.qrInfo.issueDate", "20241126", SourceFormat.OFD,
                "xml-derived");
        document.documentInfo.qrInfo.crc = "ZZZZ";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "qr-core-fields".equals(finding.ruleId) || "qr-crc-format".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldSkipQrRulesWhenOfdTextFallbackHasNoVisibleQrInfo() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.sourceFormat = SourceFormat.OFD.name();
        document.parseMetadata.detectedSourceFormat = SourceFormat.OFD;
        document.parseMetadata.ofdParseStrategy = "text-fallback";
        document.parseMetadata.extractionMode = "ofd-layout-text";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "qr-core-fields".equals(finding.ruleId) || "qr-crc-format".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldIgnoreInternalQrValuesOnOfdTextFallbackWithoutDeclaredQrSource() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.sourceFormat = SourceFormat.OFD.name();
        document.parseMetadata.detectedSourceFormat = SourceFormat.OFD;
        document.parseMetadata.ofdParseStrategy = "text-fallback";
        document.parseMetadata.extractionMode = "ofd-layout-text";
        document.documentInfo.qrInfo.version = "01";
        document.documentInfo.qrInfo.invoiceTypeCode = "32";
        document.documentInfo.qrInfo.invoiceNumber = "23442000000000130160";
        document.documentInfo.qrInfo.amountIncludingTax = new BigDecimal("113.00");
        document.documentInfo.qrInfo.issueDate = "20241126";
        document.documentInfo.qrInfo.crc = "ZZZZ";

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "qr-core-fields".equals(finding.ruleId) || "qr-crc-format".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldComputeQrCrcUsingTrailingCommaAfterSeventhField() {
        String rawPayload = "01,32,,23442000000000130160,113.00,20241126,123456,0000";
        String expectedCrc = QrSupport.computePayloadPrefixCrc("01,32,,23442000000000130160,113.00,20241126,123456,");

        assertThat(QrSupport.computePayloadCrc(rawPayload)).isEqualTo(expectedCrc);
    }

    @Test
    void shouldAcceptMatchingQrCrc() {
        InvoiceDocument document = baseDocument();
        document.parseMetadata.sourceFormat = SourceFormat.PDF.name();
        document.parseMetadata.detectedSourceFormat = SourceFormat.PDF;

        String qrPayloadPrefix = "01,32,,23442000000000130160,113.00,20241126,,";
        String validCrc = QrSupport.computePayloadPrefixCrc(qrPayloadPrefix);
        document.documentInfo.qrInfo.rawPayload = qrPayloadPrefix + validCrc;
        document.documentInfo.qrInfo.version = "01";
        document.documentInfo.qrInfo.invoiceTypeCode = "32";
        document.documentInfo.qrInfo.invoiceNumber = "23442000000000130160";
        document.documentInfo.qrInfo.amountIncludingTax = new BigDecimal("113.00");
        document.documentInfo.qrInfo.issueDate = "20241126";
        document.documentInfo.qrInfo.crc = validCrc;

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "qr-crc-format".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldAllowWellOrderedRemarkLayout() {
        InvoiceDocument document = baseDocument();
        document.remarks.payee = "Payee A";
        document.remarks.reviewer = "Reviewer A";
        document.remarks.paymentChannel = "BANK";
        document.remarks.transactionNumber = "TXN-001";
        document.remarks.remark = """
                Additional remark;
                Payee: Payee A; Reviewer: Reviewer A;
                Payment Channel:BANK; Transaction Number:TXN-001;
                """;

        ValidationResult result = validationEngine.validate(document, null, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "remark-layout-order-rule".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldAllowWellOrderedRemarkLayoutWithChineseMarkers() {
        InvoiceDocument document = baseDocument();
        document.remarks.payee = "Payee A";
        document.remarks.reviewer = "Reviewer A";
        document.remarks.paymentChannel = "BANK";
        document.remarks.transactionNumber = "TXN-001";
        document.remarks.bankInfos.add(bankInfo("buyer", "BUYER BANK", "6217000000000000000"));
        document.remarks.bankInfos.add(bankInfo("seller", "SELLER BANK", "6222020202020202"));
        document.remarks.remark = """
                购方开户银行:BUYER BANK; 银行账号:6217000000000000000;
                销方开户银行:SELLER BANK; 银行账号:6222020202020202;
                附加要素信息;
                收款人:Payee A; 复核人:Reviewer A;
                支付渠道:BANK; 交易单号:TXN-001;
                """;

        GenerationComplianceContext generationContext = new GenerationComplianceContext();
        generationContext.flags.showBuyerBankInfoFlag = "Y";
        generationContext.flags.showSellerBankInfoFlag = "Y";

        ValidationResult result = validationEngine.validate(document, generationContext, ValidationScope.DOCUMENT_ONLY);

        assertThat(result.findings)
                .filteredOn(finding -> "remark-layout-order-rule".equals(finding.ruleId))
                .isEmpty();
    }

    @Test
    void shouldWarnForMissingGenerationContextInFullCompliance() {
        InvoiceDocument document = baseDocument();
        document.specificInfo.differentialTaxation.deduction = new BigDecimal("10.00");
        document.documentInfo.label = "差额征税";
        document.lineItems.clear();
        document.lineItems.add(lineItem("1", "1.00", "100.00", "100.00", "13.00"));

        ValidationResult withoutContext = validationEngine.validate(document, null, ValidationScope.FULL_COMPLIANCE);
        ValidationResult withEmptyContext = validationEngine.validate(document, new GenerationComplianceContext(),
                ValidationScope.FULL_COMPLIANCE);

        assertThat(withoutContext.findings).extracting(finding -> finding.ruleId)
                .contains("generation-context-presence");
        assertThat(withEmptyContext.findings).extracting(finding -> finding.ruleId)
                .contains("differential-tax-required-fields");
        assertThat(withEmptyContext.findings)
                .filteredOn(finding -> "differential-tax-required-fields".equals(finding.ruleId))
                .extracting(finding -> finding.severity)
                .containsOnly("ERROR");
    }

    @Test
    void shouldRequireRedInvoiceConfirmationContextInFullCompliance() {
        InvoiceDocument document = redInvoiceDocument();
        GenerationComplianceContext generationContext = new GenerationComplianceContext();

        ValidationResult result = validationEngine.validate(document, generationContext, ValidationScope.FULL_COMPLIANCE);

        assertThat(result.findings)
                .filteredOn(finding -> "red-invoice-confirmation-match".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey)
                .contains(
                        "generationContext.redInvoiceContext.originalBlueInvoiceNumber",
                        "generationContext.redInvoiceContext.creditNoteNumber",
                        "generationContext.redInvoiceContext.confirmationSummary");
    }

    @Test
    void shouldReportRedInvoiceConfirmationMismatchInFullCompliance() {
        InvoiceDocument document = redInvoiceDocument();
        GenerationComplianceContext generationContext = matchingRedInvoiceContext(document);
        generationContext.redInvoiceContext.confirmationSummary.buyerTaxId = "91350100MA00000999";
        generationContext.redInvoiceContext.confirmationSummary.amountIncludingTax = new BigDecimal("114.00");
        generationContext.redInvoiceContext.confirmationSummary.lineItems.get(0).taxAmount = new BigDecimal("14.00");

        ValidationResult result = validationEngine.validate(document, generationContext, ValidationScope.FULL_COMPLIANCE);

        assertThat(result.findings)
                .filteredOn(finding -> "red-invoice-confirmation-match".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey)
                .contains("buyer.taxId", "totals.amountIncludingTax", "lineItems[0].taxAmount");
    }

    @Test
    void shouldReportRedInvoiceConfirmationStateViolationInFullCompliance() {
        InvoiceDocument document = redInvoiceDocument();
        GenerationComplianceContext generationContext = matchingRedInvoiceContext(document);
        generationContext.redInvoiceContext.confirmationStatusCode = "02";
        generationContext.redInvoiceContext.confirmationUsedFlag = "Y";
        generationContext.redInvoiceContext.confirmationValidFlag = "N";

        ValidationResult result = validationEngine.validate(document, generationContext, ValidationScope.FULL_COMPLIANCE);

        assertThat(result.findings)
                .filteredOn(finding -> "red-invoice-confirmation-match".equals(finding.ruleId))
                .extracting(finding -> finding.fieldKey)
                .contains(
                        "generationContext.redInvoiceContext.confirmationStatusCode",
                        "generationContext.redInvoiceContext.confirmationUsedFlag",
                        "generationContext.redInvoiceContext.confirmationValidFlag");
    }

    @Test
    void shouldAllowMatchingRedInvoiceConfirmationContextInFullCompliance() {
        InvoiceDocument document = redInvoiceDocument();
        GenerationComplianceContext generationContext = matchingRedInvoiceContext(document);

        ValidationResult result = validationEngine.validate(document, generationContext, ValidationScope.FULL_COMPLIANCE);

        assertThat(result.findings)
                .filteredOn(finding -> "red-invoice-confirmation-match".equals(finding.ruleId))
                .isEmpty();
    }

    private InvoiceDocument baseDocument() {
        InvoiceDocument document = new InvoiceDocument();
        document.parseMetadata.sourceFormat = SourceFormat.XML.name();
        document.parseMetadata.detectedSourceFormat = SourceFormat.XML;
        document.documentInfo.invoiceNumber = "23442000000000130160";
        document.documentInfo.issueDate = "2024-11-26 10:11:12";
        document.documentInfo.invoiceTypeCode = "02";
        document.documentInfo.invoiceTypeName = "普通发票";
        document.documentInfo.title = "电子发票（普通发票）";
        document.documentInfo.redBlueFlag = "0";
        document.seller.name = "Seller Co";
        document.seller.taxId = "91350100MA00000001";
        document.buyer.name = "Buyer Co";
        document.buyer.taxId = "91350100MA00000002";
        document.totals.amountExcludingTax = new BigDecimal("100.00");
        document.totals.taxAmount = new BigDecimal("13.00");
        document.totals.amountIncludingTax = new BigDecimal("113.00");
        document.remarks.drawer = "drawer";
        document.lineItems.add(lineItem("1", "1.00", "100.00", "100.00", "13.00"));
        return document;
    }

    private InvoiceDocument.LineItem lineItem(String serialNumber, String count, String price, String amount,
            String taxAmount) {
        InvoiceDocument.LineItem lineItem = new InvoiceDocument.LineItem();
        lineItem.serialNumber = serialNumber;
        lineItem.name = "service";
        lineItem.count = count == null ? null : new BigDecimal(count);
        lineItem.price = price == null ? null : new BigDecimal(price);
        lineItem.amount = amount == null ? null : new BigDecimal(amount);
        lineItem.taxAmount = taxAmount == null ? null : new BigDecimal(taxAmount);
        return lineItem;
    }

    private InvoiceDocument.BankInfo bankInfo(String party, String bankName, String bankAccount) {
        InvoiceDocument.BankInfo bankInfo = new InvoiceDocument.BankInfo();
        bankInfo.party = party;
        bankInfo.bankName = bankName;
        bankInfo.bankAccount = bankAccount;
        return bankInfo;
    }

    private InvoiceDocument redInvoiceDocument() {
        InvoiceDocument document = baseDocument();
        document.specificInfo.redEInvoice.originalInvoiceCode = "23442000000000130159";
        document.specificInfo.redEInvoice.creditNoteNumber = "CN202411270001";
        document.documentInfo.title = "电子发票（普通发票）";
        document.documentInfo.invoiceTypeName = "普通发票";
        document.totals.amountExcludingTax = new BigDecimal("-100.00");
        document.totals.taxAmount = new BigDecimal("-13.00");
        document.totals.amountIncludingTax = new BigDecimal("-113.00");
        document.lineItems.clear();

        InvoiceDocument.LineItem lineItem = lineItem("1", "1.00", "100.00", "-100.00", "-13.00");
        lineItem.model = "A-01";
        lineItem.unit = "项";
        lineItem.taxRate = new BigDecimal("0.13");
        lineItem.taxRateDisplay = "13%";
        lineItem.taxClassificationCode = "3070101010000000000";
        lineItem.amountIncludingTax = new BigDecimal("-113.00");
        document.lineItems.add(lineItem);
        return document;
    }

    private GenerationComplianceContext matchingRedInvoiceContext(InvoiceDocument document) {
        GenerationComplianceContext generationContext = new GenerationComplianceContext();
        generationContext.redInvoiceContext.originalBlueInvoiceNumber = document.specificInfo.redEInvoice.originalInvoiceCode;
        generationContext.redInvoiceContext.creditNoteNumber = document.specificInfo.redEInvoice.creditNoteNumber;

        GenerationComplianceContext.ConfirmationSummary summary = generationContext.redInvoiceContext.confirmationSummary;
        summary.invoiceTypeCode = document.documentInfo.invoiceTypeCode;
        summary.invoiceTypeName = document.documentInfo.invoiceTypeName;
        summary.sellerName = document.seller.name;
        summary.sellerTaxId = document.seller.taxId;
        summary.buyerName = document.buyer.name;
        summary.buyerTaxId = document.buyer.taxId;
        summary.amountExcludingTax = document.totals.amountExcludingTax.abs();
        summary.taxAmount = document.totals.taxAmount.abs();
        summary.amountIncludingTax = document.totals.amountIncludingTax.abs();
        summary.lineItems = new ArrayList<>();
        for (InvoiceDocument.LineItem lineItem : document.lineItems) {
            GenerationComplianceContext.ConfirmationLineItem confirmationLineItem = new GenerationComplianceContext.ConfirmationLineItem();
            confirmationLineItem.name = lineItem.name;
            confirmationLineItem.model = lineItem.model;
            confirmationLineItem.unit = lineItem.unit;
            confirmationLineItem.count = lineItem.count;
            confirmationLineItem.price = lineItem.price;
            confirmationLineItem.amount = lineItem.amount == null ? null : lineItem.amount.abs();
            confirmationLineItem.taxRate = lineItem.taxRate;
            confirmationLineItem.taxRateDisplay = lineItem.taxRateDisplay;
            confirmationLineItem.taxAmount = lineItem.taxAmount == null ? null : lineItem.taxAmount.abs();
            confirmationLineItem.amountIncludingTax = lineItem.amountIncludingTax == null ? null : lineItem.amountIncludingTax.abs();
            confirmationLineItem.taxClassificationCode = lineItem.taxClassificationCode;
            summary.lineItems.add(confirmationLineItem);
        }
        return generationContext;
    }

    private String invoiceTypeTag(String code) {
        return specCatalog.getInvoiceTypes().stream()
                .filter(invoiceType -> code.equals(invoiceType.code))
                .map(invoiceType -> invoiceType.tagText)
                .findFirst()
                .orElseThrow();
    }
}

