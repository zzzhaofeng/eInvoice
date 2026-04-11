package com.zhaofeng.einvoice.core.spec;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

class SpecCatalogTest {

    @Test
    void shouldLoadFirstPassSpecAssets() {
        SpecCatalog specCatalog = new SpecCatalog();

        assertThat(specCatalog.getFieldCatalog()).isNotEmpty();
        assertThat(specCatalog.getInvoiceTypeRegistry()).isNotEmpty();
        assertThat(specCatalog.getXmlMappingRegistry()).isNotEmpty();
        assertThat(specCatalog.getValidationRules()).isNotEmpty();
        assertThat(specCatalog.getPdfLayoutProfiles()).isNotEmpty();
        assertThat(specCatalog.getQrCrcEvidenceCatalog()).isNotEmpty();
        assertThat(specCatalog.getNormativeMatrix()).isNotEmpty();
    }

    @Test
    void shouldExposeImplementedValidationRulesWithoutDuplicateIds() {
        SpecCatalog specCatalog = new SpecCatalog();

        Map<String, Long> ruleIdCounts = specCatalog.getValidationRules().stream()
                .collect(Collectors.groupingBy(rule -> rule.id, Collectors.counting()));

        assertThat(ruleIdCounts.values()).allMatch(count -> count == 1L);
        assertThat(specCatalog.getValidationRules().stream()
                .filter(rule -> "issue-date-format".equals(rule.id)
                        || "invoice-type-code-range".equals(rule.id)
                        || "header-invoice-type-dictionary".equals(rule.id)
                        || "generation-context-presence".equals(rule.id)
                        || "red-blue-flag-range".equals(rule.id)
                        || "line-item-amount-formula".equals(rule.id)
                        || "line-item-amount-sum".equals(rule.id)
                        || "line-item-tax-formula".equals(rule.id)
                        || "line-item-tax-calculation-sum".equals(rule.id)
                        || "line-item-field-format".equals(rule.id)
                        || "line-item-dictionary".equals(rule.id)
                        || "serial-number-increment".equals(rule.id)
                        || "medical-list-serial-number-check".equals(rule.id)
                        || "medical-province-custom-element-count-match".equals(rule.id)
                        || "medical-province-custom-element-name-content-pair".equals(rule.id)
                        || "medical-org-type-mutual-exclusive".equals(rule.id)
                        || "medical-insurance-type-mutual-exclusive".equals(rule.id)
                        || "medical-insurance-type-range".equals(rule.id)
                        || "medical-gender-range".equals(rule.id)
                        || "medical-date-format".equals(rule.id)
                         || "medical-id-field-length".equals(rule.id)
                         || "medical-basic-field-length".equals(rule.id)
                         || "medical-payment-amount-format".equals(rule.id)
                         || "medical-list-field-format".equals(rule.id)
                         || "medical-inpatient-fee-detail-quantity-length".equals(rule.id)
                         || "medical-inpatient-fee-detail-reference-match".equals(rule.id)
                         || "medical-inpatient-fee-detail-amount-match".equals(rule.id)
                         || "medical-invoice-detail-amount-sum-match".equals(rule.id)
                         || "medical-invoice-detail-tax-sum-match".equals(rule.id)
                         || "party-contact-field-length".equals(rule.id)
                         || "platform-number-field-length".equals(rule.id)
                         || "construction-service-field-format".equals(rule.id)
                         || "tax-id-format".equals(rule.id)
                         || "natural-person-buyer-name-suffix".equals(rule.id)
                         || "remark-core-field-length".equals(rule.id)
                         || "specific-element-type-match".equals(rule.id)
                         || "differential-tax-required-fields".equals(rule.id)
                         || "differential-tax-line-tax-formula".equals(rule.id)
                        || "red-invoice-field-length".equals(rule.id)
                        || "red-invoice-confirmation-match".equals(rule.id)
                        || "vehicle-vessel-tax-total-balance".equals(rule.id)
                        || "real-estate-lease-field-format".equals(rule.id)
                         || "real-estate-sale-field-format".equals(rule.id)
                         || "real-estate-sale-approved-tax-price-required-fields".equals(rule.id)
                         || "payment-info-remark-rule".equals(rule.id)
                         || "bank-info-remark-rule".equals(rule.id)
                         || "remark-layout-order-rule".equals(rule.id)
                         || "xml-version-v4-035".equals(rule.id)
                         || "label-rule".equals(rule.id))
                .allMatch(rule -> rule.implemented))
                .isTrue();
    }

    @Test
    void shouldKeepHeaderTypeSplitAndValidationRuleAssetsAligned() {
        SpecCatalog specCatalog = new SpecCatalog();

        SpecAssetModels.FieldCatalogEntry invoiceTypeCodeField = specCatalog.findField("documentInfo.invoiceTypeCode")
                .orElseThrow();
        assertThat(invoiceTypeCodeField.description)
                .contains("基础数电票种代码")
                .contains("已拆分到 documentInfo.generalOrSpecialVatCode / documentInfo.generalOrSpecialVatName");

        SpecAssetModels.ValidationRuleDefinition generationContextRule = specCatalog.getValidationRules().stream()
                .filter(rule -> "generation-context-presence".equals(rule.id))
                .findFirst()
                .orElseThrow();
        assertThat(generationContextRule.implemented).isTrue();
        assertThat(generationContextRule.scope).isEqualTo("FULL_COMPLIANCE");

        SpecAssetModels.ValidationRuleDefinition redConfirmationRule = specCatalog.getValidationRules().stream()
                .filter(rule -> "red-invoice-confirmation-match".equals(rule.id))
                .findFirst()
                .orElseThrow();
        assertThat(redConfirmationRule.implemented).isTrue();
        assertThat(redConfirmationRule.scope).isEqualTo("FULL_COMPLIANCE");
    }

    @Test
    void shouldLoadNormativeMatrixAndExposeBlockedEvidenceBoundaries() {
        SpecCatalog specCatalog = new SpecCatalog();

        SpecAssetModels.NormativeMatrixEntry civilAviationHeader = specCatalog
                .findNormativeMatrixEntry("invoiceType.civil_aviation.header")
                .orElseThrow();
        assertThat(civilAviationHeader.evidenceStatus).isEqualTo("normative");
        assertThat(civilAviationHeader.blocked).isFalse();

        SpecAssetModels.NormativeMatrixEntry civilAviationDetail = specCatalog
                .findNormativeMatrixEntry("invoiceType.civil_aviation.detail")
                .orElseThrow();
        assertThat(civilAviationDetail.evidenceStatus).isEqualTo("blocked");
        assertThat(civilAviationDetail.blocked).isTrue();
        assertThat(civilAviationDetail.attributes.get("blockedReason")).isEqualTo("header-only-evidence");
        assertThat(civilAviationDetail.attributes.get("publicSurface")).isEqualTo("header-only");
        assertThat(String.valueOf(civilAviationDetail.attributes.get("blockedPublicFields")))
                .contains("lineItems", "specificInfo.*");

        SpecAssetModels.NormativeMatrixEntry railwayHeader = specCatalog
                .findNormativeMatrixEntry("invoiceType.railway.header")
                .orElseThrow();
        assertThat(railwayHeader.evidenceStatus).isEqualTo("normative");
        assertThat(railwayHeader.blocked).isFalse();

        SpecAssetModels.NormativeMatrixEntry railwayDetail = specCatalog
                .findNormativeMatrixEntry("invoiceType.railway.detail")
                .orElseThrow();
        assertThat(railwayDetail.evidenceStatus).isEqualTo("blocked");
        assertThat(railwayDetail.blocked).isTrue();
        assertThat(railwayDetail.attributes.get("blockedReason")).isEqualTo("header-only-evidence");
        assertThat(railwayDetail.attributes.get("publicSurface")).isEqualTo("header-only");
        assertThat(String.valueOf(railwayDetail.attributes.get("blockedPublicFields")))
                .contains("lineItems", "specificInfo.*");

        assertThat(specCatalog.resolveEvidenceFlags(java.util.List.of("civil_aviation"),
                com.zhaofeng.einvoice.core.model.SourceFormat.PDF))
                .contains("blocked:invoiceType.civil_aviation.detail");
        assertThat(specCatalog.resolveEvidenceFlags(java.util.List.of("railway"), com.zhaofeng.einvoice.core.model.SourceFormat.PDF))
                .contains("blocked:invoiceType.railway.detail");
    }

    @Test
    void shouldKeepRemarkPaymentAndQrCrcAssetsAlignedToCurrentSemantics() {
        SpecCatalog specCatalog = new SpecCatalog();

        SpecAssetModels.FieldCatalogEntry paymentChannel = specCatalog.findField("remarks.paymentChannel")
                .orElseThrow();
        assertThat(paymentChannel.description).contains("条件展示信息", "NOT_VISIBLE");

        SpecAssetModels.FieldCatalogEntry transactionNumber = specCatalog.findField("remarks.transactionNumber")
                .orElseThrow();
        assertThat(transactionNumber.description).contains("条件展示信息", "NOT_VISIBLE");

        SpecAssetModels.ValidationRuleDefinition qrCrcRule = specCatalog.getValidationRules().stream()
                .filter(rule -> "qr-crc-format".equals(rule.id))
                .findFirst()
                .orElseThrow();
        assertThat(qrCrcRule.description).contains("当前实现校验", "证据门禁约束");
        assertThat(qrCrcRule.description).doesNotContain("CRC16_X25");

        SpecAssetModels.ValidationRuleDefinition qrCoreRule = specCatalog.getValidationRules().stream()
                .filter(rule -> "qr-core-fields".equals(rule.id))
                .findFirst()
                .orElseThrow();
        assertThat(qrCoreRule.description).contains("当前来源路径可见", "direct-mapped 子集");

        SpecAssetModels.QrCrcEvidenceEntry realSampleEvidence = specCatalog.getQrCrcEvidenceCatalog().stream()
                .filter(entry -> "base-digital-special-gold-baseline-pdf".equals(entry.sampleId))
                .findFirst()
                .orElseThrow();
        assertThat(realSampleEvidence.sampleName).isEqualTo("digital-special-gold-baseline.pdf");
        assertThat(realSampleEvidence.evidenceStatus).isEqualTo("pending");
        assertThat(realSampleEvidence.note).contains("需继续补证据");
        assertThat(realSampleEvidence.attributes.get("gateDecision")).isEqualTo("pending-warn");
        assertThat(asStringList(realSampleEvidence.attributes.get("promotionConditions")))
                .containsExactly(
                        "official-example-or-spec-evidence",
                        "two-independent-real-samples-across-two-type-codes");

        SpecAssetModels.NormativeMatrixEntry qrCrcEvidence = specCatalog
                .findNormativeMatrixEntry("evidence.qr-crc.base-digital-special.gold-baseline")
                .orElseThrow();
        assertThat(qrCrcEvidence.evidenceStatus).isEqualTo("pending");
        assertThat(qrCrcEvidence.attributes.get("sampleId")).isEqualTo("base-digital-special-gold-baseline-pdf");
        assertThat(qrCrcEvidence.attributes.get("ruleId")).isEqualTo("qr-crc-format");
        assertThat(qrCrcEvidence.attributes.get("gateDecision")).isEqualTo("pending-warn");
        assertThat(asStringList(qrCrcEvidence.attributes.get("specLineRanges"))).contains("5824-5875");
    }

