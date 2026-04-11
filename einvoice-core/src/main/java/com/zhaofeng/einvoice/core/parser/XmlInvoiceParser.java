package com.zhaofeng.einvoice.core.parser;

import java.math.BigDecimal;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import com.zhaofeng.einvoice.core.model.InvoiceDocument;
import com.zhaofeng.einvoice.core.model.SourceFormat;
import com.zhaofeng.einvoice.core.spec.SpecAssetModels;
import com.zhaofeng.einvoice.core.spec.SpecCatalog;
import com.zhaofeng.einvoice.core.support.FieldPathAccessor;
import com.zhaofeng.einvoice.core.support.TextNormalizationSupport;
import com.zhaofeng.einvoice.core.support.XmlSupport;

/**
 * XML / OFD embedded-xml 结构化解析器。
 * 这条链路优先消费显式 XML 节点，再补充少量可证明的派生字段。
 */
public class XmlInvoiceParser {

    private static final Pattern ADDRESS_TEL_PATTERN = Pattern.compile("^(?<address>.*?)(?:\\s+)(?<phone>[+0-9][0-9\\-()]{5,})$");
    private static final Pattern LABELED_BANK_ACCOUNT_PATTERN = Pattern.compile(
            "^(?:(?:购方|销方)?开户银行[:：])?(?<bank>.+?)(?:[;；,，\\s]+(?:银行账号|账号)[:：]?)\\s*(?<account>[0-9A-Za-z]{6,})$");
    private static final Pattern TRAILING_BANK_ACCOUNT_PATTERN = Pattern.compile(
            "^(?<bank>.+?)[\\s:：;；,，]+(?<account>[0-9A-Za-z]{6,})$");

    private static final String RAILWAY_TITLE_KEYWORD = "\u94c1\u8def\u7535\u5b50\u5ba2\u7968";
    private static final String CIVIL_AVIATION_TITLE_KEYWORD = "\u822a\u7a7a\u8fd0\u8f93\u5ba2\u7968\u7535\u5b50\u884c\u7a0b\u5355";

    private final SpecCatalog specCatalog;
    private final InvoiceTypeDetector invoiceTypeDetector;

    public XmlInvoiceParser(SpecCatalog specCatalog, InvoiceTypeDetector invoiceTypeDetector) {
        this.specCatalog = specCatalog;
        this.invoiceTypeDetector = invoiceTypeDetector;
    }

    // 民航 / 铁路当前只开放头部票种字段；结构化 XML / OFD embedded-xml 不应把明细或 specificInfo 提升到公开面。
    private boolean shouldSuppressHeaderOnlyStructuredDetails(InvoiceDocument invoiceDocument) {
        String generalOrSpecialVatCode = StringUtils.trimToEmpty(invoiceDocument.documentInfo.generalOrSpecialVatCode);
        if ("05".equals(generalOrSpecialVatCode) || "06".equals(generalOrSpecialVatCode)) {
            return true;
        }
        return StringUtils.contains(invoiceDocument.documentInfo.generalOrSpecialVatName, RAILWAY_TITLE_KEYWORD)
                || StringUtils.contains(invoiceDocument.documentInfo.generalOrSpecialVatName, CIVIL_AVIATION_TITLE_KEYWORD)
                || StringUtils.contains(invoiceDocument.documentInfo.invoiceTypeName, RAILWAY_TITLE_KEYWORD)
                || StringUtils.contains(invoiceDocument.documentInfo.invoiceTypeName, CIVIL_AVIATION_TITLE_KEYWORD)
                || StringUtils.contains(invoiceDocument.documentInfo.title, RAILWAY_TITLE_KEYWORD)
                || StringUtils.contains(invoiceDocument.documentInfo.title, CIVIL_AVIATION_TITLE_KEYWORD);
    }

    // 统一处理原生 XML 和 OFD 内嵌 XML，两者共用同一套结构化解析逻辑。
    public InvoiceDocument parse(byte[] xmlBytes, String fileName, SourceFormat sourceFormat) {
        Document document = XmlSupport.parse(xmlBytes);
        InvoiceDocument invoiceDocument = new InvoiceDocument();
        invoiceDocument.parseMetadata.fileName = fileName;
        invoiceDocument.parseMetadata.sourceFormat = sourceFormat.name();
        invoiceDocument.parseMetadata.xmlVersion = extractStructuredXmlVersion(document);
        invoiceDocument.parseMetadata.extractionMode = sourceFormat == SourceFormat.OFD ? "ofd-embedded-xml" : "xml-structured";
        invoiceDocument.documentInfo.sourceFormat = sourceFormat.name();
        invoiceDocument.parseMetadata.evidenceFlags.add(sourceFormat == SourceFormat.OFD ? "embedded-xml" : "xml-structured");

        for (SpecAssetModels.XmlFieldMappingDefinition mapping : specCatalog.getXmlMappings()) {
            if ("scalar".equalsIgnoreCase(mapping.mode)) {
                String value = XmlSupport.findFirstString(document, mapping.paths);
                FieldPathAccessor.setValue(invoiceDocument, mapping.fieldKey, value, sourceFormat, "xpath");
            }
        }
        normalizeHeaderInvoiceTypeInfo(invoiceDocument, sourceFormat);
        normalizePartyAddressAndPhone(invoiceDocument, "seller", invoiceDocument.seller.address, invoiceDocument.seller.phone, sourceFormat);
        normalizePartyAddressAndPhone(invoiceDocument, "buyer", invoiceDocument.buyer.address, invoiceDocument.buyer.phone, sourceFormat);
        normalizeRemarkBankInfos(invoiceDocument, sourceFormat);

        parseSpecificInfo(invoiceDocument, document, sourceFormat);
        parseAdditionalInfo(invoiceDocument, document, sourceFormat);
        parseTaxSupervisionInfo(invoiceDocument, document, sourceFormat);
        parseLineItems(invoiceDocument, document, sourceFormat);
        populateQrInfoFromStructuredXml(invoiceDocument, sourceFormat);

        deriveTitleFromInvoiceTypeNameIfBlank(invoiceDocument, sourceFormat);

        invoiceTypeDetector.detect(invoiceDocument, XmlSupport.documentText(document));
        deriveTitleFromInvoiceTypeNameIfBlank(invoiceDocument, sourceFormat);
        invoiceDocument.parseMetadata.parserVersion = sourceFormat == SourceFormat.OFD ? "ofd-v4-1.0" : "xml-v4-1.0";
        return invoiceDocument;
    }

