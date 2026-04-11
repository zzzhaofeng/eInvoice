package com.zhaofeng.einvoice.core.service;

import java.util.LinkedHashSet;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;

import com.zhaofeng.einvoice.core.model.CompletenessReport;
import com.zhaofeng.einvoice.core.model.FieldCoverage;
import com.zhaofeng.einvoice.core.model.InvoiceDocument;
import com.zhaofeng.einvoice.core.model.SourceFormat;
import com.zhaofeng.einvoice.core.spec.SpecAssetModels;
import com.zhaofeng.einvoice.core.spec.SpecCatalog;
import com.zhaofeng.einvoice.core.support.FieldPathAccessor;
import com.zhaofeng.einvoice.core.support.QrSupport;

/**
 * 完整性分析器。
 * 这里只判断字段在当前来源路径下是 PRESENT、MISSING、NOT_VISIBLE 还是 NOT_COVERED。
 */
public class CompletenessAnalyzer {

    private static final String PAYMENT_CHANNEL_FIELD_KEY = "remarks.paymentChannel";
    private static final String TRANSACTION_NUMBER_FIELD_KEY = "remarks.transactionNumber";

    private final SpecCatalog specCatalog;

    public CompletenessAnalyzer(SpecCatalog specCatalog) {
        this.specCatalog = specCatalog;
    }

    public CompletenessReport analyze(InvoiceDocument invoiceDocument) {
        CompletenessReport report = new CompletenessReport();
        SourceFormat sourceFormat = resolveSourceFormat(invoiceDocument);
        Set<String> applicableInvoiceTypes = resolveApplicableInvoiceTypes(invoiceDocument, sourceFormat);

        for (SpecAssetModels.FieldCatalogEntry field : specCatalog.getFieldCatalog()) {
            if (!isFieldApplicable(field, applicableInvoiceTypes)) {
                continue;
            }

            FieldCoverage coverage = new FieldCoverage();
            coverage.fieldKey = field.key;
            coverage.source = sourceFormat.name();

            Object value = FieldPathAccessor.getValue(invoiceDocument, field.key);
            if (isQrField(field.key)) {
                populateQrCoverage(invoiceDocument, sourceFormat, report, coverage, value);
            } else if (FieldPathAccessor.hasValue(value)) {
                coverage.status = "PRESENT";
                coverage.reason = "Field value was extracted";
                report.presentCount++;
            } else if (isRemarkPaymentInfoNotVisible(invoiceDocument, field.key)) {
                coverage.status = "NOT_VISIBLE";
                coverage.reason = "备注区未展示支付渠道或交易单号";
                report.notVisibleCount++;
            } else if (isDigitalElectricQrInvoiceCodeNotVisible(invoiceDocument, field.key)) {
                coverage.status = "NOT_VISIBLE";
                coverage.reason = "数电发票二维码中的发票代码按规范可为空";
                report.notVisibleCount++;
            } else if (!isFieldVisible(invoiceDocument, field, sourceFormat)) {
                coverage.status = "NOT_VISIBLE";
                coverage.reason = "Field is not visible in source format " + sourceFormat.name();
                report.notVisibleCount++;
            } else if (!isCovered(invoiceDocument, field.key, sourceFormat)) {
                coverage.status = "NOT_COVERED";
                coverage.reason = "No explicit mapping or extraction rule exists for this field";
                report.notCoveredCount++;
            } else {
                coverage.status = "MISSING";
                coverage.reason = "Field should be visible and covered, but no value was extracted";
                report.missingCount++;
            }
            report.items.add(coverage);
        }
        return report;
    }