    @Test
    void shouldMarkPdfExtractedFieldsAsPdfVisibleInFieldCatalog() {
        SpecCatalog specCatalog = new SpecCatalog();

        Map<String, SpecAssetModels.FieldCatalogEntry> fieldsByKey = specCatalog.getFieldCatalog().stream()
                .collect(Collectors.toMap(field -> field.key, field -> field, (left, right) -> left));
        Set<String> pdfParsedButNotProfileFields = Set.of(
                "buyer.bankName",
                "buyer.bankAccount",
                "seller.bankName",
                "seller.bankAccount",
                "specificInfo.medicalServiceOutpatient.provinceCustomElements",
                "specificInfo.medicalServiceOutpatient.otherDetails",
                "specificInfo.medicalServicesInpatient.provinceCustomElements",
                "specificInfo.medicalServicesInpatient.otherDetails",
                "specificInfo.medicalServicesInpatient.feeDetails");
        Set<String> pdfFieldKeys = specCatalog.getPdfLayoutProfiles().stream()
                .flatMap(profile -> profile.fieldRules.stream())
                .map(rule -> rule.fieldKey)
                .collect(Collectors.toSet());
        pdfFieldKeys.addAll(pdfParsedButNotProfileFields);

        assertThat(pdfFieldKeys.stream()
                .filter(fieldKey -> !fieldsByKey.containsKey(fieldKey))
                .sorted()
                .toList()).isEmpty();
        assertThat(pdfFieldKeys.stream()
                .filter(fieldKey -> !fieldsByKey.get(fieldKey).visibleSources.contains("PDF"))
                .sorted()
                .toList()).isEmpty();
    }

    @Test
    void shouldRegisterSpecificInfoContainerFieldsReferencedByParsers() {
        SpecCatalog specCatalog = new SpecCatalog();

        Map<String, SpecAssetModels.FieldCatalogEntry> fieldsByKey = specCatalog.getFieldCatalog().stream()
                .collect(Collectors.toMap(field -> field.key, field -> field, (left, right) -> left));

        assertThat(Set.of(
                "specificInfo.agriculturalProductsSales",
                "specificInfo.agriculturalProductsPurchase",
                "specificInfo.photovoltaicPurchase",
                "specificInfo.rareEarth",
                "specificInfo.refinedOil",
                "specificInfo.tobacco",
                "specificInfo.electronicTobacco",
                "specificInfo.differentialTaxation",
                "specificInfo.redEInvoice",
                "specificInfo.constructionServices",
                "specificInfo.realEstateSales",
                "specificInfo.tractorAndHarvester",
                "specificInfo.realEstateLease",
                "specificInfo.freightServices",
                "specificInfo.passengerTransportations",
                "specificInfo.taxationOfVehicleAndVesselUseTax",
                "specificInfo.medicalServiceOutpatient",
                "specificInfo.medicalServicesInpatient").stream()
                .filter(fieldKey -> !fieldsByKey.containsKey(fieldKey))
                .sorted()
                .toList()).isEmpty();
    }

    @Test
    void shouldExposeContainerOnlySpecificInfoBoundariesInFieldCatalogAndMatrix() {
        SpecCatalog specCatalog = new SpecCatalog();

        SpecAssetModels.FieldCatalogEntry agriculturalProductsSales = specCatalog
                .findField("specificInfo.agriculturalProductsSales")
                .orElseThrow();
        assertThat(agriculturalProductsSales.description).contains("容器节点", "证据门禁");

        SpecAssetModels.FieldCatalogEntry electronicTobacco = specCatalog
                .findField("specificInfo.electronicTobacco")
                .orElseThrow();
        assertThat(electronicTobacco.description).contains("容器节点", "证据门禁");

        SpecAssetModels.NormativeMatrixEntry agriculturalMatrix = specCatalog
                .findNormativeMatrixEntry("fieldGroup.specificInfo.agriculturalProductsSales")
                .orElseThrow();
        assertThat(agriculturalMatrix.evidenceStatus).isEqualTo("evidence-insufficient");
        assertThat(asStringList(agriculturalMatrix.attributes.get("fieldKeys")))
                .containsExactly("specificInfo.agriculturalProductsSales");
        assertThat(agriculturalMatrix.attributes.get("gateType")).isEqualTo("container-only");
        assertThat(asStringList(agriculturalMatrix.attributes.get("specLineRanges"))).contains("3542");

        SpecAssetModels.NormativeMatrixEntry qrXmlCapability = specCatalog
                .findNormativeMatrixEntry("capability.qr.xml")
                .orElseThrow();
        assertThat(qrXmlCapability.blocked).isFalse();
        assertThat(qrXmlCapability.evidenceStatus).isEqualTo("example-backed");
        assertThat(asStringList(qrXmlCapability.attributes.get("fieldKeys")))
                .containsExactly(
                        "documentInfo.qrInfo.version",
                        "documentInfo.qrInfo.invoiceTypeCode",
                        "documentInfo.qrInfo.invoiceNumber",
                        "documentInfo.qrInfo.amountIncludingTax",
                        "documentInfo.qrInfo.issueDate");
        assertThat(asStringList(qrXmlCapability.attributes.get("pendingFieldKeys")))
                .containsExactly("documentInfo.qrInfo.invoiceCode", "documentInfo.qrInfo.crc");
        assertThat(asStringList(qrXmlCapability.attributes.get("sourceStrategies")))
                .containsExactly("xml-derived");
        assertThat(asStringList(qrXmlCapability.attributes.get("specLineRanges"))).contains("5824-5875");
        assertThat(qrXmlCapability.notes).anyMatch(note -> note.contains("NOT_VISIBLE"));

        SpecAssetModels.NormativeMatrixEntry qrOfdCapability = specCatalog
                .findNormativeMatrixEntry("capability.qr.ofd")
                .orElseThrow();
        assertThat(qrOfdCapability.blocked).isFalse();
        assertThat(qrOfdCapability.evidenceStatus).isEqualTo("example-backed");
        assertThat(asStringList(qrOfdCapability.attributes.get("fieldKeys")))
                .containsExactly(
                        "documentInfo.qrInfo.version",
                        "documentInfo.qrInfo.invoiceTypeCode",
                        "documentInfo.qrInfo.invoiceNumber",
                        "documentInfo.qrInfo.amountIncludingTax",
                        "documentInfo.qrInfo.issueDate");
        assertThat(asStringList(qrOfdCapability.attributes.get("pendingFieldKeys")))
                .containsExactly("documentInfo.qrInfo.invoiceCode", "documentInfo.qrInfo.crc");
        assertThat(asStringList(qrOfdCapability.attributes.get("sourceStrategies")))
                .containsExactly("xml-derived", "qr-code");
        assertThat(asStringList(qrOfdCapability.attributes.get("specLineRanges"))).contains("5824-5875");
        assertThat(qrOfdCapability.notes).anyMatch(note -> note.contains("ofd-layout-text"));
    }

    @Test
    void shouldKeepRealEstateSaleRuleAssetsAlignedToSpec() {
        SpecCatalog specCatalog = new SpecCatalog();

        SpecAssetModels.ValidationRuleDefinition fieldFormatRule = specCatalog.getValidationRules().stream()
                .filter(rule -> "real-estate-sale-field-format".equals(rule.id))
                .findFirst()
                .orElseThrow();
        assertThat(fieldFormatRule.implemented).isTrue();
        assertThat(fieldFormatRule.appliesTo).containsExactlyInAnyOrder("XML", "OFD", "PDF");
        assertThat(fieldFormatRule.description).contains("varchar(28/120/28/16/1)", "number(18,2)");

        SpecAssetModels.FieldCatalogEntry warrantNumber = specCatalog
                .findField("specificInfo.realEstateSales.realEstateWarrantNumber")
                .orElseThrow();
        assertThat(warrantNumber.rules).containsExactly("real-estate-sale-field-format");

        SpecAssetModels.FieldCatalogEntry realEstateAddress = specCatalog
                .findField("specificInfo.realEstateSales.realEstateAddress")
                .orElseThrow();
        assertThat(realEstateAddress.rules).containsExactly("real-estate-sale-field-format");

        SpecAssetModels.FieldCatalogEntry realEstateUnitNumber = specCatalog
                .findField("specificInfo.realEstateSales.realEstateUnitNumber")
                .orElseThrow();
        assertThat(realEstateUnitNumber.rules).containsExactly("real-estate-sale-field-format");

        SpecAssetModels.FieldCatalogEntry actualTransactionAmountIncludingTax = specCatalog
                .findField("specificInfo.realEstateSales.actualTransactionAmountIncludingTax")
                .orElseThrow();
        assertThat(actualTransactionAmountIncludingTax.rules)
                .contains("real-estate-sale-field-format", "real-estate-sale-approved-tax-price-required-fields");

        SpecAssetModels.FieldCatalogEntry landValueAddedTaxProjectNumber = specCatalog
                .findField("specificInfo.realEstateSales.landValueAddedTaxProjectNumber")
                .orElseThrow();
        assertThat(landValueAddedTaxProjectNumber.rules).containsExactly("real-estate-sale-field-format");

        SpecAssetModels.FieldCatalogEntry crossRegionIdentifier = specCatalog
                .findField("specificInfo.realEstateSales.crossRegionIdentifier")
                .orElseThrow();
        assertThat(crossRegionIdentifier.rules).containsExactly("real-estate-sale-field-format");

        SpecAssetModels.FieldCatalogEntry approvedTaxPrice = specCatalog
                .findField("specificInfo.realEstateSales.approvedTaxPrice")
                .orElseThrow();
        assertThat(approvedTaxPrice.rules).containsExactly("real-estate-sale-field-format");
    }

    @Test
    void shouldKeepDifferentialTaxationPdfAssetsAlignedToSpec() {
        SpecCatalog specCatalog = new SpecCatalog();

        SpecAssetModels.ValidationRuleDefinition differentialTaxFormulaRule = specCatalog.getValidationRules().stream()
                .filter(rule -> "differential-tax-line-tax-formula".equals(rule.id))
                .findFirst()
                .orElseThrow();
        assertThat(differentialTaxFormulaRule.implemented).isTrue();
        assertThat(differentialTaxFormulaRule.appliesTo).containsExactlyInAnyOrder("XML", "OFD", "PDF");

        SpecAssetModels.FieldCatalogEntry differentialRoot = specCatalog
                .findField("specificInfo.differentialTaxation")
                .orElseThrow();
        assertThat(differentialRoot.visibleSources).containsExactlyInAnyOrder("XML", "OFD", "PDF");

        SpecAssetModels.FieldCatalogEntry deduction = specCatalog
                .findField("specificInfo.differentialTaxation.deduction")
                .orElseThrow();
        assertThat(deduction.visibleSources).containsExactlyInAnyOrder("XML", "OFD", "PDF");
        assertThat(deduction.rules).contains("differential-tax-required-fields", "differential-tax-line-tax-formula");

        SpecAssetModels.FieldCatalogEntry salesIncludingTax = specCatalog
                .findField("specificInfo.differentialTaxation.salesIncludingTax")
                .orElseThrow();
        assertThat(salesIncludingTax.visibleSources).containsExactlyInAnyOrder("XML", "OFD", "PDF");
        assertThat(salesIncludingTax.rules).containsExactly("differential-tax-line-tax-formula");

        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog
                .findPdfLayoutProfile("digital-differential-taxation")
                .orElseThrow();
        assertThat(profile.fieldRules)
                .extracting(fieldRule -> fieldRule.fieldKey)
                .contains("specificInfo.differentialTaxation.deduction",
                        "specificInfo.differentialTaxation.salesIncludingTax");
    }