    // SpecificInformation 是 XML 侧最复杂的结构化子树，这里统一按节点类型分发。
    private void parseSpecificInfo(InvoiceDocument invoiceDocument, Document document, SourceFormat sourceFormat) {
        if (shouldSuppressHeaderOnlyStructuredDetails(invoiceDocument)) {
            return;
        }
        Element specificInfo = XmlSupport.findFirstElement(document, List.of("//*[local-name()='SpecificInformation']"));
        if (specificInfo != null) {
            invoiceDocument.specificInfo.raw = XmlSupport.toStructuredMap(specificInfo);
            FieldPathAccessor.recordSource(invoiceDocument, "specificInfo", sourceFormat, "xml-subtree", null);
            parseAgriculturalProductsSales(invoiceDocument, specificInfo, sourceFormat);
            parseAgriculturalProductsPurchase(invoiceDocument, specificInfo, sourceFormat);
            parsePhotovoltaicPurchase(invoiceDocument, specificInfo, sourceFormat);
            parseRareEarth(invoiceDocument, specificInfo, sourceFormat);
            parseRefinedOil(invoiceDocument, specificInfo, sourceFormat);
            parseTobacco(invoiceDocument, specificInfo, sourceFormat);
            parseElectronicTobacco(invoiceDocument, specificInfo, sourceFormat);
            parseDifferentialTaxation(invoiceDocument, specificInfo, sourceFormat);
            parseRedEInvoice(invoiceDocument, specificInfo, sourceFormat);
            parseConstructionServices(invoiceDocument, specificInfo, sourceFormat);
            parseRealEstateSales(invoiceDocument, specificInfo, sourceFormat);
            parseRealEstateLease(invoiceDocument, specificInfo, sourceFormat);
            parseFreightService(invoiceDocument, specificInfo, sourceFormat);
            parsePassengerTransportation(invoiceDocument, specificInfo, sourceFormat);
            parseTaxationOfVehicleAndVesselUseTax(invoiceDocument, specificInfo, sourceFormat);
            parseMedicalServiceOutpatient(invoiceDocument, specificInfo, sourceFormat);
            parseMedicalServicesInpatient(invoiceDocument, specificInfo, sourceFormat);
            parseTractorAndHarvester(invoiceDocument, specificInfo, sourceFormat);
        }
    }

    private void parseAgriculturalProductsSales(InvoiceDocument invoiceDocument, Element specificInfo, SourceFormat sourceFormat) {
        parseGenericSpecificElement(invoiceDocument,
                invoiceDocument.specificInfo.agriculturalProductsSales,
                "specificInfo.agriculturalProductsSales",
                findFirstElementByAliases(specificInfo, "AgriculturalProductsSales"),
                sourceFormat);
    }

    private void parseAgriculturalProductsPurchase(InvoiceDocument invoiceDocument, Element specificInfo, SourceFormat sourceFormat) {
        parseGenericSpecificElement(invoiceDocument,
                invoiceDocument.specificInfo.agriculturalProductsPurchase,
                "specificInfo.agriculturalProductsPurchase",
                findFirstElementByAliases(specificInfo, "AgriculturalProductsPurchase"),
                sourceFormat);
    }

    private void parsePhotovoltaicPurchase(InvoiceDocument invoiceDocument, Element specificInfo, SourceFormat sourceFormat) {
        parseGenericSpecificElement(invoiceDocument,
                invoiceDocument.specificInfo.photovoltaicPurchase,
                "specificInfo.photovoltaicPurchase",
                findFirstElementByAliases(specificInfo, "PhotovoltaicPurchase"),
                sourceFormat);
    }

    private void parseRareEarth(InvoiceDocument invoiceDocument, Element specificInfo, SourceFormat sourceFormat) {
        parseGenericSpecificElement(invoiceDocument,
                invoiceDocument.specificInfo.rareEarth,
                "specificInfo.rareEarth",
                findFirstElementByAliases(specificInfo, "RareEarth"),
                sourceFormat);
    }

    private void parseRefinedOil(InvoiceDocument invoiceDocument, Element specificInfo, SourceFormat sourceFormat) {
        parseGenericSpecificElement(invoiceDocument,
                invoiceDocument.specificInfo.refinedOil,
                "specificInfo.refinedOil",
                findFirstElementByAliases(specificInfo, "RefinedOil"),
                sourceFormat);
    }

    private void parseTobacco(InvoiceDocument invoiceDocument, Element specificInfo, SourceFormat sourceFormat) {
        parseGenericSpecificElement(invoiceDocument,
                invoiceDocument.specificInfo.tobacco,
                "specificInfo.tobacco",
                findFirstElementByAliases(specificInfo, "Tobacco"),
                sourceFormat);
    }

    private void parseElectronicTobacco(InvoiceDocument invoiceDocument, Element specificInfo, SourceFormat sourceFormat) {
        parseGenericSpecificElement(invoiceDocument,
                invoiceDocument.specificInfo.electronicTobacco,
                "specificInfo.electronicTobacco",
                findFirstElementByAliases(specificInfo, "ElectronicTobacco"),
                sourceFormat);
    }

    private void parseAdditionalInfo(InvoiceDocument invoiceDocument, Document document, SourceFormat sourceFormat) {
        Element additionalInfo = XmlSupport.findFirstElement(document, List.of("//*[local-name()='AdditionalInformation']"));
        if (additionalInfo == null) {
            return;
        }
        invoiceDocument.additionalInfo.raw = XmlSupport.toStructuredMap(additionalInfo);
        FieldPathAccessor.setValue(invoiceDocument, "additionalInfo.remark",
                XmlSupport.childText(additionalInfo, "Remark"), sourceFormat, "xml-subtree");

        for (Element transaction : XmlSupport.findDescendantsByLocalName(additionalInfo, "TransactionRecord")) {
            InvoiceDocument.TransactionRecord record = new InvoiceDocument.TransactionRecord();
            record.paymentChannel = XmlSupport.childText(transaction, "PaymentChannel");
            record.transactionNumber = XmlSupport.childText(transaction, "TransactionNumber");
            invoiceDocument.additionalInfo.transactionRecords.add(record);
        }
        for (Element additional : XmlSupport.findDescendantsByLocalName(additionalInfo, "Additional")) {
            InvoiceDocument.AdditionalEntry entry = new InvoiceDocument.AdditionalEntry();
            entry.information = XmlSupport.childText(additional, "Information");
            entry.informationType = XmlSupport.childText(additional, "InformationType");
            entry.informationValue = XmlSupport.childText(additional, "InformationValue");
            if (StringUtils.isNotBlank(entry.information) || StringUtils.isNotBlank(entry.informationValue)) {
                invoiceDocument.additionalInfo.additions.add(entry);
            }
        }
        FieldPathAccessor.recordSource(invoiceDocument, "additionalInfo", sourceFormat, "xml-subtree", null);
        if (!invoiceDocument.additionalInfo.additions.isEmpty()) {
            FieldPathAccessor.recordSource(invoiceDocument, "additionalInfo.additions", sourceFormat, "xml-subtree", null);
        }
        if (!invoiceDocument.additionalInfo.transactionRecords.isEmpty()) {
            FieldPathAccessor.recordSource(invoiceDocument, "additionalInfo.transactionRecords", sourceFormat, "xml-subtree", null);
            InvoiceDocument.TransactionRecord firstRecord = invoiceDocument.additionalInfo.transactionRecords.get(0);
            FieldPathAccessor.setValue(invoiceDocument, "remarks.paymentChannel", firstRecord.paymentChannel, sourceFormat, "xml-subtree");
            FieldPathAccessor.setValue(invoiceDocument, "remarks.transactionNumber", firstRecord.transactionNumber, sourceFormat, "xml-subtree");
        }
    }