    private void populateQrCoverage(InvoiceDocument invoiceDocument, SourceFormat sourceFormat, CompletenessReport report,
            FieldCoverage coverage, Object value) {
        boolean visible = isQrFieldVisible(invoiceDocument, coverage.fieldKey, sourceFormat);

        if (FieldPathAccessor.hasValue(value) && visible) {
            coverage.status = "PRESENT";
            coverage.reason = "Field value was extracted";
            report.presentCount++;
            return;
        }
        if (isDigitalElectricQrInvoiceCodeNotVisible(invoiceDocument, coverage.fieldKey)) {
            coverage.status = "NOT_VISIBLE";
            coverage.reason = "数电发票二维码中的发票代码按规范可为空";
            report.notVisibleCount++;
            return;
        }
        if (!visible) {
            coverage.status = "NOT_VISIBLE";
            coverage.reason = "QR field is not visible on the current source path";
            report.notVisibleCount++;
            return;
        }
        if (!isCovered(invoiceDocument, coverage.fieldKey, sourceFormat)) {
            coverage.status = "NOT_COVERED";
            coverage.reason = "No explicit mapping or extraction rule exists for this field";
            report.notCoveredCount++;
            return;
        }

        coverage.status = "MISSING";
        coverage.reason = "Field should be visible and covered, but no value was extracted";
        report.missingCount++;
    }

    private boolean isFieldVisible(InvoiceDocument invoiceDocument, SpecAssetModels.FieldCatalogEntry field,
            SourceFormat sourceFormat) {
        if (isQrField(field.key)) {
            return isQrFieldVisible(invoiceDocument, field.key, sourceFormat);
        }
        return field.visibleSources.contains(sourceFormat.name());
    }

    private boolean isCovered(InvoiceDocument invoiceDocument, String fieldKey, SourceFormat sourceFormat) {
        if (isQrField(fieldKey)) {
            return isQrFieldCovered(invoiceDocument, fieldKey, sourceFormat);
        }
        if (sourceFormat == SourceFormat.XML || sourceFormat == SourceFormat.OFD) {
            return specCatalog.hasXmlMapping(fieldKey)
                    || invoiceDocument.parseMetadata.hasFieldSource(fieldKey)
                    || invoiceDocument.parseMetadata.hasAncestorFieldSource(fieldKey);
        }
        if (sourceFormat == SourceFormat.PDF) {
            return invoiceDocument.parseMetadata.hasFieldSource(fieldKey)
                    || invoiceDocument.parseMetadata.hasAncestorFieldSource(fieldKey)
                    || specCatalog.pdfProfileSupportsField(invoiceDocument.parseMetadata.matchedTemplateId, fieldKey);
        }
        return false;
    }

    private boolean isFieldApplicable(SpecAssetModels.FieldCatalogEntry field, Set<String> applicableInvoiceTypes) {
        if (field == null || field.invoiceTypes == null || field.invoiceTypes.isEmpty()) {
            return true;
        }
        if (field.invoiceTypes.contains("*")) {
            return true;
        }
        for (String invoiceType : field.invoiceTypes) {
            if (applicableInvoiceTypes.contains(invoiceType)) {
                return true;
            }
        }
        return false;
    }

    private Set<String> resolveApplicableInvoiceTypes(InvoiceDocument invoiceDocument, SourceFormat sourceFormat) {
        LinkedHashSet<String> applicableInvoiceTypes = new LinkedHashSet<>();

        if (isSpecialInvoice(invoiceDocument)) {
            applicableInvoiceTypes.add("digital_special");
        } else if (isNormalInvoice(invoiceDocument)) {
            applicableInvoiceTypes.add("digital_normal");
        }

        if (isRedInvoice(invoiceDocument)) {
            applicableInvoiceTypes.add("red_invoice");
        }

        for (SpecAssetModels.InvoiceTypeDefinition invoiceType : specCatalog.getInvoiceTypes()) {
            if (!"specific".equalsIgnoreCase(invoiceType.category)) {
                continue;
            }
            if (matchesSpecificInvoiceType(invoiceDocument, sourceFormat, invoiceType)) {
                applicableInvoiceTypes.add(invoiceType.code);
            }
        }
        return applicableInvoiceTypes;
    }