    @Test
    void shouldKeepRealEstateLeaseRuleAssetsAlignedToSpec() {
        SpecCatalog specCatalog = new SpecCatalog();

        SpecAssetModels.ValidationRuleDefinition fieldFormatRule = specCatalog.getValidationRules().stream()
                .filter(rule -> "real-estate-lease-field-format".equals(rule.id))
                .findFirst()
                .orElseThrow();
        assertThat(fieldFormatRule.implemented).isTrue();
        assertThat(fieldFormatRule.appliesTo).containsExactlyInAnyOrder("XML", "OFD", "PDF");
        assertThat(fieldFormatRule.description).contains("varchar(28/120)", "date(40)", "yyyy-MM-dd至yyyy-MM-dd");

        SpecAssetModels.FieldCatalogEntry warrantNumber = specCatalog
                .findField("specificInfo.realEstateLease.realEstateWarrantNumber")
                .orElseThrow();
        assertThat(warrantNumber.rules).containsExactly("real-estate-lease-field-format");

        SpecAssetModels.FieldCatalogEntry realEstateAddress = specCatalog
                .findField("specificInfo.realEstateLease.realEstateAddress")
                .orElseThrow();
        assertThat(realEstateAddress.rules).containsExactly("real-estate-lease-field-format");

        SpecAssetModels.FieldCatalogEntry leaseTermBeginsAndEnds = specCatalog
                .findField("specificInfo.realEstateLease.leaseTermBeginsAndEnds")
                .orElseThrow();
        assertThat(leaseTermBeginsAndEnds.rules).containsExactly("real-estate-lease-field-format");

        SpecAssetModels.FieldCatalogEntry crossRegionIdentifier = specCatalog
                .findField("specificInfo.realEstateLease.crossRegionIdentifier")
                .orElseThrow();
        assertThat(crossRegionIdentifier.rules).containsExactly("real-estate-lease-field-format");

        SpecAssetModels.FieldCatalogEntry plateNumber = specCatalog
                .findField("specificInfo.realEstateLease.plateNumber")
                .orElseThrow();
        assertThat(plateNumber.rules).isEmpty();
    }

    @Test
    void shouldKeepRemarkCoreRuleAssetsAlignedToSpec() {
        SpecCatalog specCatalog = new SpecCatalog();

        SpecAssetModels.ValidationRuleDefinition remarkCoreRule = specCatalog.getValidationRules().stream()
                .filter(rule -> "remark-core-field-length".equals(rule.id))
                .findFirst()
                .orElseThrow();
        assertThat(remarkCoreRule.implemented).isTrue();
        assertThat(remarkCoreRule.appliesTo).containsExactlyInAnyOrder("XML", "OFD", "PDF");
        assertThat(remarkCoreRule.description).contains("450/150/75/300");

        SpecAssetModels.FieldCatalogEntry remark = specCatalog
                .findField("remarks.remark")
                .orElseThrow();
        assertThat(remark.rules).containsExactly("remark-core-field-length");

        SpecAssetModels.FieldCatalogEntry payee = specCatalog
                .findField("remarks.payee")
                .orElseThrow();
        assertThat(payee.rules).containsExactly("remark-core-field-length");

        SpecAssetModels.FieldCatalogEntry reviewer = specCatalog
                .findField("remarks.reviewer")
                .orElseThrow();
        assertThat(reviewer.rules).containsExactly("remark-core-field-length");

        SpecAssetModels.FieldCatalogEntry drawer = specCatalog
                .findField("remarks.drawer")
                .orElseThrow();
        assertThat(drawer.rules).containsExactly("required-common", "remark-core-field-length");
    }

    @Test
    void shouldKeepPartyContactRuleAssetsAlignedToSpec() {
        SpecCatalog specCatalog = new SpecCatalog();

        SpecAssetModels.ValidationRuleDefinition partyContactRule = specCatalog.getValidationRules().stream()
                .filter(rule -> "party-contact-field-length".equals(rule.id))
                .findFirst()
                .orElseThrow();
        assertThat(partyContactRule.implemented).isTrue();
        assertThat(partyContactRule.appliesTo).containsExactlyInAnyOrder("XML", "OFD", "PDF");
        assertThat(partyContactRule.description).contains("300/60/120/50");

        SpecAssetModels.FieldCatalogEntry sellerName = specCatalog.findField("seller.name").orElseThrow();
        assertThat(sellerName.rules).contains("party-contact-field-length");

        SpecAssetModels.FieldCatalogEntry sellerBankName = specCatalog.findField("seller.bankName").orElseThrow();
        assertThat(sellerBankName.visibleSources).containsExactlyInAnyOrder("XML", "OFD", "PDF");
        assertThat(sellerBankName.rules).containsExactly("party-contact-field-length");

        SpecAssetModels.FieldCatalogEntry sellerBankAccount = specCatalog.findField("seller.bankAccount").orElseThrow();
        assertThat(sellerBankAccount.visibleSources).containsExactlyInAnyOrder("XML", "OFD", "PDF");
        assertThat(sellerBankAccount.rules).containsExactly("party-contact-field-length");

        SpecAssetModels.FieldCatalogEntry buyerName = specCatalog.findField("buyer.name").orElseThrow();
        assertThat(buyerName.rules).contains("party-contact-field-length");

        SpecAssetModels.FieldCatalogEntry buyerBankName = specCatalog.findField("buyer.bankName").orElseThrow();
        assertThat(buyerBankName.visibleSources).containsExactlyInAnyOrder("XML", "OFD", "PDF");
        assertThat(buyerBankName.rules).containsExactly("party-contact-field-length");

        SpecAssetModels.FieldCatalogEntry buyerBankAccount = specCatalog.findField("buyer.bankAccount").orElseThrow();
        assertThat(buyerBankAccount.visibleSources).containsExactlyInAnyOrder("XML", "OFD", "PDF");
        assertThat(buyerBankAccount.rules).containsExactly("party-contact-field-length");
    }

    @Test
    void shouldKeepPlatformNumberRuleAssetsAlignedToSpec() {
        SpecCatalog specCatalog = new SpecCatalog();

        SpecAssetModels.ValidationRuleDefinition platformNumberRule = specCatalog.getValidationRules().stream()
                .filter(rule -> "platform-number-field-length".equals(rule.id))
                .findFirst()
                .orElseThrow();
        assertThat(platformNumberRule.implemented).isTrue();
        assertThat(platformNumberRule.appliesTo).containsExactlyInAnyOrder("XML", "OFD");
        assertThat(platformNumberRule.description).contains("20");

        SpecAssetModels.FieldCatalogEntry platformNumber = specCatalog.findField("documentInfo.platformNumber")
                .orElseThrow();
        assertThat(platformNumber.visibleSources).containsExactlyInAnyOrder("XML", "OFD");
        assertThat(platformNumber.rules).containsExactly("platform-number-field-length");
    }

    @Test
    void shouldKeepConstructionServiceRuleAssetsAlignedToSpec() {
        SpecCatalog specCatalog = new SpecCatalog();

        SpecAssetModels.ValidationRuleDefinition constructionServiceRule = specCatalog.getValidationRules().stream()
                .filter(rule -> "construction-service-field-format".equals(rule.id))
                .findFirst()
                .orElseThrow();
        assertThat(constructionServiceRule.implemented).isTrue();
        assertThat(constructionServiceRule.appliesTo).containsExactlyInAnyOrder("XML", "OFD", "PDF");
        assertThat(constructionServiceRule.description).contains("120/80/16/1");

        SpecAssetModels.FieldCatalogEntry constructionServices = specCatalog
                .findField("specificInfo.constructionServices")
                .orElseThrow();
        assertThat(constructionServices.visibleSources).containsExactlyInAnyOrder("XML", "OFD", "PDF");

        SpecAssetModels.FieldCatalogEntry occurredSite = specCatalog
                .findField("specificInfo.constructionServices.occurredSite")
                .orElseThrow();
        assertThat(occurredSite.visibleSources).containsExactlyInAnyOrder("XML", "OFD", "PDF");
        assertThat(occurredSite.rules).containsExactly("construction-service-field-format");

        SpecAssetModels.FieldCatalogEntry itemName = specCatalog
                .findField("specificInfo.constructionServices.itemName")
                .orElseThrow();
        assertThat(itemName.visibleSources).containsExactlyInAnyOrder("XML", "OFD", "PDF");
        assertThat(itemName.rules).containsExactly("construction-service-field-format");

        SpecAssetModels.FieldCatalogEntry landValueAddedTaxProjectNumber = specCatalog
                .findField("specificInfo.constructionServices.landValueAddedTaxProjectNumber")
                .orElseThrow();
        assertThat(landValueAddedTaxProjectNumber.visibleSources).containsExactlyInAnyOrder("XML", "OFD", "PDF");
        assertThat(landValueAddedTaxProjectNumber.rules).containsExactly("construction-service-field-format");

        SpecAssetModels.FieldCatalogEntry crossRegionIdentifier = specCatalog
                .findField("specificInfo.constructionServices.crossRegionIdentifier")
                .orElseThrow();
        assertThat(crossRegionIdentifier.visibleSources).containsExactlyInAnyOrder("XML", "OFD", "PDF");
        assertThat(crossRegionIdentifier.rules).containsExactly("construction-service-field-format");

        SpecAssetModels.FieldCatalogEntry constructionDetails = specCatalog
                .findField("specificInfo.constructionServices.details")
                .orElseThrow();
        assertThat(constructionDetails.visibleSources).containsExactly("PDF");
        assertThat(constructionDetails.type).isEqualTo("object-list");

        SpecAssetModels.FieldCatalogEntry constructionDetailOccurredSite = specCatalog
                .findField("specificInfo.constructionServices.details.occurredSite")
                .orElseThrow();
        assertThat(constructionDetailOccurredSite.visibleSources).containsExactly("PDF");
        assertThat(constructionDetailOccurredSite.rules).containsExactly("construction-service-field-format");

        SpecAssetModels.FieldCatalogEntry constructionDetailAmount = specCatalog
                .findField("specificInfo.constructionServices.details.amount")
                .orElseThrow();
        assertThat(constructionDetailAmount.visibleSources).containsExactly("PDF");
        assertThat(constructionDetailAmount.rules).isEmpty();
    }

    @Test
    void shouldExposeLayoutBackedProfilesForTollAndConstructionService() {
        SpecCatalog specCatalog = new SpecCatalog();

        SpecAssetModels.PdfLayoutProfileDefinition tollProfile = specCatalog
                .findPdfLayoutProfile("digital-toll")
                .orElseThrow();
        assertThat(tollProfile.anchors).isNotEmpty();
        assertThat(tollProfile.regions)
                .extracting(region -> region.id)
                .contains("toll-line-items");

        SpecAssetModels.PdfLayoutProfileDefinition constructionProfile = specCatalog
                .findPdfLayoutProfile("digital-construction-service")
                .orElseThrow();
        assertThat(constructionProfile.anchors).isNotEmpty();
        assertThat(constructionProfile.regions)
                .extracting(region -> region.id)
                .contains("construction-service-line-items");

        SpecAssetModels.NormativeMatrixEntry tollLayoutCapability = specCatalog
                .findNormativeMatrixEntry("capability.pdf.layout.toll")
                .orElseThrow();
        assertThat(tollLayoutCapability.evidenceStatus).isEqualTo("example-backed");

        SpecAssetModels.NormativeMatrixEntry constructionLayoutCapability = specCatalog
                .findNormativeMatrixEntry("capability.pdf.layout.construction_service")
                .orElseThrow();
        assertThat(constructionLayoutCapability.evidenceStatus).isEqualTo("example-backed");
    }