    private void parseTaxSupervisionInfo(InvoiceDocument invoiceDocument, Document document, SourceFormat sourceFormat) {
        Element taxSupervisionInfo = XmlSupport.findFirstElement(document, List.of("//*[local-name()='TaxSupervisionInfo']"));
        if (taxSupervisionInfo == null) {
            return;
        }
        invoiceDocument.taxSupervisionInfo.raw = XmlSupport.toStructuredMap(taxSupervisionInfo);
        FieldPathAccessor.setValue(invoiceDocument, "taxSupervisionInfo.invoiceNumber",
                XmlSupport.childText(taxSupervisionInfo, "InvoiceNumber"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "taxSupervisionInfo.issueTime",
                XmlSupport.childText(taxSupervisionInfo, "IssueTime"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "taxSupervisionInfo.taxBureauCode",
                XmlSupport.childText(taxSupervisionInfo, "TaxBureauCode"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "taxSupervisionInfo.taxBureauName",
                XmlSupport.childText(taxSupervisionInfo, "TaxBureauName"), sourceFormat, "xml-subtree");
    }

    private void parseLineItems(InvoiceDocument invoiceDocument, Document document, SourceFormat sourceFormat) {
        if (shouldSuppressHeaderOnlyStructuredDetails(invoiceDocument)) {
            return;
        }
        Element goodsInfos = XmlSupport.findFirstElementByLocalName(document, "GoodsInfos");
        if (goodsInfos == null) {
            return;
        }
        for (Element item : XmlSupport.childElements(goodsInfos)) {
            InvoiceDocument.LineItem lineItem = new InvoiceDocument.LineItem();
            lineItem.serialNumber = XmlSupport.childText(item, "DetailSerialNumber", "SerialNumber", "LineNumber");
            lineItem.name = XmlSupport.childText(item, "Item", "ProjectName", "CostDetails");
            lineItem.plateNumber = XmlSupport.childText(item, "PlateNumber", "plateNumber", "Cphm", "cphm");
            lineItem.vehicleType = XmlSupport.childText(item, "VehicleType", "Vehicletype", "VehicleTypeName",
                    "vehicleType", "vehicleTypeName", "Cllxmc", "cllxmc");
            lineItem.travelDateStart = XmlSupport.childText(item, "TravelDateStart", "TravelStartDate",
                    "TravelDateBegin", "travelDateStart", "Txrqq", "txrqq");
            lineItem.travelDateEnd = XmlSupport.childText(item, "TravelDateEnd", "TravelEndDate",
                    "TravelDateStop", "travelDateEnd", "Txrqz", "txrqz");
            lineItem.model = XmlSupport.childText(item, "Specification");
            lineItem.unit = XmlSupport.childText(item, "MeasurementDimension", "MeaUnits");
            lineItem.count = FieldPathAccessor.parseDecimal(XmlSupport.childText(item, "Quantity"));
            lineItem.price = FieldPathAccessor.parseDecimal(XmlSupport.childText(item, "Price"));
            lineItem.amount = FieldPathAccessor.parseDecimal(XmlSupport.childText(item, "Amount"));
            lineItem.taxRateDisplay = XmlSupport.childText(item, "TaxScheme", "TaxRate");
            lineItem.taxRate = parseTaxRate(lineItem.taxRateDisplay);
            lineItem.taxAmount = FieldPathAccessor.parseDecimal(XmlSupport.childText(item, "TaxAmount", "ComTaxAm"));
            lineItem.amountIncludingTax = FieldPathAccessor.parseDecimal(XmlSupport.childText(item, "TaxInclusiveAmount"));
            lineItem.taxClassificationCode = XmlSupport.childText(item, "TaxClassificationCode", "MIISCode");
            lineItem.lineNature = XmlSupport.childText(item, "LineNature");
            lineItem.preferentialPolicyFlag = XmlSupport.childText(item, "PreferentialPolicyFlag");
            lineItem.correspondingBlueLineNumber = XmlSupport.childText(item, "CorrespondingBlueInvoiceDetailSerialNumber",
                    "HospitalInvoiceDetailsSerialNumber");
            if (StringUtils.isNotBlank(lineItem.name) || lineItem.amount != null) {
                invoiceDocument.lineItems.add(lineItem);
            }
        }
        if (!invoiceDocument.lineItems.isEmpty()) {
            FieldPathAccessor.recordSource(invoiceDocument, "lineItems", sourceFormat, "goodsinfos", null);
        }
    }

    private BigDecimal parseTaxRate(String rawValue) {
        if (StringUtils.isBlank(rawValue)) {
            return null;
        }
        String normalized = rawValue.trim();
        if ("免税".equals(normalized) || "不征税".equals(normalized) || "***".equals(normalized)
                || isZeroRateDisplay(normalized)) {
            return BigDecimal.ZERO;
        }
        BigDecimal value = FieldPathAccessor.parseDecimal(normalized.replace("%", ""));
        return value == null ? null : value.divide(new BigDecimal("100"));
    }

    private boolean isZeroRateDisplay(String rawValue) {
        String normalized = StringUtils.trimToEmpty(rawValue);
        return "0%".equals(normalized) || "0％".equals(normalized) || "0税率".equals(normalized);
    }

    private void parseDifferentialTaxation(InvoiceDocument invoiceDocument, Element specificInfo, SourceFormat sourceFormat) {
        Element differentialTaxation = XmlSupport.findFirstElementByLocalName(specificInfo, "DifferentialTaxation");
        if (differentialTaxation == null) {
            return;
        }
        FieldPathAccessor.recordSource(invoiceDocument, "specificInfo.differentialTaxation", sourceFormat, "xml-subtree", null);
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.differentialTaxation.deduction",
                XmlSupport.childText(differentialTaxation, "Deduction"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.differentialTaxation.salesIncludingTax",
                XmlSupport.childText(differentialTaxation, "SalesIncludingTax"), sourceFormat, "xml-subtree");
    }

    private void parseRedEInvoice(InvoiceDocument invoiceDocument, Element specificInfo, SourceFormat sourceFormat) {
        Element redEInvoice = XmlSupport.findFirstElementByLocalName(specificInfo, "RedEInvoice");
        if (redEInvoice == null) {
            return;
        }
        FieldPathAccessor.recordSource(invoiceDocument, "specificInfo.redEInvoice", sourceFormat, "xml-subtree", null);
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.redEInvoice.originalInvoiceCode",
                XmlSupport.childText(redEInvoice, "OriginalInvoiceCode"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.redEInvoice.creditNoteNumber",
                XmlSupport.childText(redEInvoice, "CreditNoteNumber"), sourceFormat, "xml-subtree");
    }

    private void parseConstructionServices(InvoiceDocument invoiceDocument, Element specificInfo, SourceFormat sourceFormat) {
        Element constructionServices = findFirstElementByAliases(specificInfo, "ConstructionServices", "ConstructionService");
        if (constructionServices == null) {
            return;
        }
        FieldPathAccessor.recordSource(invoiceDocument, "specificInfo.constructionServices", sourceFormat, "xml-subtree", null);
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.constructionServices.occurredSite",
                XmlSupport.childText(constructionServices, "OccurredSite"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.constructionServices.itemName",
                XmlSupport.childText(constructionServices, "ItemName"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.constructionServices.landValueAddedTaxProjectNumber",
                XmlSupport.childText(constructionServices, "LandValueAddedTaxProjectNumber"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.constructionServices.crossRegionIdentifier",
                XmlSupport.childText(constructionServices, "CrossRegionIdentifier"), sourceFormat, "xml-subtree");
    }

    private void parseRealEstateSales(InvoiceDocument invoiceDocument, Element specificInfo, SourceFormat sourceFormat) {
        Element realEstateSales = findFirstElementByAliases(specificInfo, "RealEstateSales");
        if (realEstateSales == null) {
            return;
        }
        FieldPathAccessor.recordSource(invoiceDocument, "specificInfo.realEstateSales", sourceFormat, "xml-subtree", null);
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.realEstateSales.realEstateWarrantNumber",
                XmlSupport.childText(realEstateSales, "RealEstateWarrantNumber"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.realEstateSales.realEstateAddress",
                XmlSupport.childText(realEstateSales, "RealEstateAddress"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.realEstateSales.realEstateUnitNumber",
                XmlSupport.childText(realEstateSales, "RealEstateUnitNumber"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.realEstateSales.actualTransactionAmountIncludingTax",
                XmlSupport.childText(realEstateSales, "ActualTransactionAmountIncludingTax"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.realEstateSales.landValueAddedTaxProjectNumber",
                XmlSupport.childText(realEstateSales, "LandValueAddedTaxProjectNumber"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.realEstateSales.crossRegionIdentifier",
                XmlSupport.childText(realEstateSales, "CrossRegionIdentifier"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.realEstateSales.approvedTaxPrice",
                XmlSupport.childText(realEstateSales, "ApprovedTaxPrice"), sourceFormat, "xml-subtree");
    }

    private void parseMedicalServiceOutpatient(InvoiceDocument invoiceDocument, Element specificInfo, SourceFormat sourceFormat) {
        Element medicalServiceOutpatient = findFirstElementByAliases(specificInfo, "MedicalService-Outpatient",
                "MedicalServices-Outpatient");
        if (medicalServiceOutpatient == null) {
            return;
        }
        invoiceDocument.specificInfo.medicalServiceOutpatient.raw = XmlSupport.toStructuredMap(medicalServiceOutpatient);
        FieldPathAccessor.recordSource(invoiceDocument, "specificInfo.medicalServiceOutpatient", sourceFormat, "xml-subtree",
                null);
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServiceOutpatient.bizCode",
                XmlSupport.childText(medicalServiceOutpatient, "BizCode"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServiceOutpatient.patientNumber",
                XmlSupport.childText(medicalServiceOutpatient, "PatientNumber"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServiceOutpatient.medicalDate",
                XmlSupport.childText(medicalServiceOutpatient, "MedicalDate"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServiceOutpatient.orgType",
                XmlSupport.childText(medicalServiceOutpatient, "OrgType"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServiceOutpatient.otherOrgType",
                XmlSupport.childText(medicalServiceOutpatient, "OtherOrgType"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServiceOutpatient.medicalInsuranceType",
                XmlSupport.childText(medicalServiceOutpatient, "MedicalInsuranceType"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServiceOutpatient.otherMedicalInsuranceType",
                XmlSupport.childText(medicalServiceOutpatient, "OtherMedicalInsuranceType"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServiceOutpatient.medicalInsuranceId",
                XmlSupport.childText(medicalServiceOutpatient, "MedicalInsuranceID", "MedicalInsuranceId"), sourceFormat,
                "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServiceOutpatient.gender",
                XmlSupport.childText(medicalServiceOutpatient, "Gender"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServiceOutpatient.fundPayAmount",
                XmlSupport.childText(medicalServiceOutpatient, "FundPayAmount"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServiceOutpatient.otherPayAmount",
                XmlSupport.childText(medicalServiceOutpatient, "OtherPayAmount"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServiceOutpatient.accountPayAmount",
                XmlSupport.childText(medicalServiceOutpatient, "AccountPayAmount"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServiceOutpatient.ownPayAmount",
                XmlSupport.childText(medicalServiceOutpatient, "OwnPayAmount"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServiceOutpatient.selfpaymentAmount",
                XmlSupport.childText(medicalServiceOutpatient, "SelfpaymentAmount"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServiceOutpatient.selfpaymentCost",
                XmlSupport.childText(medicalServiceOutpatient, "SelfpaymentCost"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServiceOutpatient.patientName",
                XmlSupport.childText(medicalServiceOutpatient, "PatientName"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServiceOutpatient.patientIdType",
                XmlSupport.childText(medicalServiceOutpatient, "PatientIdType", "PatientIDType"), sourceFormat,
                "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServiceOutpatient.patientIdNumber",
                XmlSupport.childText(medicalServiceOutpatient, "PatientIdNumber", "PatientIDNumber"), sourceFormat,
                "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServiceOutpatient.provinceCustomElementCount",
                XmlSupport.childText(medicalServiceOutpatient, "QuantityOfProvinceCustomElement"), sourceFormat,
                "xml-subtree");

        for (Element provinceCustomElement : XmlSupport.findDescendantsByLocalName(medicalServiceOutpatient,
                "ProvinceCustomElement")) {
            InvoiceDocument.ProvinceCustomElement entry = new InvoiceDocument.ProvinceCustomElement();
            entry.serialNumber = XmlSupport.childText(provinceCustomElement, "SerialNumberOfProvinceCustomElement");
            entry.name = XmlSupport.childText(provinceCustomElement, "NameOfProvinceCustomElement");
            entry.content = XmlSupport.childText(provinceCustomElement, "ContentOfProvinceCustomElement");
            if (StringUtils.isNotBlank(entry.name) || StringUtils.isNotBlank(entry.content)) {
                invoiceDocument.specificInfo.medicalServiceOutpatient.provinceCustomElements.add(entry);
            }
        }
        if (!invoiceDocument.specificInfo.medicalServiceOutpatient.provinceCustomElements.isEmpty()) {
            FieldPathAccessor.recordSource(invoiceDocument, "specificInfo.medicalServiceOutpatient.provinceCustomElements",
                    sourceFormat, "xml-subtree", null);
        }

        for (Element otherDetail : XmlSupport.findDescendantsByLocalName(medicalServiceOutpatient,
                "OtherDetailsOfOutpatientClinic")) {
            InvoiceDocument.OutpatientOtherDetail detail = new InvoiceDocument.OutpatientOtherDetail();
            detail.detailSerialNumber = XmlSupport.childText(otherDetail, "DetailSerialNumber");
            detail.other = XmlSupport.childText(otherDetail, "Other");
            detail.costDetails = XmlSupport.childText(otherDetail, "CostDetails");
            detail.miisCode = XmlSupport.childText(otherDetail, "MIISCode");
            if (StringUtils.isNotBlank(detail.detailSerialNumber) || StringUtils.isNotBlank(detail.costDetails)
                    || StringUtils.isNotBlank(detail.other)) {
                invoiceDocument.specificInfo.medicalServiceOutpatient.otherDetails.add(detail);
            }
        }
        if (!invoiceDocument.specificInfo.medicalServiceOutpatient.otherDetails.isEmpty()) {
            FieldPathAccessor.recordSource(invoiceDocument, "specificInfo.medicalServiceOutpatient.otherDetails",
                    sourceFormat, "xml-subtree", null);
        }
    }

    private void parseMedicalServicesInpatient(InvoiceDocument invoiceDocument, Element specificInfo, SourceFormat sourceFormat) {
        Element medicalServicesInpatient = XmlSupport.findFirstElementByLocalName(specificInfo, "MedicalServices-Inpatient");
        if (medicalServicesInpatient == null) {
            return;
        }
        invoiceDocument.specificInfo.medicalServicesInpatient.raw = XmlSupport.toStructuredMap(medicalServicesInpatient);
        FieldPathAccessor.recordSource(invoiceDocument, "specificInfo.medicalServicesInpatient", sourceFormat, "xml-subtree", null);
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServicesInpatient.bizCode",
                XmlSupport.childText(medicalServicesInpatient, "BizCode"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServicesInpatient.caseNumber",
                XmlSupport.childText(medicalServicesInpatient, "CaseNumber"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServicesInpatient.hospitalizationNumber",
                XmlSupport.childText(medicalServicesInpatient, "HospitalizationNumber"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServicesInpatient.departmentName",
                XmlSupport.childText(medicalServicesInpatient, "DepartmentName"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServicesInpatient.inHospitalDate",
                XmlSupport.childText(medicalServicesInpatient, "InHospitalDate"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServicesInpatient.outHospitalDate",
                XmlSupport.childText(medicalServicesInpatient, "OutHospitalDate"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServicesInpatient.prepayAmount",
                XmlSupport.childText(medicalServicesInpatient, "PrepayAmount"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServicesInpatient.rechargeAmount",
                XmlSupport.childText(medicalServicesInpatient, "RechargeAmount"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServicesInpatient.refundAmount",
                XmlSupport.childText(medicalServicesInpatient, "RefundAmount"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServicesInpatient.orgType",
                XmlSupport.childText(medicalServicesInpatient, "OrgType"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServicesInpatient.otherOrgType",
                XmlSupport.childText(medicalServicesInpatient, "OtherOrgType"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServicesInpatient.medicalInsuranceType",
                XmlSupport.childText(medicalServicesInpatient, "MedicalInsuranceType"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServicesInpatient.otherMedicalInsuranceType",
                XmlSupport.childText(medicalServicesInpatient, "OtherMedicalInsuranceType"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServicesInpatient.medicalInsuranceId",
                XmlSupport.childText(medicalServicesInpatient, "MedicalInsuranceID"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServicesInpatient.gender",
                XmlSupport.childText(medicalServicesInpatient, "Gender"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServicesInpatient.fundPayAmount",
                XmlSupport.childText(medicalServicesInpatient, "FundPayAmount"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServicesInpatient.otherPayAmount",
                XmlSupport.childText(medicalServicesInpatient, "OtherPayAmount"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServicesInpatient.accountPayAmount",
                XmlSupport.childText(medicalServicesInpatient, "AccountPayAmount"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServicesInpatient.ownPayAmount",
                XmlSupport.childText(medicalServicesInpatient, "OwnPayAmount"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServicesInpatient.selfpaymentAmount",
                XmlSupport.childText(medicalServicesInpatient, "SelfpaymentAmount"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServicesInpatient.selfpaymentCost",
                XmlSupport.childText(medicalServicesInpatient, "SelfpaymentCost"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServicesInpatient.patientName",
                XmlSupport.childText(medicalServicesInpatient, "PatientName"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServicesInpatient.patientIdType",
                XmlSupport.childText(medicalServicesInpatient, "PatientIDType"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServicesInpatient.patientIdNumber",
                XmlSupport.childText(medicalServicesInpatient, "PatientIDNumber"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServicesInpatient.provinceCustomElementCount",
                XmlSupport.childText(medicalServicesInpatient, "QuantityOfProvinceCustomElement"), sourceFormat,
                "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServicesInpatient.payerParty",
                XmlSupport.childText(medicalServicesInpatient, "PayerParty"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.medicalServicesInpatient.payee",
                XmlSupport.childText(medicalServicesInpatient, "Payee"), sourceFormat, "xml-subtree");

        for (Element provinceCustomElement : XmlSupport.findDescendantsByLocalName(medicalServicesInpatient, "ProvinceCustomElement")) {
            InvoiceDocument.ProvinceCustomElement entry = new InvoiceDocument.ProvinceCustomElement();
            entry.serialNumber = XmlSupport.childText(provinceCustomElement, "SerialNumberOfProvinceCustomElement");
            entry.name = XmlSupport.childText(provinceCustomElement, "NameOfProvinceCustomElement");
            entry.content = XmlSupport.childText(provinceCustomElement, "ContentOfProvinceCustomElement");
            if (StringUtils.isNotBlank(entry.name) || StringUtils.isNotBlank(entry.content)) {
                invoiceDocument.specificInfo.medicalServicesInpatient.provinceCustomElements.add(entry);
            }
        }
        if (!invoiceDocument.specificInfo.medicalServicesInpatient.provinceCustomElements.isEmpty()) {
            FieldPathAccessor.recordSource(invoiceDocument, "specificInfo.medicalServicesInpatient.provinceCustomElements",
                    sourceFormat, "xml-subtree", null);
        }

        for (Element otherDetail : XmlSupport.findDescendantsByLocalName(medicalServicesInpatient, "OtherDetailsOfHospitalization")) {
            InvoiceDocument.HospitalizationOtherDetail detail = new InvoiceDocument.HospitalizationOtherDetail();
            detail.serialNumber = XmlSupport.childText(otherDetail, "DetailSerialNumber");
            detail.remark = XmlSupport.childText(otherDetail, "Remark");
            if (StringUtils.isNotBlank(detail.serialNumber) || StringUtils.isNotBlank(detail.remark)) {
                invoiceDocument.specificInfo.medicalServicesInpatient.otherDetails.add(detail);
            }
        }

        for (Element feeDetail : XmlSupport.findDescendantsByLocalName(medicalServicesInpatient, "FeeDetails")) {
            InvoiceDocument.MedicalFeeDetail detail = new InvoiceDocument.MedicalFeeDetail();
            detail.hospitalizationChargesDetailedSerialNumber = XmlSupport.childText(feeDetail,
                    "HospitalizationChargesDetailedSerialNumber");
            detail.hospitalInvoiceDetailsSerialNumber = XmlSupport.childText(feeDetail,
                    "HospitalInvoiceDetailsSerialNumber");
            detail.costDetails = XmlSupport.childText(feeDetail, "CostDetails");
            detail.meaUnits = XmlSupport.childText(feeDetail, "MeaUnits");
            detail.quantityDisplay = XmlSupport.childText(feeDetail, "Quantity");
            detail.quantityValueDisplay = detail.quantityDisplay;
            detail.quantity = FieldPathAccessor.parseDecimal(detail.quantityValueDisplay);
            detail.amount = FieldPathAccessor.parseDecimal(XmlSupport.childText(feeDetail, "Amount"));
            detail.comTaxAm = FieldPathAccessor.parseDecimal(XmlSupport.childText(feeDetail, "ComTaxAm"));
            detail.taxRateDisplay = XmlSupport.childText(feeDetail, "TaxRate");
            detail.taxRate = parseTaxRate(detail.taxRateDisplay);
            detail.miisCode = XmlSupport.childText(feeDetail, "MIISCode");
            detail.remark = XmlSupport.childText(feeDetail, "Remark");
            if (StringUtils.isNotBlank(detail.costDetails) || detail.amount != null) {
                invoiceDocument.specificInfo.medicalServicesInpatient.feeDetails.add(detail);
            }
        }
        if (!invoiceDocument.specificInfo.medicalServicesInpatient.feeDetails.isEmpty()) {
            FieldPathAccessor.recordSource(invoiceDocument, "specificInfo.medicalServicesInpatient.feeDetails",
                    sourceFormat, "xml-subtree", null);
        }
    }

    private void parseRealEstateLease(InvoiceDocument invoiceDocument, Element specificInfo, SourceFormat sourceFormat) {
        Element realEstateLease = findFirstElementByAliases(specificInfo, "RealEstateLease");
        if (realEstateLease == null) {
            return;
        }
        FieldPathAccessor.recordSource(invoiceDocument, "specificInfo.realEstateLease", sourceFormat, "xml-subtree", null);
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.realEstateLease.realEstateWarrantNumber",
                XmlSupport.childText(realEstateLease, "RealEstateWarrantNumber"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.realEstateLease.realEstateAddress",
                XmlSupport.childText(realEstateLease, "RealEstateAddress"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.realEstateLease.leaseTermBeginsAndEnds",
                XmlSupport.childText(realEstateLease, "TheLeaseTermBeginsAndEnds"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.realEstateLease.crossRegionIdentifier",
                XmlSupport.childText(realEstateLease, "CrossRegionIdentifier"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.realEstateLease.plateNumber",
                XmlSupport.childText(realEstateLease, "PlateNumber"), sourceFormat, "xml-subtree");
    }

    private void parseFreightService(InvoiceDocument invoiceDocument, Element specificInfo, SourceFormat sourceFormat) {
        List<Element> freightServices = findDescendantsByAliases(specificInfo, "FreightService", "FreightTransport");
        for (Element freightService : freightServices) {
            InvoiceDocument.FreightService entry = new InvoiceDocument.FreightService();
            entry.departure = XmlSupport.childText(freightService, "Departure");
            entry.destination = XmlSupport.childText(freightService, "Destination");
            entry.typeOfTransportationMeans = XmlSupport.childText(freightService, "TypeOfTransportationMeans");
            entry.transportationMeansNo = XmlSupport.childText(freightService, "TransportationMeansNo");
            entry.nameOfGoodsTransported = XmlSupport.childText(freightService, "NameOfGoodsTransported");
            if (StringUtils.isNotBlank(entry.departure)
                    || StringUtils.isNotBlank(entry.destination)
                    || StringUtils.isNotBlank(entry.typeOfTransportationMeans)
                    || StringUtils.isNotBlank(entry.transportationMeansNo)
                    || StringUtils.isNotBlank(entry.nameOfGoodsTransported)) {
                invoiceDocument.specificInfo.freightServices.add(entry);
            }
        }
        if (!invoiceDocument.specificInfo.freightServices.isEmpty()) {
            FieldPathAccessor.recordSource(invoiceDocument, "specificInfo.freightServices", sourceFormat, "xml-subtree", null);
        }
    }

    private void parsePassengerTransportation(InvoiceDocument invoiceDocument, Element specificInfo, SourceFormat sourceFormat) {
        List<Element> passengerTransportations = findDescendantsByAliases(specificInfo, "PassengerTransportation", "PassengerTransport");
        for (Element passengerTransportation : passengerTransportations) {
            InvoiceDocument.PassengerTransportation entry = new InvoiceDocument.PassengerTransportation();
            entry.traveler = XmlSupport.childText(passengerTransportation, "Traveler");
            entry.travelDate = XmlSupport.childText(passengerTransportation, "TravelDate");
            entry.departure = XmlSupport.childText(passengerTransportation, "Departure");
            entry.destination = XmlSupport.childText(passengerTransportation, "Destination");
            entry.grade = XmlSupport.childText(passengerTransportation, "Grade");
            entry.vehicleType = XmlSupport.childText(passengerTransportation, "Vehicletype", "VehicleType");
            entry.typeOfPassengerDocument = XmlSupport.childText(passengerTransportation, "TypeOfPassengerDocument");
            entry.validIdNumber = XmlSupport.childText(passengerTransportation, "ValidIDNumber", "ValidIdNumber");
            if (StringUtils.isNotBlank(entry.traveler) || StringUtils.isNotBlank(entry.departure)
                    || StringUtils.isNotBlank(entry.validIdNumber)) {
                invoiceDocument.specificInfo.passengerTransportations.add(entry);
            }
        }
        if (!invoiceDocument.specificInfo.passengerTransportations.isEmpty()) {
            FieldPathAccessor.recordSource(invoiceDocument, "specificInfo.passengerTransportations", sourceFormat, "xml-subtree", null);
        }
    }

    private void parseTaxationOfVehicleAndVesselUseTax(InvoiceDocument invoiceDocument, Element specificInfo, SourceFormat sourceFormat) {
        Element taxation = findFirstElementByAliases(specificInfo, "TaxationOfVehicleAndVesselUseTax", "VehicleAndVesselTaxCollection");
        if (taxation == null) {
            return;
        }
        FieldPathAccessor.recordSource(invoiceDocument, "specificInfo.taxationOfVehicleAndVesselUseTax", sourceFormat,
                "xml-subtree", null);
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.taxationOfVehicleAndVesselUseTax.policyNo",
                XmlSupport.childText(taxation, "PolicyNo"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.taxationOfVehicleAndVesselUseTax.classNo",
                XmlSupport.childText(taxation, "ClassNO"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.taxationOfVehicleAndVesselUseTax.taxPeriod",
                XmlSupport.childText(taxation, "TaxPeriod"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.taxationOfVehicleAndVesselUseTax.amount",
                XmlSupport.childText(taxation, "Amount"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.taxationOfVehicleAndVesselUseTax.lateFeeAmount",
                XmlSupport.childText(taxation, "LateFeeAmount"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.taxationOfVehicleAndVesselUseTax.totalAmount",
                XmlSupport.childText(taxation, "TotalAmount"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.taxationOfVehicleAndVesselUseTax.frameNumber",
                XmlSupport.childText(taxation, "FrameNumber"), sourceFormat, "xml-subtree");
    }

    private void parseTractorAndHarvester(InvoiceDocument invoiceDocument, Element specificInfo, SourceFormat sourceFormat) {
        Element tractorAndHarvester = XmlSupport.findFirstElementByLocalName(specificInfo, "TractorandHarvester");
        if (tractorAndHarvester == null) {
            return;
        }
        FieldPathAccessor.recordSource(invoiceDocument, "specificInfo.tractorAndHarvester", sourceFormat, "xml-subtree",
                null);
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.tractorAndHarvester.engineCode",
                XmlSupport.childText(tractorAndHarvester, "EngineCode"), sourceFormat, "xml-subtree");
        FieldPathAccessor.setValue(invoiceDocument, "specificInfo.tractorAndHarvester.chassisCode",
                XmlSupport.childText(tractorAndHarvester, "ChassisCode"), sourceFormat, "xml-subtree");
    }

    private void normalizePartyAddressAndPhone(InvoiceDocument invoiceDocument, String partyPrefix, String addressValue,
            String phoneValue, SourceFormat sourceFormat) {
        if (StringUtils.isNotBlank(phoneValue) || StringUtils.isBlank(addressValue)) {
            return;
        }
        Matcher matcher = ADDRESS_TEL_PATTERN.matcher(addressValue.trim());
        if (!matcher.matches()) {
            return;
        }
        String address = matcher.group("address").trim();
        String phone = matcher.group("phone").trim();
        if ("seller".equals(partyPrefix)) {
            invoiceDocument.seller.address = address;
            invoiceDocument.seller.phone = phone;
        } else if ("buyer".equals(partyPrefix)) {
            invoiceDocument.buyer.address = address;
            invoiceDocument.buyer.phone = phone;
        } else {
            return;
        }
        FieldPathAccessor.recordSource(invoiceDocument, partyPrefix + ".address", sourceFormat, "split-addr-tel",
                "由地址电话合并字段拆分得到");
        FieldPathAccessor.recordSource(invoiceDocument, partyPrefix + ".phone", sourceFormat, "split-addr-tel",
                "由地址电话合并字段拆分得到");
    }

    private void normalizeRemarkBankInfos(InvoiceDocument invoiceDocument, SourceFormat sourceFormat) {
        invoiceDocument.remarks.bankInfos.clear();
        appendBankInfo(invoiceDocument, "buyer", invoiceDocument.buyer.account, sourceFormat);
        appendBankInfo(invoiceDocument, "seller", invoiceDocument.seller.account, sourceFormat);
        if (!invoiceDocument.remarks.bankInfos.isEmpty()) {
            FieldPathAccessor.recordSource(invoiceDocument, "remarks.bankInfos", sourceFormat, "derived-bank-info",
                    "由购销方金融账户字段拆分得到");
        }
    }

    private void appendBankInfo(InvoiceDocument invoiceDocument, String party, String rawValue, SourceFormat sourceFormat) {
        ParsedBankInfo parsedBankInfo = parseBankInfo(rawValue);
        if (parsedBankInfo == null) {
            return;
        }

        InvoiceDocument.BankInfo bankInfo = new InvoiceDocument.BankInfo();
        bankInfo.party = party;
        bankInfo.bankName = parsedBankInfo.bankName;
        bankInfo.bankAccount = parsedBankInfo.bankAccount;
        invoiceDocument.remarks.bankInfos.add(bankInfo);

        if ("seller".equals(party)) {
            FieldPathAccessor.setValue(invoiceDocument, "seller.bankName", parsedBankInfo.bankName, sourceFormat,
                    "derived-bank-info");
            FieldPathAccessor.setValue(invoiceDocument, "seller.bankAccount", parsedBankInfo.bankAccount, sourceFormat,
                    "derived-bank-info");
        } else if ("buyer".equals(party)) {
            FieldPathAccessor.setValue(invoiceDocument, "buyer.bankName", parsedBankInfo.bankName, sourceFormat,
                    "derived-bank-info");
            FieldPathAccessor.setValue(invoiceDocument, "buyer.bankAccount", parsedBankInfo.bankAccount, sourceFormat,
                    "derived-bank-info");
        }
    }

    private ParsedBankInfo parseBankInfo(String rawValue) {
        if (StringUtils.isBlank(rawValue)) {
            return null;
        }

        String normalized = TextNormalizationSupport.collapseWhitespace(rawValue);
        Matcher labeledMatcher = LABELED_BANK_ACCOUNT_PATTERN.matcher(normalized);
        if (labeledMatcher.matches()) {
            return new ParsedBankInfo(cleanBankName(labeledMatcher.group("bank")), labeledMatcher.group("account"));
        }

        Matcher trailingMatcher = TRAILING_BANK_ACCOUNT_PATTERN.matcher(normalized);
        if (trailingMatcher.matches()) {
            return new ParsedBankInfo(cleanBankName(trailingMatcher.group("bank")), trailingMatcher.group("account"));
        }

        return new ParsedBankInfo(cleanBankName(normalized), null);
    }

    private String cleanBankName(String rawValue) {
        if (rawValue == null) {
            return null;
        }
        return rawValue.trim()
                .replaceFirst("^(?:购方|销方)?开户银行[:：]?", "")
                .replaceFirst("^(?:银行账号|账号)[:：]?", "")
                .trim();
    }

    private record ParsedBankInfo(String bankName, String bankAccount) {
    }

    private void parseGenericSpecificElement(InvoiceDocument invoiceDocument,
            InvoiceDocument.SpecificElementNode target,
            String fieldKey,
            Element element,
            SourceFormat sourceFormat) {
        if (element == null) {
            return;
        }
        target.present = true;
        target.raw = XmlSupport.toStructuredMap(element);
        FieldPathAccessor.recordSource(invoiceDocument, fieldKey, sourceFormat, "xml-subtree", null);
    }

    private void normalizeHeaderInvoiceTypeInfo(InvoiceDocument invoiceDocument, SourceFormat sourceFormat) {
        if (StringUtils.isBlank(invoiceDocument.documentInfo.invoiceTypeName)
                && StringUtils.isNotBlank(invoiceDocument.documentInfo.generalOrSpecialVatName)) {
            FieldPathAccessor.setValue(invoiceDocument, "documentInfo.invoiceTypeName",
                    invoiceDocument.documentInfo.generalOrSpecialVatName, sourceFormat, "derived-header-type");
        }
    }

    private String extractStructuredXmlVersion(Document document) {
        return StringUtils.trimToNull(XmlSupport.findFirstString(document, List.of(
                "/*[local-name()='EInvoice']/*[local-name()='Version']/text()",
                "//*[local-name()='Version' and parent::*[local-name()='EInvoice']]/text()")));
    }

    // XML 侧只补“能被结构化字段直接证明”的二维码字段，禁止反推隐藏值。
    // 民航 / 铁路当前只开放头部票种字段；结构化 XML / OFD embedded-xml 不应把明细或 specificInfo 提升到公开面。
/*    private boolean shouldSuppressStructuredDetailSurface(InvoiceDocument invoiceDocument) {
*/    private void populateQrInfoFromStructuredXml(InvoiceDocument invoiceDocument, SourceFormat sourceFormat) {
        boolean mappedAnyField = false;

        if (StringUtils.isBlank(invoiceDocument.documentInfo.qrInfo.invoiceTypeCode)) {
            String qrInvoiceTypeCode = resolveStructuredQrInvoiceTypeCode(invoiceDocument);
            if (FieldPathAccessor.setValue(invoiceDocument, "documentInfo.qrInfo.invoiceTypeCode",
                    qrInvoiceTypeCode, sourceFormat, "xml-derived")) {
                mappedAnyField = true;
            }
        }
        if (StringUtils.isBlank(invoiceDocument.documentInfo.qrInfo.invoiceNumber)
                && FieldPathAccessor.setValue(invoiceDocument, "documentInfo.qrInfo.invoiceNumber",
                        invoiceDocument.documentInfo.invoiceNumber, sourceFormat, "xml-derived")) {
            mappedAnyField = true;
        }
        if (invoiceDocument.documentInfo.qrInfo.amountIncludingTax == null
                && invoiceDocument.totals.amountIncludingTax != null
                && FieldPathAccessor.setValue(invoiceDocument, "documentInfo.qrInfo.amountIncludingTax",
                        invoiceDocument.totals.amountIncludingTax.toPlainString(), sourceFormat, "xml-derived")) {
            mappedAnyField = true;
        }
        if (StringUtils.isBlank(invoiceDocument.documentInfo.qrInfo.issueDate)
                && FieldPathAccessor.setValue(invoiceDocument, "documentInfo.qrInfo.issueDate",
                        toQrIssueDate(invoiceDocument.documentInfo.issueDate), sourceFormat, "xml-derived")) {
            mappedAnyField = true;
        }
        if (mappedAnyField && StringUtils.isBlank(invoiceDocument.documentInfo.qrInfo.version)) {
            FieldPathAccessor.setValue(invoiceDocument, "documentInfo.qrInfo.version", "01", sourceFormat, "xml-derived");
        }
    }

    private String resolveStructuredQrInvoiceTypeCode(InvoiceDocument invoiceDocument) {
        String vatCode = StringUtils.trimToEmpty(invoiceDocument.documentInfo.generalOrSpecialVatCode);
        if ("01".equals(vatCode)) {
            return "31";
        }
        if ("02".equals(vatCode)) {
            return "32";
        }

        String invoiceTypeCode = StringUtils.trimToEmpty(invoiceDocument.documentInfo.invoiceTypeCode);
        if ("01".equals(invoiceTypeCode)) {
            return "31";
        }
        if ("02".equals(invoiceTypeCode)) {
            return "32";
        }

        String titleOrTypeName = StringUtils.defaultIfBlank(invoiceDocument.documentInfo.title,
                invoiceDocument.documentInfo.invoiceTypeName);
        if (StringUtils.contains(titleOrTypeName, "专用发票")) {
            return "31";
        }
        if (StringUtils.contains(titleOrTypeName, "普通发票")) {
            return "32";
        }
        return null;
    }

    private String toQrIssueDate(String rawIssueDate) {
        if (StringUtils.isBlank(rawIssueDate)) {
            return null;
        }
        String digitsOnly = rawIssueDate.replaceAll("\\D", "");
        if (digitsOnly.length() < 8) {
            return null;
        }
        return digitsOnly.substring(0, 8);
    }

    private void deriveTitleFromInvoiceTypeNameIfBlank(InvoiceDocument invoiceDocument, SourceFormat sourceFormat) {
        if (StringUtils.isBlank(invoiceDocument.documentInfo.title)
                && StringUtils.isNotBlank(invoiceDocument.documentInfo.invoiceTypeName)) {
            invoiceDocument.documentInfo.title = deriveTitleFromInvoiceTypeName(invoiceDocument.documentInfo.invoiceTypeName);
            FieldPathAccessor.recordSource(invoiceDocument, "documentInfo.title", sourceFormat, "derived-title", null);
        }
    }

    private String deriveTitleFromInvoiceTypeName(String invoiceTypeName) {
        String normalized = StringUtils.trimToEmpty(invoiceTypeName);
        if (normalized.startsWith("数字化电子发票（")) {
            return normalized.replaceFirst("^数字化电子发票", "电子发票");
        }
        if (normalized.contains("电子发票（")) {
            return normalized;
        }
        return "电子发票（" + normalized + "）";
    }

    private Element findFirstElementByAliases(Element root, String... aliases) {
        for (String alias : aliases) {
            Element found = XmlSupport.findFirstElementByLocalName(root, alias);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private List<Element> findDescendantsByAliases(Element root, String... aliases) {
        List<Element> result = new java.util.ArrayList<>();
        for (String alias : aliases) {
            result.addAll(XmlSupport.findDescendantsByLocalName(root, alias));
        }
        return result;
    }
}