    private boolean matchesSpecificInvoiceType(InvoiceDocument invoiceDocument, SourceFormat sourceFormat,
            SpecAssetModels.InvoiceTypeDefinition invoiceType) {
        boolean profileIndicatesType = sourceFormat == SourceFormat.PDF
                && specCatalog.pdfProfileMatchesInvoiceType(invoiceDocument.parseMetadata.matchedTemplateId, invoiceType.code);
        return hasSpecificTypeData(invoiceDocument, invoiceType)
                || profileIndicatesType
                || labelMatchesInvoiceType(invoiceDocument.documentInfo.label, invoiceType)
                || explicitPresentationMatchesInvoiceType(invoiceDocument, invoiceType);
    }

    private boolean explicitPresentationMatchesInvoiceType(InvoiceDocument invoiceDocument,
            SpecAssetModels.InvoiceTypeDefinition invoiceType) {
        return containsInvoiceTypeMarker(invoiceDocument.documentInfo.invoiceTypeName, invoiceType)
                || containsInvoiceTypeMarker(invoiceDocument.documentInfo.title, invoiceType)
                || containsInvoiceTypeMarker(invoiceDocument.documentInfo.generalOrSpecialVatName, invoiceType);
    }

    private boolean containsInvoiceTypeMarker(String rawValue, SpecAssetModels.InvoiceTypeDefinition invoiceType) {
        if (StringUtils.isBlank(rawValue)) {
            return false;
        }
        if (StringUtils.isNotBlank(invoiceType.tagText) && rawValue.contains(invoiceType.tagText)) {
            return true;
        }
        return StringUtils.isNotBlank(invoiceType.name) && rawValue.contains(invoiceType.name);
    }

    private boolean labelMatchesInvoiceType(String label, SpecAssetModels.InvoiceTypeDefinition invoiceType) {
        if (StringUtils.isBlank(label)) {
            return false;
        }
        if (StringUtils.isNotBlank(invoiceType.tagText) && label.contains(invoiceType.tagText)) {
            return true;
        }
        return "differential_taxation".equals(invoiceType.code) && label.contains("差额征税");
    }

    private boolean hasSpecificTypeData(InvoiceDocument invoiceDocument, SpecAssetModels.InvoiceTypeDefinition invoiceType) {
        if (hasSpecificRawNode(invoiceDocument, invoiceType.xmlNodeName)) {
            return true;
        }
        return switch (invoiceType.code) {
        case "differential_taxation" -> hasDifferentialTaxation(invoiceDocument);
        case "construction_service" -> hasConstructionServices(invoiceDocument);
        case "civil_aviation", "railway" -> matchesGeneralOrSpecialVatInvoiceType(invoiceDocument, invoiceType);
        case "real_estate_sale" -> hasRealEstateSale(invoiceDocument);
        case "medical_inpatient" -> hasAnyValue(
                invoiceDocument.specificInfo.medicalServicesInpatient.raw,
                invoiceDocument.specificInfo.medicalServicesInpatient.caseNumber,
                invoiceDocument.specificInfo.medicalServicesInpatient.hospitalizationNumber,
                invoiceDocument.specificInfo.medicalServicesInpatient.patientName,
                invoiceDocument.specificInfo.medicalServicesInpatient.invoiceDetails,
                invoiceDocument.specificInfo.medicalServicesInpatient.feeDetails);
        case "medical_outpatient" -> hasAnyValue(
                invoiceDocument.specificInfo.medicalServiceOutpatient.raw,
                invoiceDocument.specificInfo.medicalServiceOutpatient.patientNumber,
                invoiceDocument.specificInfo.medicalServiceOutpatient.patientName,
                invoiceDocument.specificInfo.medicalServiceOutpatient.invoiceDetails,
                invoiceDocument.specificInfo.medicalServiceOutpatient.otherDetails);
        case "tractor_harvester" -> hasAnyValue(
                invoiceDocument.specificInfo.tractorAndHarvester.engineCode,
                invoiceDocument.specificInfo.tractorAndHarvester.chassisCode);
        case "real_estate_lease" -> hasRealEstateLease(invoiceDocument);
        case "freight_transport" -> hasAnyValue(invoiceDocument.specificInfo.freightServices);
        case "passenger_transport" -> hasAnyValue(invoiceDocument.specificInfo.passengerTransportations);
        case "toll" -> hasTollLineItemData(invoiceDocument);
        case "vehicle_vessel_tax_collection" -> hasVehicleAndVesselTax(invoiceDocument);
        case "scrap_product_purchase" -> containsInvoiceTypeMarker(invoiceDocument.documentInfo.label, invoiceType)
                || containsInvoiceTypeMarker(invoiceDocument.documentInfo.invoiceTypeName, invoiceType)
                || containsInvoiceTypeMarker(invoiceDocument.documentInfo.title, invoiceType);
        default -> false;
        };
    }