    @Test
    void shouldKeepLineItemRuleAssetsAlignedToSpec() {
        SpecCatalog specCatalog = new SpecCatalog();

        SpecAssetModels.ValidationRuleDefinition lineItemFormatRule = specCatalog.getValidationRules().stream()
                .filter(rule -> "line-item-field-format".equals(rule.id))
                .findFirst()
                .orElseThrow();
        assertThat(lineItemFormatRule.implemented).isTrue();
        assertThat(lineItemFormatRule.appliesTo).containsExactlyInAnyOrder("XML", "OFD", "PDF");
        assertThat(lineItemFormatRule.description).contains("600", "150", "300", "18,2", "16,6", "19");

        SpecAssetModels.ValidationRuleDefinition lineItemDictionaryRule = specCatalog.getValidationRules().stream()
                .filter(rule -> "line-item-dictionary".equals(rule.id))
                .findFirst()
                .orElseThrow();
        assertThat(lineItemDictionaryRule.implemented).isTrue();
        assertThat(lineItemDictionaryRule.appliesTo).containsExactlyInAnyOrder("XML", "OFD", "PDF");
        assertThat(lineItemDictionaryRule.description).contains("00", "01", "02", "18");

        SpecAssetModels.FieldCatalogEntry lineItems = specCatalog.findField("lineItems").orElseThrow();
        assertThat(lineItems.rules).contains("line-item-field-format", "line-item-dictionary");
    }

    @Test
    void shouldKeepRedInvoiceFieldLengthRuleAssetsAlignedToSpec() {
        SpecCatalog specCatalog = new SpecCatalog();

        SpecAssetModels.ValidationRuleDefinition redFieldLengthRule = specCatalog.getValidationRules().stream()
                .filter(rule -> "red-invoice-field-length".equals(rule.id))
                .findFirst()
                .orElseThrow();
        assertThat(redFieldLengthRule.implemented).isTrue();
        assertThat(redFieldLengthRule.appliesTo).containsExactlyInAnyOrder("XML", "OFD", "PDF");
        assertThat(redFieldLengthRule.description).contains("20");

        SpecAssetModels.FieldCatalogEntry originalInvoiceCode = specCatalog
                .findField("specificInfo.redEInvoice.originalInvoiceCode")
                .orElseThrow();
        assertThat(originalInvoiceCode.rules).contains("red-invoice-core-fields", "red-invoice-field-length");

        SpecAssetModels.FieldCatalogEntry creditNoteNumber = specCatalog
                .findField("specificInfo.redEInvoice.creditNoteNumber")
                .orElseThrow();
        assertThat(creditNoteNumber.rules).contains("red-invoice-core-fields", "red-invoice-field-length");
    }

    @Test
    void shouldKeepMedicalProvinceCountAndPaymentLabelsAlignedToSpec() {
        SpecCatalog specCatalog = new SpecCatalog();

        SpecAssetModels.FieldCatalogEntry outpatientProvinceCount = specCatalog
                .findField("specificInfo.medicalServiceOutpatient.provinceCustomElementCount")
                .orElseThrow();
        assertThat(outpatientProvinceCount.visibleSources).containsExactlyInAnyOrder("XML", "OFD");

        SpecAssetModels.FieldCatalogEntry inpatientProvinceCount = specCatalog
                .findField("specificInfo.medicalServicesInpatient.provinceCustomElementCount")
                .orElseThrow();
        assertThat(inpatientProvinceCount.visibleSources).containsExactlyInAnyOrder("XML", "OFD");

        SpecAssetModels.FieldCatalogEntry inpatientOwnPayAmount = specCatalog
                .findField("specificInfo.medicalServicesInpatient.ownPayAmount")
                .orElseThrow();
        assertThat(inpatientOwnPayAmount.name).contains("个人现金支付");
        assertThat(inpatientOwnPayAmount.description).contains("个人现金支付");

        SpecAssetModels.FieldCatalogEntry inpatientSelfpaymentAmount = specCatalog
                .findField("specificInfo.medicalServicesInpatient.selfpaymentAmount")
                .orElseThrow();
        assertThat(inpatientSelfpaymentAmount.name).contains("个人自付");
        assertThat(inpatientSelfpaymentAmount.description).contains("个人自付");
        SpecAssetModels.FieldCatalogEntry outpatientOtherDetails = specCatalog
                .findField("specificInfo.medicalServiceOutpatient.otherDetails")
                .orElseThrow();
        assertThat(outpatientOtherDetails.rules)
                .contains("medical-list-field-format", "medical-list-serial-number-check");

        SpecAssetModels.FieldCatalogEntry outpatientProvinceCustomElements = specCatalog
                .findField("specificInfo.medicalServiceOutpatient.provinceCustomElements")
                .orElseThrow();
        assertThat(outpatientProvinceCustomElements.rules)
                .contains("medical-list-field-format", "medical-list-serial-number-check",
                        "medical-province-custom-element-name-content-pair");

        SpecAssetModels.FieldCatalogEntry outpatientFundPayAmount = specCatalog
                .findField("specificInfo.medicalServiceOutpatient.fundPayAmount")
                .orElseThrow();
        assertThat(outpatientFundPayAmount.rules).contains("medical-payment-amount-format");

        SpecAssetModels.FieldCatalogEntry inpatientPrepayAmount = specCatalog
                .findField("specificInfo.medicalServicesInpatient.prepayAmount")
                .orElseThrow();
        assertThat(inpatientPrepayAmount.rules).contains("medical-payment-amount-format");

        SpecAssetModels.FieldCatalogEntry outpatientOrgType = specCatalog
                .findField("specificInfo.medicalServiceOutpatient.orgType")
                .orElseThrow();
        assertThat(outpatientOrgType.rules)
                .contains("medical-org-type-mutual-exclusive", "medical-basic-field-length");

        SpecAssetModels.FieldCatalogEntry inpatientOrgType = specCatalog
                .findField("specificInfo.medicalServicesInpatient.orgType")
                .orElseThrow();
        assertThat(inpatientOrgType.rules)
                .contains("medical-org-type-mutual-exclusive", "medical-basic-field-length");

        SpecAssetModels.FieldCatalogEntry inpatientPayerParty = specCatalog
                .findField("specificInfo.medicalServicesInpatient.payerParty")
                .orElseThrow();
        assertThat(inpatientPayerParty.rules).contains("medical-basic-field-length");

        SpecAssetModels.FieldCatalogEntry inpatientPayee = specCatalog
                .findField("specificInfo.medicalServicesInpatient.payee")
                .orElseThrow();
        assertThat(inpatientPayee.rules).contains("medical-basic-field-length");

        SpecAssetModels.FieldCatalogEntry inpatientFeeDetails = specCatalog
                .findField("specificInfo.medicalServicesInpatient.feeDetails")
                .orElseThrow();
        assertThat(inpatientFeeDetails.rules)
                .contains("medical-list-field-format", "medical-list-serial-number-check",
                        "medical-inpatient-fee-detail-reference-match", "medical-inpatient-fee-detail-amount-match");

        SpecAssetModels.FieldCatalogEntry outpatientInvoiceDetails = specCatalog
                .findField("specificInfo.medicalServiceOutpatient.invoiceDetails")
                .orElseThrow();
        assertThat(outpatientInvoiceDetails.rules)
                .contains("medical-list-field-format", "medical-invoice-detail-amount-sum-match",
                        "medical-invoice-detail-tax-sum-match");
        SpecAssetModels.FieldCatalogEntry outpatientInvoiceItemName = specCatalog
                .findField("specificInfo.medicalServiceOutpatient.invoiceDetails.itemName")
                .orElseThrow();
        assertThat(outpatientInvoiceItemName.rules).containsExactly("medical-list-field-format");
        SpecAssetModels.FieldCatalogEntry outpatientInvoiceQuantityDisplay = specCatalog
                .findField("specificInfo.medicalServiceOutpatient.invoiceDetails.quantityDisplay")
                .orElseThrow();
        assertThat(outpatientInvoiceQuantityDisplay.visibleSources).containsExactly("PDF");
        assertThat(outpatientInvoiceQuantityDisplay.rules).containsExactly("medical-list-field-format");
        assertThat(outpatientInvoiceQuantityDisplay.description).contains("原始数量展示文本");

        SpecAssetModels.FieldCatalogEntry outpatientProvinceCustomElementName = specCatalog
                .findField("specificInfo.medicalServiceOutpatient.provinceCustomElements.name")
                .orElseThrow();
        assertThat(outpatientProvinceCustomElementName.rules)
                .contains("medical-list-field-format", "medical-province-custom-element-name-content-pair");

        SpecAssetModels.FieldCatalogEntry outpatientOtherDetailSerialNumber = specCatalog
                .findField("specificInfo.medicalServiceOutpatient.otherDetails.detailSerialNumber")
                .orElseThrow();
        assertThat(outpatientOtherDetailSerialNumber.rules)
                .contains("medical-list-field-format", "medical-list-serial-number-check");

        SpecAssetModels.FieldCatalogEntry inpatientInvoiceDetails = specCatalog
                .findField("specificInfo.medicalServicesInpatient.invoiceDetails")
                .orElseThrow();
        assertThat(inpatientInvoiceDetails.rules)
                .contains("medical-list-field-format", "medical-list-serial-number-check", "medical-invoice-detail-amount-sum-match",
                        "medical-invoice-detail-tax-sum-match");
        SpecAssetModels.FieldCatalogEntry inpatientInvoiceDetailSerialNumber = specCatalog
                .findField("specificInfo.medicalServicesInpatient.invoiceDetails.serialNumber")
                .orElseThrow();
        assertThat(inpatientInvoiceDetailSerialNumber.rules).contains("medical-list-serial-number-check");
        SpecAssetModels.FieldCatalogEntry inpatientInvoiceItemName = specCatalog
                .findField("specificInfo.medicalServicesInpatient.invoiceDetails.itemName")
                .orElseThrow();
        assertThat(inpatientInvoiceItemName.rules).containsExactly("medical-list-field-format");

        SpecAssetModels.FieldCatalogEntry inpatientOtherDetails = specCatalog
                .findField("specificInfo.medicalServicesInpatient.otherDetails")
                .orElseThrow();
        assertThat(inpatientOtherDetails.rules)
                .contains("medical-list-field-format", "medical-list-serial-number-check");

        SpecAssetModels.FieldCatalogEntry inpatientProvinceCustomElements = specCatalog
                .findField("specificInfo.medicalServicesInpatient.provinceCustomElements")
                .orElseThrow();
        assertThat(inpatientProvinceCustomElements.rules)
                .contains("medical-list-field-format", "medical-list-serial-number-check",
                        "medical-province-custom-element-name-content-pair");
        SpecAssetModels.FieldCatalogEntry inpatientFeeQuantityDisplay = specCatalog
                .findField("specificInfo.medicalServicesInpatient.feeDetails.quantityDisplay")
                .orElseThrow();
        assertThat(inpatientFeeQuantityDisplay.visibleSources).containsExactlyInAnyOrder("XML", "OFD", "PDF");
        assertThat(inpatientFeeQuantityDisplay.rules).isEmpty();
        assertThat(inpatientFeeQuantityDisplay.description).contains("数量/单位段");
        SpecAssetModels.FieldCatalogEntry inpatientFeeQuantityValueDisplay = specCatalog
                .findField("specificInfo.medicalServicesInpatient.feeDetails.quantityValueDisplay")
                .orElseThrow();
        assertThat(inpatientFeeQuantityValueDisplay.visibleSources).containsExactlyInAnyOrder("XML", "OFD", "PDF");
        assertThat(inpatientFeeQuantityValueDisplay.rules).containsExactly("medical-inpatient-fee-detail-quantity-length");
        assertThat(inpatientFeeQuantityValueDisplay.description).contains("纯数量原文");

        SpecAssetModels.FieldCatalogEntry inpatientFeeDetailReference = specCatalog
                .findField("specificInfo.medicalServicesInpatient.feeDetails.hospitalInvoiceDetailsSerialNumber")
                .orElseThrow();
        assertThat(inpatientFeeDetailReference.rules)
                .contains("medical-list-field-format", "medical-list-serial-number-check",
                        "medical-inpatient-fee-detail-reference-match");

        SpecAssetModels.FieldCatalogEntry inpatientFeeTaxRate = specCatalog
                .findField("specificInfo.medicalServicesInpatient.feeDetails.taxRate")
                .orElseThrow();
        assertThat(inpatientFeeTaxRate.rules).contains("medical-list-field-format");
    }