    private boolean hasSpecificRawNode(InvoiceDocument invoiceDocument, String xmlNodeName) {
        return StringUtils.isNotBlank(xmlNodeName) && invoiceDocument.specificInfo.raw.containsKey(xmlNodeName);
    }

    private boolean isQrFieldCovered(InvoiceDocument invoiceDocument, String fieldKey, SourceFormat sourceFormat) {
        if (QrSupport.isOfdTextFallbackDocument(invoiceDocument)) {
            return false;
        }
        if (sourceFormat == SourceFormat.PDF) {
            return true;
        }
        if (sourceFormat == SourceFormat.XML) {
            return isQrFieldVisible(invoiceDocument, fieldKey, sourceFormat);
        }
        if (sourceFormat == SourceFormat.OFD) {
            if (QrSupport.isOfdEmbeddedXmlDocument(invoiceDocument)) {
                return isQrFieldVisible(invoiceDocument, fieldKey, sourceFormat);
            }
            if (QrSupport.isOfdLayoutDocument(invoiceDocument)) {
                return true;
            }
        }
        return false;
    }

    private SourceFormat resolveSourceFormat(InvoiceDocument invoiceDocument) {
        if (invoiceDocument.parseMetadata.detectedSourceFormat != null
                && invoiceDocument.parseMetadata.detectedSourceFormat != SourceFormat.AUTO) {
            return resolveEffectiveCoverageFormat(invoiceDocument, invoiceDocument.parseMetadata.detectedSourceFormat);
        }
        if (invoiceDocument.parseMetadata.sourceFormat != null) {
            return resolveEffectiveCoverageFormat(invoiceDocument, SourceFormat.valueOf(invoiceDocument.parseMetadata.sourceFormat));
        }
        return SourceFormat.AUTO;
    }

    private SourceFormat resolveEffectiveCoverageFormat(InvoiceDocument invoiceDocument, SourceFormat sourceFormat) {
        if (sourceFormat == SourceFormat.OFD
                && ("text-fallback".equalsIgnoreCase(invoiceDocument.parseMetadata.ofdParseStrategy)
                        || StringUtils.startsWithIgnoreCase(invoiceDocument.parseMetadata.extractionMode, "ofd-layout-text"))) {
            return SourceFormat.PDF;
        }
        return sourceFormat;
    }

    private boolean isSpecialInvoice(InvoiceDocument invoiceDocument) {
        if ("01".equals(invoiceDocument.documentInfo.invoiceTypeCode)) {
            return true;
        }
        if ("01".equals(invoiceDocument.documentInfo.generalOrSpecialVatCode)) {
            return true;
        }
        String combinedText = StringUtils.defaultString(invoiceDocument.documentInfo.invoiceTypeName)
                + StringUtils.defaultString(invoiceDocument.documentInfo.generalOrSpecialVatName)
                + StringUtils.defaultString(invoiceDocument.documentInfo.title);
        return containsAny(combinedText, "专用发票", "增值税专用发票");
    }

    private boolean isNormalInvoice(InvoiceDocument invoiceDocument) {
        if ("02".equals(invoiceDocument.documentInfo.invoiceTypeCode)) {
            return true;
        }
        if ("02".equals(invoiceDocument.documentInfo.generalOrSpecialVatCode)) {
            return true;
        }
        String combinedText = StringUtils.defaultString(invoiceDocument.documentInfo.invoiceTypeName)
                + StringUtils.defaultString(invoiceDocument.documentInfo.generalOrSpecialVatName)
                + StringUtils.defaultString(invoiceDocument.documentInfo.title);
        return containsAny(combinedText, "普通发票");
    }

    private boolean hasDifferentialTaxation(InvoiceDocument invoiceDocument) {
        InvoiceDocument.DifferentialTaxation differentialTaxation = invoiceDocument.specificInfo.differentialTaxation;
        return differentialTaxation.deduction != null
                || differentialTaxation.salesIncludingTax != null
                || StringUtils.isNotBlank(differentialTaxation.typeCode)
                || containsAny(invoiceDocument.documentInfo.label, "差额征税")
                || invoiceDocument.specificInfo.raw.containsKey("DifferentialTaxation");
    }

    private boolean isRedInvoice(InvoiceDocument invoiceDocument) {
        InvoiceDocument.RedEInvoice redEInvoice = invoiceDocument.specificInfo.redEInvoice;
        return StringUtils.isNotBlank(redEInvoice.originalInvoiceCode)
                || StringUtils.isNotBlank(redEInvoice.creditNoteNumber)
                || containsAny(invoiceDocument.documentInfo.title, "红字")
                || containsAny(invoiceDocument.documentInfo.invoiceTypeName, "红字");
    }

    private boolean hasVehicleAndVesselTax(InvoiceDocument invoiceDocument) {
        InvoiceDocument.TaxationOfVehicleAndVesselUseTax taxation = invoiceDocument.specificInfo.taxationOfVehicleAndVesselUseTax;
        return taxation.amount != null
                || taxation.lateFeeAmount != null
                || taxation.totalAmount != null
                || StringUtils.isNotBlank(taxation.policyNo)
                || StringUtils.isNotBlank(taxation.classNo);
    }

    private boolean hasRealEstateLease(InvoiceDocument invoiceDocument) {
        return hasAnyValue(
                invoiceDocument.specificInfo.realEstateLease.realEstateWarrantNumber,
                invoiceDocument.specificInfo.realEstateLease.realEstateAddress,
                invoiceDocument.specificInfo.realEstateLease.leaseTermBeginsAndEnds,
                invoiceDocument.specificInfo.realEstateLease.crossRegionIdentifier,
                invoiceDocument.specificInfo.realEstateLease.plateNumber);
    }

    private boolean hasRealEstateSale(InvoiceDocument invoiceDocument) {
        return hasAnyValue(
                invoiceDocument.specificInfo.realEstateSales.realEstateWarrantNumber,
                invoiceDocument.specificInfo.realEstateSales.realEstateAddress,
                invoiceDocument.specificInfo.realEstateSales.realEstateUnitNumber,
                invoiceDocument.specificInfo.realEstateSales.actualTransactionAmountIncludingTax,
                invoiceDocument.specificInfo.realEstateSales.landValueAddedTaxProjectNumber,
                invoiceDocument.specificInfo.realEstateSales.crossRegionIdentifier,
                invoiceDocument.specificInfo.realEstateSales.approvedTaxPrice);
    }

    private boolean matchesGeneralOrSpecialVatInvoiceType(InvoiceDocument invoiceDocument,
            SpecAssetModels.InvoiceTypeDefinition invoiceType) {
        String headerCode = StringUtils.trimToEmpty(invoiceDocument.documentInfo.generalOrSpecialVatCode);
        String headerName = StringUtils.trimToEmpty(invoiceDocument.documentInfo.generalOrSpecialVatName);
        if ("civil_aviation".equals(invoiceType.code)) {
            return "06".equals(headerCode) || StringUtils.equals(invoiceType.name, headerName);
        }
        if ("railway".equals(invoiceType.code)) {
            return "05".equals(headerCode) || StringUtils.equals(invoiceType.name, headerName);
        }
        return false;
    }