    @Test
    void shouldLoadExecutablePdfProfile() {
        SpecCatalog specCatalog = new SpecCatalog();

        assertThat(specCatalog.findPdfLayoutProfile("base-digital-normal")).isPresent();
        assertThat(specCatalog.findPdfLayoutProfile("base-digital-special")).isPresent();
        assertThat(specCatalog.findPdfLayoutProfile("digital-differential-taxation")).isPresent();
        assertThat(specCatalog.findPdfLayoutProfile("digital-agricultural-purchase")).isPresent();
        assertThat(specCatalog.findPdfLayoutProfile("digital-refined-oil")).isPresent();
        assertThat(specCatalog.findPdfLayoutProfile("digital-tobacco")).isPresent();
        assertThat(specCatalog.findPdfLayoutProfile("digital-electronic-tobacco")).isPresent();
        assertThat(specCatalog.findPdfLayoutProfile("digital-freight-transport")).isPresent();
        assertThat(specCatalog.findPdfLayoutProfile("digital-passenger-transport")).isPresent();
        assertThat(specCatalog.findPdfLayoutProfile("digital-construction-service")).isPresent();
        assertThat(specCatalog.findPdfLayoutProfile("digital-railway")).isPresent();
        assertThat(specCatalog.findPdfLayoutProfile("digital-civil-aviation")).isPresent();
        assertThat(specCatalog.findPdfLayoutProfile("digital-real-estate-lease")).isPresent();
        assertThat(specCatalog.findPdfLayoutProfile("digital-real-estate-sale")).isPresent();
        assertThat(specCatalog.findPdfLayoutProfile("digital-medical-outpatient")).isPresent();
        assertThat(specCatalog.findPdfLayoutProfile("digital-medical-inpatient")).isPresent();
        assertThat(specCatalog.findPdfLayoutProfile("digital-vehicle-vessel-tax-collection")).isPresent();
        assertThat(specCatalog.findPdfLayoutProfile("digital-tractor-harvester")).isPresent();
        assertThat(specCatalog.findPdfLayoutProfile("digital-scrap-product-purchase")).isPresent();
        assertThat(specCatalog.findPdfLayoutProfile("base-digital-normal").orElseThrow().fieldRules).isNotEmpty();
        assertThat(specCatalog.findPdfLayoutProfile("base-digital-normal").orElseThrow().lineItemStartKeywords)
                .contains("\u9879\u76ee\u540d\u79f0");
        SpecAssetModels.PdfLayoutProfileDefinition baseDigitalNormal = specCatalog
                .findPdfLayoutProfile("base-digital-normal")
                .orElseThrow();
        assertThat(baseDigitalNormal.anchors)
                .extracting(anchor -> anchor.id)
                .contains(
                        "base-normal-title-line",
                        "base-normal-invoice-number-line",
                        "base-normal-line-items-header",
                        "base-normal-remark-header",
                        "base-normal-drawer-line");
        assertThat(baseDigitalNormal.regions)
                .anySatisfy(region -> {
                    assertThat(region.id).isEqualTo("base-normal-standard-line-items");
                    assertThat(region.pageAnchorIds).contains("base-normal-line-items-header");
                    assertThat(region.endAnchorIds)
                            .contains("base-normal-total-line", "base-normal-total-amount-upper-line",
                                    "base-normal-remark-header", "base-normal-drawer-line");
                    assertThat(region.columns)
                            .extracting(column -> column.id)
                            .contains("model", "unit", "count", "price", "amount", "tax_rate", "tax_amount");
                });
        assertThat(baseDigitalNormal.regions)
                .anySatisfy(region -> {
                    assertThat(region.id).isEqualTo("base-normal-remark-block");
                    assertThat(region.pageAnchorIds).contains("base-normal-remark-header");
                    assertThat(region.endAnchorIds).contains("base-normal-drawer-line");
                });
        SpecAssetModels.PdfLayoutProfileDefinition medicalInpatient = specCatalog
                .findPdfLayoutProfile("digital-medical-inpatient")
                .orElseThrow();
        assertThat(medicalInpatient.anchors).isNotEmpty();
        assertThat(medicalInpatient.regions)
                .anySatisfy(region -> {
                    assertThat(region.id).isEqualTo("inpatient-invoice-details");
                    assertThat(region.pageAnchorIds).contains("inpatient-invoice-details-header");
                    assertThat(region.startAnchorIds).contains("inpatient-invoice-details-header");
                    assertThat(region.endAnchorIds)
                            .contains("inpatient-province-custom-header", "inpatient-other-details-header",
                                    "inpatient-fee-details-header");
                    assertThat(region.columns)
                            .extracting(column -> column.id)
                            .contains("first_item_name", "first_amount", "first_tax", "first_remark",
                                    "second_item_name", "second_amount", "second_tax", "second_remark");
                });
        assertThat(medicalInpatient.regions)
                .anySatisfy(region -> {
                    assertThat(region.id).isEqualTo("inpatient-province-custom-elements");
                    assertThat(region.pageAnchorIds).contains("inpatient-province-custom-header");
                    assertThat(region.startAnchorIds).contains("inpatient-province-custom-header");
                    assertThat(region.endAnchorIds)
                            .contains("inpatient-other-details-header", "inpatient-fee-details-header");
                    assertThat(region.columns)
                            .extracting(column -> column.id)
                            .contains("name", "content");
                });
        assertThat(medicalInpatient.regions)
                .anySatisfy(region -> {
                    assertThat(region.id).isEqualTo("inpatient-other-details");
                    assertThat(region.pageAnchorIds).contains("inpatient-other-details-header");
                    assertThat(region.startAnchorIds).contains("inpatient-other-details-header");
                    assertThat(region.endAnchorIds).contains("inpatient-fee-details-header");
                    assertThat(region.columns)
                            .extracting(column -> column.id)
                            .contains("remark");
                });
        assertThat(medicalInpatient.regions)
                .anySatisfy(region -> {
                    assertThat(region.id).isEqualTo("medical-fee-list-page");
                    assertThat(region.pageAnchorIds).contains("medical-fee-list-header");
                    assertThat(region.startAnchorIds).contains("medical-fee-list-header");
                    assertThat(region.endAnchorIds)
                            .contains("medical-fee-list-subtotal", "medical-fee-list-payee");
                    assertThat(region.columns)
                            .extracting(column -> column.id)
                            .contains("quantity", "amount", "tax", "remark");
                });
        SpecAssetModels.PdfLayoutProfileDefinition medicalOutpatient = specCatalog
                .findPdfLayoutProfile("digital-medical-outpatient")
                .orElseThrow();
        assertThat(medicalOutpatient.anchors).isNotEmpty();
        assertThat(medicalOutpatient.regions)
                .anySatisfy(region -> {
                    assertThat(region.id).isEqualTo("outpatient-invoice-details");
                    assertThat(region.pageAnchorIds).contains("outpatient-invoice-details-header");
                    assertThat(region.startAnchorIds).contains("outpatient-invoice-details-header");
                    assertThat(region.endAnchorIds)
                            .contains("outpatient-province-custom-header", "outpatient-other-details-header");
                    assertThat(region.columns)
                            .extracting(column -> column.id)
                            .contains("cost_details", "unit", "quantity", "amount", "tax", "other");
                });
        assertThat(medicalOutpatient.regions)
                .anySatisfy(region -> {
                    assertThat(region.id).isEqualTo("outpatient-province-custom-elements");
                    assertThat(region.pageAnchorIds).contains("outpatient-province-custom-header");
                    assertThat(region.startAnchorIds).contains("outpatient-province-custom-header");
                    assertThat(region.endAnchorIds).contains("outpatient-other-details-header");
                    assertThat(region.columns)
                            .extracting(column -> column.id)
                            .contains("name", "content");
                });
        assertThat(medicalOutpatient.regions)
                .anySatisfy(region -> {
                    assertThat(region.id).isEqualTo("outpatient-other-details");
                    assertThat(region.pageAnchorIds).contains("outpatient-other-details-header");
                    assertThat(region.startAnchorIds).contains("outpatient-other-details-header");
                    assertThat(region.columns)
                            .extracting(column -> column.id)
                            .contains("other", "cost_details", "miis_code");
                });
    }

    @Test
    void shouldKeepNormativeMatrixLayoutEntriesAlignedWithPdfProfiles() {
        SpecCatalog specCatalog = new SpecCatalog();

        specCatalog.getNormativeMatrix().stream()
                .filter(entry -> entry.attributes.containsKey("profileId"))
                .forEach(entry -> {
                    String profileId = String.valueOf(entry.attributes.get("profileId"));
                    SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog.findPdfLayoutProfile(profileId)
                            .orElseThrow();

                    List<String> profileAnchorIds = profile.anchors.stream()
                            .map(anchor -> anchor.id)
                            .toList();
                    List<String> anchorIds = asStringList(entry.attributes.get("anchorIds"));
                    if (!anchorIds.isEmpty()) {
                        assertThat(profileAnchorIds)
                                .as("矩阵条目 %s 引用的锚点必须存在于 profile %s 中", entry.key, profileId)
                                .containsAll(anchorIds);
                    }

                    String regionId = entry.attributes.get("regionId") instanceof String value ? value : null;
                    if (regionId != null) {
                        SpecAssetModels.RegionDefinition region = profile.regions.stream()
                                .filter(candidate -> regionId.equals(candidate.id))
                                .findFirst()
                                .orElseThrow();
                        List<String> columnIds = asStringList(entry.attributes.get("columnIds"));
                        if (!columnIds.isEmpty()) {
                            assertThat(region.columns)
                                    .extracting(column -> column.id)
                                    .as("矩阵条目 %s 引用的列必须存在于 region %s 中", entry.key, regionId)
                                    .containsAll(columnIds);
                        }
                    }

                    List<String> fieldKeys = asStringList(entry.attributes.get("fieldKeys"));
                    for (String fieldKey : fieldKeys) {
                        assertThat(specCatalog.findField(fieldKey))
                                .as("矩阵条目 %s 引用的字段 %s 必须存在于 field-catalog 中", entry.key, fieldKey)
                                .isPresent();
                    }
                });
    }

    @Test
    void shouldCoverCurrentProfileRegionsAnchorsAndColumnsInNormativeMatrix() {
        SpecCatalog specCatalog = new SpecCatalog();

        Map<String, List<SpecAssetModels.NormativeMatrixEntry>> matrixEntriesByProfile = specCatalog.getNormativeMatrix().stream()
                .filter(entry -> entry.attributes.containsKey("profileId"))
                .collect(Collectors.groupingBy(entry -> String.valueOf(entry.attributes.get("profileId"))));

        specCatalog.getPdfLayoutProfiles().stream()
                .map(profile -> profile.id)
                .sorted()
                .forEach(profileId -> assertProfileLayoutCoverage(specCatalog, matrixEntriesByProfile, profileId));
    }

    @Test
    void shouldCoverEveryRegisteredInvoiceTypeInNormativeMatrix() {
        SpecCatalog specCatalog = new SpecCatalog();

        Set<String> coveredInvoiceTypes = specCatalog.getNormativeMatrix().stream()
                .map(entry -> entry.key)
                .filter(key -> key.startsWith("invoiceType."))
                .map(key -> key.replaceFirst("^invoiceType\\.", ""))
                .map(key -> key.replaceFirst("\\.(header|detail)$", ""))
                .collect(Collectors.toSet());

        assertThat(specCatalog.getInvoiceTypeRegistry().stream()
                .map(invoiceType -> invoiceType.code)
                .filter(code -> !"civil_aviation".equals(code) && !"railway".equals(code))
                .filter(code -> !coveredInvoiceTypes.contains(code))
                .sorted()
                .toList()).isEmpty();
        assertThat(coveredInvoiceTypes).contains("civil_aviation", "railway");
    }

    @Test
    void shouldReferenceEveryPdfLayoutProfileInNormativeMatrix() {
        SpecCatalog specCatalog = new SpecCatalog();

        Set<String> profileIds = specCatalog.getNormativeMatrix().stream()
                .map(entry -> entry.attributes.get("profileId"))
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .collect(Collectors.toSet());

        assertThat(specCatalog.getPdfLayoutProfiles().stream()
                .map(profile -> profile.id)
                .filter(profileId -> !profileIds.contains(profileId))
                .sorted()
                .toList()).isEmpty();
    }

    @Test
    void shouldKeepBaseInvoiceRemarkBlockMatrixEntriesAlignedWithRemarkSectionFields() {
        SpecCatalog specCatalog = new SpecCatalog();

        SpecAssetModels.NormativeMatrixEntry baseSpecialRemarkBlock = specCatalog
                .findNormativeMatrixEntry("layout.pdf.base-digital-special.remark-block")
                .orElseThrow();
        assertThat(asStringList(baseSpecialRemarkBlock.attributes.get("fieldKeys")))
                .contains("remarks.remark", "remarks.payee", "remarks.reviewer",
                        "remarks.bankInfos", "remarks.paymentChannel", "remarks.transactionNumber",
                        "additionalInfo.transactionRecords");

        SpecAssetModels.NormativeMatrixEntry baseNormalRemarkBlock = specCatalog
                .findNormativeMatrixEntry("layout.pdf.base-digital-normal.remark-block")
                .orElseThrow();
        assertThat(asStringList(baseNormalRemarkBlock.attributes.get("fieldKeys")))
                .contains("remarks.remark", "remarks.payee", "remarks.reviewer",
                        "remarks.bankInfos", "remarks.paymentChannel", "remarks.transactionNumber",
                        "additionalInfo.transactionRecords");
    }

    @Test
    void shouldRegisterNormativeMatrixCoverageForCurrentLayoutDrivenPdfProfiles() {
        SpecCatalog specCatalog = new SpecCatalog();

        Set<String> profileIds = specCatalog.getNormativeMatrix().stream()
                .map(entry -> entry.attributes.get("profileId"))
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .collect(Collectors.toSet());

        assertThat(profileIds).contains(
                "base-digital-special",
                "base-digital-normal",
                "digital-toll",
                "digital-construction-service",
                "digital-freight-transport",
                "digital-passenger-transport",
                "digital-real-estate-sale",
                "digital-real-estate-lease",
                "digital-medical-outpatient",
                "digital-medical-inpatient");
    }

    @Test
    void shouldResolveDifferentialTaxationPdfProfileWhenRequiredKeywordExists() {
        SpecCatalog specCatalog = new SpecCatalog();

        assertThat(specCatalog.resolvePdfLayoutProfile("AUTO",
                "\u7535\u5b50\u53d1\u7968 \u53d1\u7968\u53f7\u7801 \u5f00\u7968\u65e5\u671f \u4ef7\u7a0e\u5408\u8ba1 \u5dee\u989d\u5f81\u7a0e-\u5dee\u989d\u5f00\u7968").id)
                .isEqualTo("digital-differential-taxation");
        assertThat(specCatalog.resolvePdfLayoutProfile("AUTO",
                "\u7535\u5b50\u53d1\u7968 \u53d1\u7968\u53f7\u7801 \u5f00\u7968\u65e5\u671f \u4ef7\u7a0e\u5408\u8ba1 \u519c\u4ea7\u54c1\u6536\u8d2d").id)
                .isEqualTo("digital-agricultural-purchase");
        assertThat(specCatalog.resolvePdfLayoutProfile("AUTO",
                "\u7535\u5b50\u53d1\u7968 \u53d1\u7968\u53f7\u7801 \u5f00\u7968\u65e5\u671f \u4ef7\u7a0e\u5408\u8ba1 \u6210\u54c1\u6cb9").id)
                .isEqualTo("digital-refined-oil");
        assertThat(specCatalog.resolvePdfLayoutProfile("AUTO",
                "\u7535\u5b50\u53d1\u7968\n\u53d1\u7968\u53f7\u7801\n\u5f00\u7968\u65e5\u671f\n\u4ef7\u7a0e\u5408\u8ba1\n\u9879\u76ee\u540d\u79f0\n*\u5377\u70dfA \u6761 1 100.00 100.00 13% 13.00").id)
                .isEqualTo("digital-tobacco");
        assertThat(specCatalog.resolvePdfLayoutProfile("AUTO",
                "\u7535\u5b50\u53d1\u7968\n\u53d1\u7968\u53f7\u7801\n\u5f00\u7968\u65e5\u671f\n\u4ef7\u7a0e\u5408\u8ba1\n\u9879\u76ee\u540d\u79f0\n*\u96ea\u8304\u70dfA \u6761 1 100.00 100.00 13% 13.00").id)
                .isEqualTo("digital-tobacco");
        assertThat(specCatalog.resolvePdfLayoutProfile("AUTO",
                "\u7535\u5b50\u53d1\u7968\n\u53d1\u7968\u53f7\u7801\n\u5f00\u7968\u65e5\u671f\n\u4ef7\u7a0e\u5408\u8ba1\n\u9879\u76ee\u540d\u79f0\n*\u7535\u5b50\u70df\u5957\u88c5 \u76d2 1 100.00 100.00 13% 13.00").id)
                .isEqualTo("digital-electronic-tobacco");
        assertThat(specCatalog.resolvePdfLayoutProfile("AUTO",
                "\u7535\u5b50\u53d1\u7968\n\u53d1\u7968\u53f7\u7801\n\u5f00\u7968\u65e5\u671f\n\u4ef7\u7a0e\u5408\u8ba1\n\u9879\u76ee\u540d\u79f0\n*\u70df\u5f39A \u76d2 1 100.00 100.00 13% 13.00").id)
                .isEqualTo("digital-electronic-tobacco");
        assertThat(specCatalog.resolvePdfLayoutProfile("AUTO",
                "\u7535\u5b50\u53d1\u7968 \u53d1\u7968\u53f7\u7801 \u5f00\u7968\u65e5\u671f \u4ef7\u7a0e\u5408\u8ba1 \u8d27\u7269\u8fd0\u8f93\u670d\u52a1 \u8fd0\u8f93\u5de5\u5177\u79cd\u7c7b").id)
                .isEqualTo("digital-freight-transport");
        assertThat(specCatalog.resolvePdfLayoutProfile("AUTO",
                "\u7535\u5b50\u53d1\u7968 \u53d1\u7968\u53f7\u7801 \u5f00\u7968\u65e5\u671f \u4ef7\u7a0e\u5408\u8ba1 \u65c5\u5ba2\u8fd0\u8f93\u670d\u52a1 \u51fa\u884c\u4eba \u6709\u6548\u8eab\u4efd\u8bc1\u4ef6\u53f7").id)
                .isEqualTo("digital-passenger-transport");
        assertThat(specCatalog.resolvePdfLayoutProfile("AUTO",
                "\u7535\u5b50\u53d1\u7968 \u53d1\u7968\u53f7\u7801 \u5f00\u7968\u65e5\u671f \u4ef7\u7a0e\u5408\u8ba1 \u5efa\u7b51\u670d\u52a1 \u571f\u5730\u589e\u503c\u7a0e\u9879\u76ee\u7f16\u53f7 \u8de8\u5730\uff08\u5e02\uff09\u6807\u5fd7").id)
                .isEqualTo("digital-construction-service");
        assertThat(specCatalog.resolvePdfLayoutProfile("AUTO",
                "\u7535\u5b50\u53d1\u7968\uff08\u94c1\u8def\u7535\u5b50\u5ba2\u7968\uff09 \u53d1\u7968\u53f7\u7801 \u5f00\u7968\u65e5\u671f \u4ef7\u7a0e\u5408\u8ba1").id)
                .isEqualTo("digital-railway");
        assertThat(specCatalog.resolvePdfLayoutProfile("AUTO",
                "\u7535\u5b50\u53d1\u7968\uff08\u822a\u7a7a\u8fd0\u8f93\u5ba2\u7968\u7535\u5b50\u884c\u7a0b\u5355\uff09 \u53d1\u7968\u53f7\u7801 \u5f00\u7968\u65e5\u671f \u4ef7\u7a0e\u5408\u8ba1").id)
                .isEqualTo("digital-civil-aviation");
        assertThat(specCatalog.resolvePdfLayoutProfile("AUTO",
                "\u7535\u5b50\u53d1\u7968 \u53d1\u7968\u53f7\u7801 \u5f00\u7968\u65e5\u671f \u4ef7\u7a0e\u5408\u8ba1 \u4e0d\u52a8\u4ea7\u7ecf\u8425\u79df\u8d41 \u4e0d\u52a8\u4ea7\u5730\u5740 \u79df\u8d41\u671f\u8d77\u6b62").id)
                .isEqualTo("digital-real-estate-lease");
        assertThat(specCatalog.resolvePdfLayoutProfile("AUTO",
                "\u7535\u5b50\u53d1\u7968 \u53d1\u7968\u53f7\u7801 \u5f00\u7968\u65e5\u671f \u4ef7\u7a0e\u5408\u8ba1 \u4e0d\u52a8\u4ea7\u9500\u552e\u670d\u52a1 \u4e0d\u52a8\u4ea7\u5730\u5740 \u571f\u5730\u589e\u503c\u7a0e\u9879\u76ee\u7f16\u53f7").id)
                .isEqualTo("digital-real-estate-sale");
        assertThat(specCatalog.resolvePdfLayoutProfile("AUTO",
                "\u7535\u5b50\u53d1\u7968 \u53d1\u7968\u53f7\u7801 \u5f00\u7968\u65e5\u671f \u4ef7\u7a0e\u5408\u8ba1 \u533b\u7597\u670d\u52a1\uff08\u95e8\u8bca\uff09 \u95e8\u8bca\u53f7 \u5c31\u8bca\u65f6\u95f4 \u533b\u4fdd\u7f16\u53f7").id)
                .isEqualTo("digital-medical-outpatient");
        assertThat(specCatalog.resolvePdfLayoutProfile("AUTO",
                "\u7535\u5b50\u53d1\u7968 \u53d1\u7968\u53f7\u7801 \u5f00\u7968\u65e5\u671f \u4ef7\u7a0e\u5408\u8ba1 \u533b\u7597\u670d\u52a1\uff08\u4f4f\u9662\uff09 \u4f4f\u9662\u53f7 \u4f4f\u9662\u65f6\u95f4\u8d77 \u4f4f\u9662\u65f6\u95f4\u6b62").id)
                .isEqualTo("digital-medical-inpatient");
        assertThat(specCatalog.resolvePdfLayoutProfile("AUTO",
                "\u7535\u5b50\u53d1\u7968 \u53d1\u7968\u53f7\u7801 \u5f00\u7968\u65e5\u671f \u4ef7\u7a0e\u5408\u8ba1 \u4ee3\u6536\u8f66\u8239\u7a0e \u4fdd\u9669\u5355\u53f7 \u7a0e\u6b3e\u6240\u5c5e\u671f").id)
                .isEqualTo("digital-vehicle-vessel-tax-collection");
        assertThat(specCatalog.resolvePdfLayoutProfile("AUTO",
                "\u7535\u5b50\u53d1\u7968 \u53d1\u7968\u53f7\u7801 \u5f00\u7968\u65e5\u671f \u4ef7\u7a0e\u5408\u8ba1 \u53d1\u52a8\u673a\u53f7\u7801 \u5e95\u76d8\u53f7/\u673a\u67b6\u53f7").id)
                .isEqualTo("digital-tractor-harvester");
        assertThat(specCatalog.resolvePdfLayoutProfile("AUTO",
                "\u7535\u5b50\u53d1\u7968 \u53d1\u7968\u53f7\u7801 \u5f00\u7968\u65e5\u671f \u4ef7\u7a0e\u5408\u8ba1 \u62a5\u5e9f\u4ea7\u54c1\u6536\u8d2d").id)
                .isEqualTo("digital-scrap-product-purchase");
        assertThat(specCatalog.resolvePdfLayoutProfile("AUTO",
                "\u7535\u5b50\u53d1\u7968 \u589e\u503c\u7a0e\u4e13\u7528\u53d1\u7968 \u53d1\u7968\u53f7\u7801 \u5f00\u7968\u65e5\u671f \u4ef7\u7a0e\u5408\u8ba1").id)
                .isEqualTo("base-digital-special");
        assertThat(specCatalog.resolvePdfLayoutProfile("AUTO",
                "\u7535\u5b50\u53d1\u7968 \u53d1\u7968\u53f7\u7801 \u5f00\u7968\u65e5\u671f \u4ef7\u7a0e\u5408\u8ba1").id)
                .isEqualTo("base-digital-normal");
    }