    private boolean hasConstructionServices(InvoiceDocument invoiceDocument) {
        return hasAnyValue(
                invoiceDocument.specificInfo.constructionServices.occurredSite,
                invoiceDocument.specificInfo.constructionServices.itemName,
                invoiceDocument.specificInfo.constructionServices.landValueAddedTaxProjectNumber,
                invoiceDocument.specificInfo.constructionServices.crossRegionIdentifier,
                invoiceDocument.specificInfo.constructionServices.details);
    }

    private boolean hasTollLineItemData(InvoiceDocument invoiceDocument) {
        return invoiceDocument.lineItems.stream()
                .anyMatch(lineItem -> hasAnyValue(
                        lineItem.plateNumber,
                        lineItem.vehicleType,
                        lineItem.travelDateStart,
                        lineItem.travelDateEnd));
    }

    private boolean hasAnyValue(Object... values) {
        for (Object value : values) {
            if (FieldPathAccessor.hasValue(value)) {
                return true;
            }
        }
        return false;
    }

    private boolean isQrField(String fieldKey) {
        return StringUtils.startsWith(fieldKey, "documentInfo.qrInfo.");
    }

    private boolean isQrFieldVisible(InvoiceDocument invoiceDocument, String fieldKey, SourceFormat sourceFormat) {
        return QrSupport.isQrFieldVisibleOnCurrentPath(invoiceDocument, fieldKey, sourceFormat);
    }

    private boolean isRemarkPaymentInfoNotVisible(InvoiceDocument invoiceDocument, String fieldKey) {
        if (!PAYMENT_CHANNEL_FIELD_KEY.equals(fieldKey) && !TRANSACTION_NUMBER_FIELD_KEY.equals(fieldKey)) {
            return false;
        }
        if (!invoiceDocument.additionalInfo.transactionRecords.isEmpty()) {
            return false;
        }
        if (invoiceDocument.parseMetadata.hasFieldSource(PAYMENT_CHANNEL_FIELD_KEY)
                || invoiceDocument.parseMetadata.hasFieldSource(TRANSACTION_NUMBER_FIELD_KEY)
                || invoiceDocument.parseMetadata.hasFieldSource("additionalInfo.transactionRecords")) {
            return false;
        }
        String remarkText = StringUtils.trimToEmpty(invoiceDocument.remarks.remark);
        return StringUtils.isBlank(remarkText) || !containsPaymentInfoMarker(remarkText);
    }

    private boolean containsPaymentInfoMarker(String remarkText) {
        return StringUtils.containsAny(remarkText,
                "支付渠道",
                "Payment Channel",
                "交易单号",
                "Transaction Number");
    }

    private boolean containsAny(String rawValue, String... fragments) {
        if (StringUtils.isBlank(rawValue)) {
            return false;
        }
        for (String fragment : fragments) {
            if (rawValue.contains(fragment)) {
                return true;
            }
        }
        return false;
    }

    private boolean isDigitalElectricQrInvoiceCodeNotVisible(InvoiceDocument invoiceDocument, String fieldKey) {
        if (!"documentInfo.qrInfo.invoiceCode".equals(fieldKey)) {
            return false;
        }
        String rawPayload = StringUtils.trimToEmpty(invoiceDocument.documentInfo.qrInfo.rawPayload);
        if (StringUtils.isBlank(rawPayload)) {
            return false;
        }
        String[] parts = rawPayload.split(",", -1);
        if (parts.length < 3) {
            return false;
        }
        String qrInvoiceTypeCode = StringUtils.trimToEmpty(invoiceDocument.documentInfo.qrInfo.invoiceTypeCode);
        return ("31".equals(qrInvoiceTypeCode) || "32".equals(qrInvoiceTypeCode))
                && StringUtils.isBlank(parts[2]);
    }
}