    @Test
    void shouldRequireVisibleLineItemContextForHiddenLabelProfiles() {
        SpecCatalog specCatalog = new SpecCatalog();

        assertThat(specCatalog.resolvePdfLayoutProfile("AUTO",
                "\u7535\u5b50\u53d1\u7968\n\u53d1\u7968\u53f7\u7801\n\u5f00\u7968\u65e5\u671f\n\u4ef7\u7a0e\u5408\u8ba1\n\u9500\u552e\u65b9\u540d\u79f0:\u5377\u70df\u914d\u9001\u4e2d\u5fc3\n\u5907\u6ce8\n\u5377\u70df\u914d\u9001\u670d\u52a1\u8bf4\u660e").id)
                .isEqualTo("base-digital-normal");
        assertThat(specCatalog.resolvePdfLayoutProfile("AUTO",
                "\u7535\u5b50\u53d1\u7968\n\u53d1\u7968\u53f7\u7801\n\u5f00\u7968\u65e5\u671f\n\u4ef7\u7a0e\u5408\u8ba1\n\u9500\u552e\u65b9\u540d\u79f0:\u7535\u5b50\u70df\u5c55\u793a\u670d\u52a1\u4e2d\u5fc3\n\u5907\u6ce8\n\u7535\u5b50\u70df\u4f20\u5c55\u53d1\u7968").id)
                .isEqualTo("base-digital-normal");
    }

    @Test
    void shouldKeepRecognitionGateAssetsAlignedForHiddenLabelTobaccoProfiles() {
        SpecCatalog specCatalog = new SpecCatalog();

        SpecAssetModels.PdfLayoutProfileDefinition tobaccoProfile = specCatalog.findPdfLayoutProfile("digital-tobacco")
                .orElseThrow();
        assertThat(String.valueOf(tobaccoProfile.attributes.get("recognitionGate")))
                .isEqualTo("hidden-label-profile-gate");
        assertThat(asStringList(tobaccoProfile.attributes.get("allowedRecognitionSignals")))
                .containsExactly("explicit-templateId", "line-item-goods-keywords");
        assertThat(asStringList(tobaccoProfile.attributes.get("blockedRecognitionSignals")))
                .contains("seller-name-keywords", "remark-keywords", "header-keywords", "label-text");
        assertThat(asStringList(tobaccoProfile.attributes.get("requiredAnyKeywords")))
                .contains("卷烟", "雪茄烟", "烟丝");
        assertThat(String.valueOf(tobaccoProfile.attributes.get("requiredAnyKeywordScope")))
                .isEqualTo("line-item-lines");

        SpecAssetModels.PdfLayoutProfileDefinition electronicTobaccoProfile = specCatalog
                .findPdfLayoutProfile("digital-electronic-tobacco")
                .orElseThrow();
        assertThat(String.valueOf(electronicTobaccoProfile.attributes.get("recognitionGate")))
                .isEqualTo("hidden-label-profile-gate");
        assertThat(asStringList(electronicTobaccoProfile.attributes.get("allowedRecognitionSignals")))
                .containsExactly("explicit-templateId", "line-item-goods-keywords");
        assertThat(asStringList(electronicTobaccoProfile.attributes.get("blockedRecognitionSignals")))
                .contains("seller-name-keywords", "remark-keywords", "header-keywords", "label-text");
        assertThat(asStringList(electronicTobaccoProfile.attributes.get("requiredAnyKeywords")))
                .contains("电子烟", "烟弹");
        assertThat(String.valueOf(electronicTobaccoProfile.attributes.get("requiredAnyKeywordScope")))
                .isEqualTo("line-item-lines");

        SpecAssetModels.NormativeMatrixEntry tobaccoCapability = specCatalog
                .findNormativeMatrixEntry("capability.pdf.layout.tobacco")
                .orElseThrow();
        assertThat(String.valueOf(tobaccoCapability.attributes.get("recognitionGate")))
                .isEqualTo("hidden-label-profile-gate");
        assertThat(tobaccoCapability.attributes.get("hiddenLabel")).isEqualTo(Boolean.TRUE);
        assertThat(String.valueOf(tobaccoCapability.attributes.get("requiredAnyKeywordScope")))
                .isEqualTo("line-item-lines");
        assertThat(asStringList(tobaccoCapability.attributes.get("allowedRecognitionSignals")))
                .containsExactly("explicit-templateId", "line-item-goods-keywords");
        assertThat(asStringList(tobaccoCapability.attributes.get("blockedRecognitionSignals")))
                .contains("seller-name-keywords", "remark-keywords", "header-keywords", "label-text");

        SpecAssetModels.NormativeMatrixEntry electronicTobaccoCapability = specCatalog
                .findNormativeMatrixEntry("capability.pdf.layout.electronic_tobacco")
                .orElseThrow();
        assertThat(String.valueOf(electronicTobaccoCapability.attributes.get("recognitionGate")))
                .isEqualTo("hidden-label-profile-gate");
        assertThat(electronicTobaccoCapability.attributes.get("hiddenLabel")).isEqualTo(Boolean.TRUE);
        assertThat(String.valueOf(electronicTobaccoCapability.attributes.get("requiredAnyKeywordScope")))
                .isEqualTo("line-item-lines");
        assertThat(asStringList(electronicTobaccoCapability.attributes.get("allowedRecognitionSignals")))
                .containsExactly("explicit-templateId", "line-item-goods-keywords");
        assertThat(asStringList(electronicTobaccoCapability.attributes.get("blockedRecognitionSignals")))
                .contains("seller-name-keywords", "remark-keywords", "header-keywords", "label-text");
    }

    @Test
    void shouldKeepSpecificInfoXmlMappingsAlignedToParser() {
        SpecCatalog specCatalog = new SpecCatalog();

        SpecAssetModels.XmlFieldMappingDefinition constructionRoot = findXmlMapping(specCatalog,
                "specificInfo.constructionServices");
        assertThat(constructionRoot.mode).isEqualTo("subtree");
        assertThat(constructionRoot.paths).anyMatch(path -> path.contains("ConstructionServices"));
        assertThat(constructionRoot.paths).anyMatch(path -> path.contains("ConstructionService"));

        SpecAssetModels.XmlFieldMappingDefinition medicalOutpatientRoot = findXmlMapping(specCatalog,
                "specificInfo.medicalServiceOutpatient");
        assertThat(medicalOutpatientRoot.paths).anyMatch(path -> path.contains("MedicalService-Outpatient"));
        assertThat(medicalOutpatientRoot.paths).anyMatch(path -> path.contains("MedicalServices-Outpatient"));
        assertThat(findXmlMapping(specCatalog, "specificInfo.medicalServiceOutpatient.bizCode").paths)
                .anyMatch(path -> path.contains("BizCode"));
        assertThat(findXmlMapping(specCatalog, "specificInfo.medicalServiceOutpatient.patientIdType").paths)
                .anyMatch(path -> path.contains("PatientIdType"));
        assertThat(findXmlMapping(specCatalog, "specificInfo.medicalServiceOutpatient.patientIdType").paths)
                .anyMatch(path -> path.contains("PatientIDType"));
        assertThat(findXmlMapping(specCatalog, "specificInfo.medicalServiceOutpatient.provinceCustomElements").mode)
                .isEqualTo("subtree-list");
        assertThat(findXmlMapping(specCatalog, "specificInfo.medicalServiceOutpatient.provinceCustomElements").paths)
                .anyMatch(path -> path.contains("ProvinceCustomElement"));
        assertThat(findXmlMapping(specCatalog, "specificInfo.medicalServiceOutpatient.otherDetails").mode)
                .isEqualTo("subtree-list");
        assertThat(findXmlMapping(specCatalog, "specificInfo.medicalServiceOutpatient.otherDetails").paths)
                .anyMatch(path -> path.contains("OtherDetailsOfOutpatientClinic"));

        SpecAssetModels.XmlFieldMappingDefinition medicalInpatientRoot = findXmlMapping(specCatalog,
                "specificInfo.medicalServicesInpatient");
        assertThat(medicalInpatientRoot.paths).anyMatch(path -> path.contains("MedicalServices-Inpatient"));
        assertThat(findXmlMapping(specCatalog, "specificInfo.medicalServicesInpatient.bizCode").paths)
                .anyMatch(path -> path.contains("BizCode"));
        assertThat(findXmlMapping(specCatalog, "specificInfo.medicalServicesInpatient.payerParty").paths)
                .anyMatch(path -> path.contains("PayerParty"));
        assertThat(findXmlMapping(specCatalog, "specificInfo.medicalServicesInpatient.feeDetails").mode)
                .isEqualTo("subtree-list");
        assertThat(findXmlMapping(specCatalog, "specificInfo.medicalServicesInpatient.feeDetails").paths)
                .anyMatch(path -> path.contains("FeeDetails"));

        SpecAssetModels.XmlFieldMappingDefinition freightRoot = findXmlMapping(specCatalog,
                "specificInfo.freightServices");
        assertThat(freightRoot.mode).isEqualTo("subtree-list");
        assertThat(freightRoot.paths).anyMatch(path -> path.contains("FreightService"));
        assertThat(freightRoot.paths).anyMatch(path -> path.contains("FreightTransport"));

        SpecAssetModels.XmlFieldMappingDefinition passengerRoot = findXmlMapping(specCatalog,
                "specificInfo.passengerTransportations");
        assertThat(passengerRoot.mode).isEqualTo("subtree-list");
        assertThat(passengerRoot.paths).anyMatch(path -> path.contains("PassengerTransportation"));
        assertThat(passengerRoot.paths).anyMatch(path -> path.contains("PassengerTransport"));

        SpecAssetModels.XmlFieldMappingDefinition differentialRoot = findXmlMapping(specCatalog,
                "specificInfo.differentialTaxation");
        assertThat(differentialRoot.mode).isEqualTo("subtree");
        assertThat(findXmlMapping(specCatalog, "specificInfo.differentialTaxation.deduction").paths)
                .anyMatch(path -> path.contains("Deduction"));
        assertThat(findXmlMapping(specCatalog, "specificInfo.differentialTaxation.salesIncludingTax").paths)
                .anyMatch(path -> path.contains("SalesIncludingTax"));

        SpecAssetModels.XmlFieldMappingDefinition redRoot = findXmlMapping(specCatalog, "specificInfo.redEInvoice");
        assertThat(redRoot.mode).isEqualTo("subtree");
        assertThat(findXmlMapping(specCatalog, "specificInfo.redEInvoice.originalInvoiceCode").paths)
                .anyMatch(path -> path.contains("OriginalInvoiceCode"));
        assertThat(findXmlMapping(specCatalog, "specificInfo.redEInvoice.creditNoteNumber").paths)
                .anyMatch(path -> path.contains("CreditNoteNumber"));

        SpecAssetModels.XmlFieldMappingDefinition realEstateLeaseRoot = findXmlMapping(specCatalog,
                "specificInfo.realEstateLease");
        assertThat(realEstateLeaseRoot.mode).isEqualTo("subtree");
        assertThat(findXmlMapping(specCatalog, "specificInfo.realEstateLease.leaseTermBeginsAndEnds").paths)
                .anyMatch(path -> path.contains("TheLeaseTermBeginsAndEnds"));

        SpecAssetModels.XmlFieldMappingDefinition vehicleTaxRoot = findXmlMapping(specCatalog,
                "specificInfo.taxationOfVehicleAndVesselUseTax");
        assertThat(vehicleTaxRoot.paths).anyMatch(path -> path.contains("TaxationOfVehicleAndVesselUseTax"));
        assertThat(vehicleTaxRoot.paths).anyMatch(path -> path.contains("VehicleAndVesselTaxCollection"));
        assertThat(findXmlMapping(specCatalog, "specificInfo.taxationOfVehicleAndVesselUseTax.classNo").paths)
                .anyMatch(path -> path.contains("ClassNO"));

        SpecAssetModels.XmlFieldMappingDefinition tractorRoot = findXmlMapping(specCatalog,
                "specificInfo.tractorAndHarvester");
        assertThat(tractorRoot.paths).anyMatch(path -> path.contains("TractorandHarvester"));
        assertThat(findXmlMapping(specCatalog, "specificInfo.tractorAndHarvester.engineCode").paths)
                .anyMatch(path -> path.contains("EngineCode"));

        SpecAssetModels.XmlFieldMappingDefinition additionalRemark = findXmlMapping(specCatalog, "additionalInfo.remark");
        assertThat(additionalRemark.paths).anyMatch(path -> path.contains("AdditionalInformation"));
        assertThat(additionalRemark.paths).anyMatch(path -> path.contains("Remark"));
        assertThat(findXmlMapping(specCatalog, "additionalInfo.additions").mode).isEqualTo("subtree-list");
        assertThat(findXmlMapping(specCatalog, "additionalInfo.transactionRecords").mode).isEqualTo("subtree-list");
        assertThat(findXmlMapping(specCatalog, "additionalInfo.transactionRecords").paths)
                .anyMatch(path -> path.contains("TransactionRecord"));

        SpecAssetModels.XmlFieldMappingDefinition taxSupervisionInvoiceNumber = findXmlMapping(specCatalog,
                "taxSupervisionInfo.invoiceNumber");
        assertThat(taxSupervisionInvoiceNumber.paths).anyMatch(path -> path.contains("TaxSupervisionInfo"));
        assertThat(taxSupervisionInvoiceNumber.paths).anyMatch(path -> path.contains("InvoiceNumber"));
        assertThat(findXmlMapping(specCatalog, "taxSupervisionInfo.taxBureauCode").paths)
                .anyMatch(path -> path.contains("TaxBureauCode"));
        assertThat(findXmlMapping(specCatalog, "taxSupervisionInfo.taxBureauName").paths)
                .anyMatch(path -> path.contains("TaxBureauName"));
    }

    @Test
    void shouldRegisterStructuredXmlVersionRule() {
        SpecCatalog specCatalog = new SpecCatalog();

        SpecAssetModels.ValidationRuleDefinition xmlVersionRule = specCatalog.getValidationRules().stream()
                .filter(rule -> "xml-version-v4-035".equals(rule.id))
                .findFirst()
                .orElseThrow();

        assertThat(xmlVersionRule.implemented).isTrue();
        assertThat(xmlVersionRule.severity).isEqualTo("ERROR");
        assertThat(xmlVersionRule.appliesTo).containsExactly("XML", "OFD");
    }

    @Test
    void shouldRegisterRailwayAndCivilAviationWithNormativeNames() {
        SpecCatalog specCatalog = new SpecCatalog();

        SpecAssetModels.InvoiceTypeDefinition agriculturalSale = specCatalog.findInvoiceTypeByCode("agricultural_sale")
                .orElseThrow();
        assertThat(agriculturalSale.tagVisible).isTrue();
        assertThat(agriculturalSale.tagText).isEqualTo("自产农产票销售");
        assertThat(agriculturalSale.titleKeywords).contains("自产农产品销售", "自产农产票销售");

        SpecAssetModels.InvoiceTypeDefinition realEstateLease = specCatalog.findInvoiceTypeByCode("real_estate_lease")
                .orElseThrow();
        assertThat(realEstateLease.name).isEqualTo("不动产经营租赁服务发票");
        assertThat(realEstateLease.tagVisible).isTrue();
        assertThat(realEstateLease.tagText).isEqualTo("不动产经营租赁服务");
        assertThat(realEstateLease.notes).anyMatch(note -> note.contains("应展示"));

        assertThat(realEstateLease.xmlMarkers).contains("RealEstateLease");

        SpecAssetModels.InvoiceTypeDefinition freightTransport = specCatalog.findInvoiceTypeByCode("freight_transport")
                .orElseThrow();
        assertThat(freightTransport.tagVisible).isTrue();
        assertThat(freightTransport.tagText).isEqualTo("货物运输服务");
        assertThat(freightTransport.notes).anyMatch(note -> note.contains("应展示"));

        assertThat(freightTransport.xmlMarkers).contains("FreightService", "FreightTransport");

        SpecAssetModels.InvoiceTypeDefinition passengerTransport = specCatalog
                .findInvoiceTypeByCode("passenger_transport")
                .orElseThrow();
        assertThat(passengerTransport.tagVisible).isTrue();
        assertThat(passengerTransport.tagText).isEqualTo("旅客运输服务");
        assertThat(passengerTransport.notes).anyMatch(note -> note.contains("应展示"));

        assertThat(passengerTransport.xmlMarkers).contains("PassengerTransportation", "PassengerTransport");

        SpecAssetModels.InvoiceTypeDefinition constructionService = specCatalog
                .findInvoiceTypeByCode("construction_service")
                .orElseThrow();
        assertThat(constructionService.xmlNodeName).isEqualTo("ConstructionServices");
        assertThat(constructionService.xmlMarkers).contains("ConstructionServices", "ConstructionService");
        assertThat(constructionService.tagVisible).isTrue();
        assertThat(constructionService.tagText).isEqualTo("建筑服务");
        assertThat(constructionService.notes).anyMatch(note -> note.contains("应展示"));

        SpecAssetModels.InvoiceTypeDefinition scrapProductPurchase = specCatalog
                .findInvoiceTypeByCode("scrap_product_purchase")
                .orElseThrow();
        assertThat(scrapProductPurchase.tagVisible).isTrue();
        assertThat(scrapProductPurchase.tagText).isEqualTo("报废产品收购");
        assertThat(scrapProductPurchase.notes).anyMatch(note -> note.contains("应展示"));
        assertThat(scrapProductPurchase.xmlMarkers).isEmpty();
        assertThat(scrapProductPurchase.notes).anyMatch(note -> note.contains("未检出") && note.contains("SpecificInformation"));

        SpecAssetModels.InvoiceTypeDefinition railway = specCatalog.findInvoiceTypeByCode("railway").orElseThrow();
        assertThat(railway.name).isEqualTo("铁路电子客票");
        assertThat(railway.titleKeywords).contains("铁路电子客票");
        assertThat(railway.pdfKeywords).contains("铁路电子客票");
        assertThat(railway.notes).anyMatch(note -> note.contains("GeneralOrSpecialVAT") && note.contains("05"));
        assertThat(railway.notes).anyMatch(note -> note.contains("已拆分") && note.contains("特定票种匹配校验"));

        SpecAssetModels.InvoiceTypeDefinition civilAviation = specCatalog.findInvoiceTypeByCode("civil_aviation")
                .orElseThrow();
        assertThat(civilAviation.name).isEqualTo("航空运输客票电子行程单");
        assertThat(civilAviation.titleKeywords).contains("航空运输客票电子行程单");
        assertThat(civilAviation.pdfKeywords).contains("航空运输客票电子行程单");
        assertThat(civilAviation.notes).anyMatch(note -> note.contains("GeneralOrSpecialVAT") && note.contains("06"));
        assertThat(civilAviation.notes).anyMatch(note -> note.contains("已拆分") && note.contains("特定票种匹配校验"));
        SpecAssetModels.InvoiceTypeDefinition vehicleTax = specCatalog
                .findInvoiceTypeByCode("vehicle_vessel_tax_collection")
                .orElseThrow();
        assertThat(vehicleTax.xmlMarkers).contains("TaxationOfVehicleAndVesselUseTax", "VehicleAndVesselTaxCollection");

        SpecAssetModels.InvoiceTypeDefinition medicalOutpatient = specCatalog.findInvoiceTypeByCode("medical_outpatient")
                .orElseThrow();
        assertThat(medicalOutpatient.xmlMarkers).contains("MedicalService-Outpatient", "MedicalServices-Outpatient");
    }

    private SpecAssetModels.XmlFieldMappingDefinition findXmlMapping(SpecCatalog specCatalog, String fieldKey) {
        return specCatalog.getXmlMappingRegistry().stream()
                .filter(mapping -> fieldKey.equals(mapping.fieldKey))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing XML mapping for " + fieldKey));
    }

    private List<String> asStringList(Object value) {
        if (!(value instanceof List<?> items)) {
            return List.of();
        }
        return items.stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .toList();
    }

    private void assertProfileLayoutCoverage(SpecCatalog specCatalog,
            Map<String, List<SpecAssetModels.NormativeMatrixEntry>> matrixEntriesByProfile,
            String profileId) {
        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog.findPdfLayoutProfile(profileId)
                .orElseThrow();
        List<SpecAssetModels.NormativeMatrixEntry> entries = matrixEntriesByProfile.getOrDefault(profileId, List.of());

        Set<String> coveredRegions = entries.stream()
                .map(entry -> entry.attributes.get("regionId"))
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .collect(Collectors.toSet());
        Set<String> coveredAnchors = entries.stream()
                .flatMap(entry -> asStringList(entry.attributes.get("anchorIds")).stream())
                .collect(Collectors.toSet());
        Set<String> coveredColumns = entries.stream()
                .flatMap(entry -> asStringList(entry.attributes.get("columnIds")).stream())
                .collect(Collectors.toSet());

        assertThat(profile.regions.stream()
                .map(region -> region.id)
                .filter(regionId -> !coveredRegions.contains(regionId))
                .sorted()
                .toList())
                .as("profile %s 的 region 必须全部在规范矩阵中有唯一归属", profileId)
                .isEmpty();

        assertThat(profile.anchors.stream()
                .map(anchor -> anchor.id)
                .filter(anchorId -> !coveredAnchors.contains(anchorId))
                .sorted()
                .toList())
                .as("profile %s 的 anchor 必须全部在规范矩阵中有唯一归属", profileId)
                .isEmpty();

        assertThat(profile.regions.stream()
                .flatMap(region -> region.columns.stream())
                .map(column -> column.id)
                .filter(columnId -> !coveredColumns.contains(columnId))
                .sorted()
                .toList())
                .as("profile %s 的 column 必须全部在规范矩阵中有唯一归属", profileId)
                .isEmpty();
    }
}

