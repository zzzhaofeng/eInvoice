package com.zhaofeng.einvoice.core.support;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.commons.lang3.StringUtils;

import com.zhaofeng.einvoice.core.model.InvoiceDocument;
import com.zhaofeng.einvoice.core.model.SourceFormat;

/**
 * 统一字段访问器。
 * 负责把解析器产出的值按 fieldKey 落到 InvoiceDocument，
 * 同时维护 fieldSources、调试视图和通用取值能力，避免各条解析链各自手写赋值逻辑。
 */
public final class FieldPathAccessor {

    private FieldPathAccessor() {
    }

    // 统一写入口：做基础清洗、按 fieldKey 落到模型，并在成功时记录来源。
    public static boolean setValue(InvoiceDocument document, String fieldKey, String rawValue, SourceFormat sourceFormat,
            String strategy) {
        String value = normalize(rawValue);
        if (StringUtils.isBlank(fieldKey) || StringUtils.isBlank(value)) {
            return false;
        }

        switch (fieldKey) {
        case "documentInfo.invoiceNumber":
            document.documentInfo.invoiceNumber = value;
            break;
        case "documentInfo.issueDate":
            document.documentInfo.issueDate = value;
            break;
        case "documentInfo.title":
            document.documentInfo.title = value;
            break;
        case "documentInfo.invoiceTypeCode":
            document.documentInfo.invoiceTypeCode = value;
            break;
        case "documentInfo.invoiceTypeName":
            document.documentInfo.invoiceTypeName = value;
            break;
        case "documentInfo.eInvoiceTypeCode":
            document.documentInfo.eInvoiceTypeCode = value;
            break;
        case "documentInfo.eInvoiceTypeName":
            document.documentInfo.eInvoiceTypeName = value;
            break;
        case "documentInfo.generalOrSpecialVatCode":
            document.documentInfo.generalOrSpecialVatCode = value;
            break;
        case "documentInfo.generalOrSpecialVatName":
            document.documentInfo.generalOrSpecialVatName = value;
            break;
        case "documentInfo.redBlueFlag":
            document.documentInfo.redBlueFlag = value;
            break;
        case "documentInfo.label":
            document.documentInfo.label = value;
            break;
        case "documentInfo.platformNumber":
            document.documentInfo.platformNumber = value;
            break;
        case "documentInfo.qrInfo.rawPayload":
            document.documentInfo.qrInfo.rawPayload = value;
            break;
        case "documentInfo.qrInfo.version":
            document.documentInfo.qrInfo.version = value;
            break;
        case "documentInfo.qrInfo.invoiceTypeCode":
            document.documentInfo.qrInfo.invoiceTypeCode = value;
            break;
        case "documentInfo.qrInfo.invoiceCode":
            document.documentInfo.qrInfo.invoiceCode = value;
            break;
        case "documentInfo.qrInfo.invoiceNumber":
            document.documentInfo.qrInfo.invoiceNumber = value;
            break;
        case "documentInfo.qrInfo.amountIncludingTax":
            document.documentInfo.qrInfo.amountIncludingTax = parseDecimal(value);
            break;
        case "documentInfo.qrInfo.issueDate":
            document.documentInfo.qrInfo.issueDate = value;
            break;
        case "documentInfo.qrInfo.checksum":
            document.documentInfo.qrInfo.checksum = value;
            break;
        case "documentInfo.qrInfo.crc":
            document.documentInfo.qrInfo.crc = value;
            break;
        case "seller.name":
            document.seller.name = value;
            break;
        case "seller.taxId":
            document.seller.taxId = value;
            break;
        case "seller.address":
            document.seller.address = value;
            break;
        case "seller.phone":
            document.seller.phone = value;
            break;
        case "seller.account":
            document.seller.account = value;
            break;
        case "seller.bankName":
            document.seller.bankName = value;
            break;
        case "seller.bankAccount":
            document.seller.bankAccount = value;
            break;
        case "buyer.name":
            document.buyer.name = value;
            break;
        case "buyer.taxId":
            document.buyer.taxId = value;
            break;
        case "buyer.address":
            document.buyer.address = value;
            break;
        case "buyer.phone":
            document.buyer.phone = value;
            break;
        case "buyer.account":
            document.buyer.account = value;
            break;
        case "buyer.bankName":
            document.buyer.bankName = value;
            break;
        case "buyer.bankAccount":
            document.buyer.bankAccount = value;
            break;
        case "buyer.naturalPersonFlag":
            document.buyer.naturalPersonFlag = value;
            break;
        case "totals.amountExcludingTax":
            document.totals.amountExcludingTax = parseDecimal(value);
            break;
        case "totals.taxAmount":
            document.totals.taxAmount = parseDecimal(value);
            break;
        case "totals.amountIncludingTax":
            document.totals.amountIncludingTax = parseDecimal(value);
            break;
        case "totals.amountIncludingTaxUpper":
            document.totals.amountIncludingTaxUpper = value;
            break;
        case "totals.specialTaxRateDescription":
            document.totals.specialTaxRateDescription = value;
            break;
        case "remarks.payee":
            document.remarks.payee = value;
            break;
        case "remarks.reviewer":
            document.remarks.reviewer = value;
            break;
        case "remarks.drawer":
            document.remarks.drawer = value;
            break;
        case "remarks.remark":
            document.remarks.remark = value;
            break;
        case "remarks.paymentChannel":
            document.remarks.paymentChannel = value;
            break;
        case "remarks.transactionNumber":
            document.remarks.transactionNumber = value;
            break;
        case "specificInfo.differentialTaxation.deduction":
            document.specificInfo.differentialTaxation.deduction = parseDecimal(value);
            break;
        case "specificInfo.differentialTaxation.salesIncludingTax":
            document.specificInfo.differentialTaxation.salesIncludingTax = parseDecimal(value);
            break;
        case "specificInfo.redEInvoice.originalInvoiceCode":
            document.specificInfo.redEInvoice.originalInvoiceCode = value;
            break;
        case "specificInfo.redEInvoice.creditNoteNumber":
            document.specificInfo.redEInvoice.creditNoteNumber = value;
            break;
        case "specificInfo.redEInvoice.creditNoteUuid":
            document.specificInfo.redEInvoice.creditNoteUuid = value;
            break;
        case "specificInfo.constructionServices.occurredSite":
            document.specificInfo.constructionServices.occurredSite = value;
            break;
        case "specificInfo.constructionServices.itemName":
            document.specificInfo.constructionServices.itemName = value;
            break;
        case "specificInfo.constructionServices.landValueAddedTaxProjectNumber":
            document.specificInfo.constructionServices.landValueAddedTaxProjectNumber = value;
            break;
        case "specificInfo.constructionServices.crossRegionIdentifier":
            document.specificInfo.constructionServices.crossRegionIdentifier = value;
            break;
        case "specificInfo.realEstateSales.realEstateWarrantNumber":
            document.specificInfo.realEstateSales.realEstateWarrantNumber = value;
            break;
        case "specificInfo.realEstateSales.realEstateAddress":
            document.specificInfo.realEstateSales.realEstateAddress = value;
            break;
        case "specificInfo.realEstateSales.realEstateUnitNumber":
            document.specificInfo.realEstateSales.realEstateUnitNumber = value;
            break;
        case "specificInfo.realEstateSales.actualTransactionAmountIncludingTax":
            document.specificInfo.realEstateSales.actualTransactionAmountIncludingTax = parseDecimal(value);
            break;
        case "specificInfo.realEstateSales.landValueAddedTaxProjectNumber":
            document.specificInfo.realEstateSales.landValueAddedTaxProjectNumber = value;
            break;
        case "specificInfo.realEstateSales.crossRegionIdentifier":
            document.specificInfo.realEstateSales.crossRegionIdentifier = value;
            break;
        case "specificInfo.realEstateSales.approvedTaxPrice":
            document.specificInfo.realEstateSales.approvedTaxPrice = parseDecimal(value);
            break;
        case "specificInfo.tractorAndHarvester.engineCode":
            document.specificInfo.tractorAndHarvester.engineCode = value;
            break;
        case "specificInfo.tractorAndHarvester.chassisCode":
            document.specificInfo.tractorAndHarvester.chassisCode = value;
            break;
        case "specificInfo.realEstateLease.realEstateWarrantNumber":
            document.specificInfo.realEstateLease.realEstateWarrantNumber = value;
            break;
        case "specificInfo.realEstateLease.realEstateAddress":
            document.specificInfo.realEstateLease.realEstateAddress = value;
            break;
        case "specificInfo.realEstateLease.leaseTermBeginsAndEnds":
            document.specificInfo.realEstateLease.leaseTermBeginsAndEnds = value;
            break;
        case "specificInfo.realEstateLease.crossRegionIdentifier":
            document.specificInfo.realEstateLease.crossRegionIdentifier = value;
            break;
        case "specificInfo.realEstateLease.plateNumber":
            document.specificInfo.realEstateLease.plateNumber = value;
            break;
        case "specificInfo.taxationOfVehicleAndVesselUseTax.policyNo":
            document.specificInfo.taxationOfVehicleAndVesselUseTax.policyNo = value;
            break;
        case "specificInfo.taxationOfVehicleAndVesselUseTax.classNo":
            document.specificInfo.taxationOfVehicleAndVesselUseTax.classNo = value;
            break;
        case "specificInfo.taxationOfVehicleAndVesselUseTax.taxPeriod":
            document.specificInfo.taxationOfVehicleAndVesselUseTax.taxPeriod = value;
            break;
        case "specificInfo.taxationOfVehicleAndVesselUseTax.amount":
            document.specificInfo.taxationOfVehicleAndVesselUseTax.amount = parseDecimal(value);
            break;
        case "specificInfo.taxationOfVehicleAndVesselUseTax.lateFeeAmount":
            document.specificInfo.taxationOfVehicleAndVesselUseTax.lateFeeAmount = parseDecimal(value);
            break;
        case "specificInfo.taxationOfVehicleAndVesselUseTax.totalAmount":
            document.specificInfo.taxationOfVehicleAndVesselUseTax.totalAmount = parseDecimal(value);
            break;
        case "specificInfo.taxationOfVehicleAndVesselUseTax.frameNumber":
            document.specificInfo.taxationOfVehicleAndVesselUseTax.frameNumber = value;
            break;
        case "specificInfo.medicalServiceOutpatient.bizCode":
            document.specificInfo.medicalServiceOutpatient.bizCode = value;
            break;
        case "specificInfo.medicalServiceOutpatient.patientNumber":
            document.specificInfo.medicalServiceOutpatient.patientNumber = value;
            break;
        case "specificInfo.medicalServiceOutpatient.medicalDate":
            document.specificInfo.medicalServiceOutpatient.medicalDate = value;
            break;
        case "specificInfo.medicalServiceOutpatient.orgType":
            document.specificInfo.medicalServiceOutpatient.orgType = value;
            break;
        case "specificInfo.medicalServiceOutpatient.otherOrgType":
            document.specificInfo.medicalServiceOutpatient.otherOrgType = value;
            break;
        case "specificInfo.medicalServiceOutpatient.medicalInsuranceType":
            document.specificInfo.medicalServiceOutpatient.medicalInsuranceType = value;
            break;
        case "specificInfo.medicalServiceOutpatient.otherMedicalInsuranceType":
            document.specificInfo.medicalServiceOutpatient.otherMedicalInsuranceType = value;
            break;
        case "specificInfo.medicalServiceOutpatient.medicalInsuranceId":
            document.specificInfo.medicalServiceOutpatient.medicalInsuranceId = value;
            break;
        case "specificInfo.medicalServiceOutpatient.gender":
            document.specificInfo.medicalServiceOutpatient.gender = value;
            break;
        case "specificInfo.medicalServiceOutpatient.fundPayAmount":
            document.specificInfo.medicalServiceOutpatient.fundPayAmount = parseDecimal(value);
            break;
        case "specificInfo.medicalServiceOutpatient.otherPayAmount":
            document.specificInfo.medicalServiceOutpatient.otherPayAmount = parseDecimal(value);
            break;
        case "specificInfo.medicalServiceOutpatient.accountPayAmount":
            document.specificInfo.medicalServiceOutpatient.accountPayAmount = parseDecimal(value);
            break;
        case "specificInfo.medicalServiceOutpatient.ownPayAmount":
            document.specificInfo.medicalServiceOutpatient.ownPayAmount = parseDecimal(value);
            break;
        case "specificInfo.medicalServiceOutpatient.selfpaymentAmount":
            document.specificInfo.medicalServiceOutpatient.selfpaymentAmount = parseDecimal(value);
            break;
        case "specificInfo.medicalServiceOutpatient.selfpaymentCost":
            document.specificInfo.medicalServiceOutpatient.selfpaymentCost = parseDecimal(value);
            break;
        case "specificInfo.medicalServiceOutpatient.patientName":
            document.specificInfo.medicalServiceOutpatient.patientName = value;
            break;
        case "specificInfo.medicalServiceOutpatient.patientIdType":
            document.specificInfo.medicalServiceOutpatient.patientIdType = value;
            break;
        case "specificInfo.medicalServiceOutpatient.patientIdNumber":
            document.specificInfo.medicalServiceOutpatient.patientIdNumber = value;
            break;
        case "specificInfo.medicalServiceOutpatient.provinceCustomElementCount":
            document.specificInfo.medicalServiceOutpatient.provinceCustomElementCount = parseDecimal(value);
            break;
        case "specificInfo.medicalServicesInpatient.bizCode":
            document.specificInfo.medicalServicesInpatient.bizCode = value;
            break;
        case "specificInfo.medicalServicesInpatient.caseNumber":
            document.specificInfo.medicalServicesInpatient.caseNumber = value;
            break;
        case "specificInfo.medicalServicesInpatient.hospitalizationNumber":
            document.specificInfo.medicalServicesInpatient.hospitalizationNumber = value;
            break;
        case "specificInfo.medicalServicesInpatient.departmentName":
            document.specificInfo.medicalServicesInpatient.departmentName = value;
            break;
        case "specificInfo.medicalServicesInpatient.inHospitalDate":
            document.specificInfo.medicalServicesInpatient.inHospitalDate = value;
            break;
        case "specificInfo.medicalServicesInpatient.outHospitalDate":
            document.specificInfo.medicalServicesInpatient.outHospitalDate = value;
            break;
        case "specificInfo.medicalServicesInpatient.prepayAmount":
            document.specificInfo.medicalServicesInpatient.prepayAmount = parseDecimal(value);
            break;
        case "specificInfo.medicalServicesInpatient.rechargeAmount":
            document.specificInfo.medicalServicesInpatient.rechargeAmount = parseDecimal(value);
            break;
        case "specificInfo.medicalServicesInpatient.refundAmount":
            document.specificInfo.medicalServicesInpatient.refundAmount = parseDecimal(value);
            break;
        case "specificInfo.medicalServicesInpatient.orgType":
            document.specificInfo.medicalServicesInpatient.orgType = value;
            break;
        case "specificInfo.medicalServicesInpatient.otherOrgType":
            document.specificInfo.medicalServicesInpatient.otherOrgType = value;
            break;
        case "specificInfo.medicalServicesInpatient.medicalInsuranceType":
            document.specificInfo.medicalServicesInpatient.medicalInsuranceType = value;
            break;
        case "specificInfo.medicalServicesInpatient.otherMedicalInsuranceType":
            document.specificInfo.medicalServicesInpatient.otherMedicalInsuranceType = value;
            break;
        case "specificInfo.medicalServicesInpatient.medicalInsuranceId":
            document.specificInfo.medicalServicesInpatient.medicalInsuranceId = value;
            break;
        case "specificInfo.medicalServicesInpatient.gender":
            document.specificInfo.medicalServicesInpatient.gender = value;
            break;
        case "specificInfo.medicalServicesInpatient.fundPayAmount":
            document.specificInfo.medicalServicesInpatient.fundPayAmount = parseDecimal(value);
            break;
        case "specificInfo.medicalServicesInpatient.otherPayAmount":
            document.specificInfo.medicalServicesInpatient.otherPayAmount = parseDecimal(value);
            break;
        case "specificInfo.medicalServicesInpatient.accountPayAmount":
            document.specificInfo.medicalServicesInpatient.accountPayAmount = parseDecimal(value);
            break;
        case "specificInfo.medicalServicesInpatient.ownPayAmount":
            document.specificInfo.medicalServicesInpatient.ownPayAmount = parseDecimal(value);
            break;
        case "specificInfo.medicalServicesInpatient.selfpaymentAmount":
            document.specificInfo.medicalServicesInpatient.selfpaymentAmount = parseDecimal(value);
            break;
        case "specificInfo.medicalServicesInpatient.selfpaymentCost":
            document.specificInfo.medicalServicesInpatient.selfpaymentCost = parseDecimal(value);
            break;
        case "specificInfo.medicalServicesInpatient.patientName":
            document.specificInfo.medicalServicesInpatient.patientName = value;
            break;
        case "specificInfo.medicalServicesInpatient.patientIdType":
            document.specificInfo.medicalServicesInpatient.patientIdType = value;
            break;
        case "specificInfo.medicalServicesInpatient.patientIdNumber":
            document.specificInfo.medicalServicesInpatient.patientIdNumber = value;
            break;
        case "specificInfo.medicalServicesInpatient.provinceCustomElementCount":
            document.specificInfo.medicalServicesInpatient.provinceCustomElementCount = parseDecimal(value);
            break;
        case "specificInfo.medicalServicesInpatient.payerParty":
            document.specificInfo.medicalServicesInpatient.payerParty = value;
            break;
        case "specificInfo.medicalServicesInpatient.payee":
            document.specificInfo.medicalServicesInpatient.payee = value;
            break;
        case "additionalInfo.remark":
            document.additionalInfo.remark = value;
            break;
        case "taxSupervisionInfo.invoiceNumber":
            document.taxSupervisionInfo.invoiceNumber = value;
            break;
        case "taxSupervisionInfo.issueTime":
            document.taxSupervisionInfo.issueTime = value;
            break;
        case "taxSupervisionInfo.taxBureauCode":
            document.taxSupervisionInfo.taxBureauCode = value;
            break;
        case "taxSupervisionInfo.taxBureauName":
            document.taxSupervisionInfo.taxBureauName = value;
            break;
        default:
            return false;
        }

        recordSource(document, fieldKey, sourceFormat, strategy, null);
        return true;
    }

    // 只记录来源，不改值；适合容器节点、表格根节点或派生字段的“已识别但值由别处承载”场景。
    public static void recordSource(InvoiceDocument document, String fieldKey, SourceFormat sourceFormat, String strategy, String note) {
        InvoiceDocument.FieldSource fieldSource = new InvoiceDocument.FieldSource();
        fieldSource.source = sourceFormat.name();
        fieldSource.strategy = strategy;
        fieldSource.note = note;
        document.parseMetadata.putFieldSource(fieldKey, fieldSource);
    }

    // 统一读入口：优先处理公开主字段和 typed specificInfo，再回退到反射路径解析。
    public static Object getValue(InvoiceDocument document, String fieldKey) {
        switch (fieldKey) {
        case "documentInfo.invoiceNumber":
            return document.documentInfo.invoiceNumber;
        case "documentInfo.issueDate":
            return document.documentInfo.issueDate;
        case "documentInfo.title":
            return document.documentInfo.title;
        case "documentInfo.invoiceTypeCode":
            return document.documentInfo.invoiceTypeCode;
        case "documentInfo.invoiceTypeName":
            return document.documentInfo.invoiceTypeName;
        case "documentInfo.eInvoiceTypeCode":
            return document.documentInfo.eInvoiceTypeCode;
        case "documentInfo.eInvoiceTypeName":
            return document.documentInfo.eInvoiceTypeName;
        case "documentInfo.generalOrSpecialVatCode":
            return document.documentInfo.generalOrSpecialVatCode;
        case "documentInfo.generalOrSpecialVatName":
            return document.documentInfo.generalOrSpecialVatName;
        case "documentInfo.redBlueFlag":
            return document.documentInfo.redBlueFlag;
        case "documentInfo.label":
            return document.documentInfo.label;
        case "documentInfo.platformNumber":
            return document.documentInfo.platformNumber;
        case "documentInfo.qrInfo.rawPayload":
            return document.documentInfo.qrInfo.rawPayload;
        case "documentInfo.qrInfo.version":
            return document.documentInfo.qrInfo.version;
        case "documentInfo.qrInfo.invoiceTypeCode":
            return document.documentInfo.qrInfo.invoiceTypeCode;
        case "documentInfo.qrInfo.invoiceCode":
            return document.documentInfo.qrInfo.invoiceCode;
        case "documentInfo.qrInfo.invoiceNumber":
            return document.documentInfo.qrInfo.invoiceNumber;
        case "documentInfo.qrInfo.amountIncludingTax":
            return document.documentInfo.qrInfo.amountIncludingTax;
        case "documentInfo.qrInfo.issueDate":
            return document.documentInfo.qrInfo.issueDate;
        case "documentInfo.qrInfo.checksum":
            return document.documentInfo.qrInfo.checksum;
        case "documentInfo.qrInfo.crc":
            return document.documentInfo.qrInfo.crc;
        case "seller.name":
            return document.seller.name;
        case "seller.taxId":
            return document.seller.taxId;
        case "seller.address":
            return document.seller.address;
        case "seller.phone":
            return document.seller.phone;
        case "seller.account":
            return document.seller.account;
        case "seller.bankName":
            return document.seller.bankName;
        case "seller.bankAccount":
            return document.seller.bankAccount;
        case "buyer.name":
            return document.buyer.name;
        case "buyer.taxId":
            return document.buyer.taxId;
        case "buyer.address":
            return document.buyer.address;
        case "buyer.phone":
            return document.buyer.phone;
        case "buyer.account":
            return document.buyer.account;
        case "buyer.bankName":
            return document.buyer.bankName;
        case "buyer.bankAccount":
            return document.buyer.bankAccount;
        case "buyer.naturalPersonFlag":
            return document.buyer.naturalPersonFlag;
        case "totals.amountExcludingTax":
            return document.totals.amountExcludingTax;
        case "totals.taxAmount":
            return document.totals.taxAmount;
        case "totals.amountIncludingTax":
            return document.totals.amountIncludingTax;
        case "totals.amountIncludingTaxUpper":
            return document.totals.amountIncludingTaxUpper;
        case "totals.specialTaxRateDescription":
            return document.totals.specialTaxRateDescription;
        case "lineItems":
            return document.lineItems;
        case "remarks.payee":
            return document.remarks.payee;
        case "remarks.reviewer":
            return document.remarks.reviewer;
        case "remarks.drawer":
            return document.remarks.drawer;
        case "remarks.remark":
            return document.remarks.remark;
        case "remarks.paymentChannel":
            return document.remarks.paymentChannel;
        case "remarks.transactionNumber":
            return document.remarks.transactionNumber;
        case "remarks.bankInfos":
            return document.remarks.bankInfos;
        case "specificInfo":
            return document.specificInfo.raw;
        case "specificInfo.agriculturalProductsSales":
            return document.specificInfo.agriculturalProductsSales.raw;
        case "specificInfo.agriculturalProductsPurchase":
            return document.specificInfo.agriculturalProductsPurchase.raw;
        case "specificInfo.photovoltaicPurchase":
            return document.specificInfo.photovoltaicPurchase.raw;
        case "specificInfo.rareEarth":
            return document.specificInfo.rareEarth.raw;
        case "specificInfo.refinedOil":
            return document.specificInfo.refinedOil.raw;
        case "specificInfo.tobacco":
            return document.specificInfo.tobacco.raw;
        case "specificInfo.electronicTobacco":
            return document.specificInfo.electronicTobacco.raw;
        case "specificInfo.constructionServices":
            return buildConstructionServicesMap(document);
        case "specificInfo.realEstateSales":
            return buildRealEstateSalesMap(document);
        case "specificInfo.medicalServiceOutpatient":
            return buildMedicalServiceOutpatientMap(document);
        case "specificInfo.medicalServicesInpatient":
            return buildMedicalServicesInpatientMap(document);
        case "specificInfo.differentialTaxation":
            return buildDifferentialTaxationMap(document);
        case "specificInfo.redEInvoice":
            return buildRedEInvoiceMap(document);
        case "specificInfo.differentialTaxation.deduction":
            return document.specificInfo.differentialTaxation.deduction;
        case "specificInfo.differentialTaxation.salesIncludingTax":
            return document.specificInfo.differentialTaxation.salesIncludingTax;
        case "specificInfo.redEInvoice.originalInvoiceCode":
            return document.specificInfo.redEInvoice.originalInvoiceCode;
        case "specificInfo.redEInvoice.creditNoteNumber":
            return document.specificInfo.redEInvoice.creditNoteNumber;
        case "specificInfo.redEInvoice.creditNoteUuid":
            return document.specificInfo.redEInvoice.creditNoteUuid;
        case "specificInfo.constructionServices.occurredSite":
            return document.specificInfo.constructionServices.occurredSite;
        case "specificInfo.constructionServices.itemName":
            return document.specificInfo.constructionServices.itemName;
        case "specificInfo.constructionServices.landValueAddedTaxProjectNumber":
            return document.specificInfo.constructionServices.landValueAddedTaxProjectNumber;
        case "specificInfo.constructionServices.crossRegionIdentifier":
            return document.specificInfo.constructionServices.crossRegionIdentifier;
        case "specificInfo.constructionServices.details":
            return document.specificInfo.constructionServices.details;
        case "specificInfo.realEstateSales.realEstateWarrantNumber":
            return document.specificInfo.realEstateSales.realEstateWarrantNumber;
        case "specificInfo.realEstateSales.realEstateAddress":
            return document.specificInfo.realEstateSales.realEstateAddress;
        case "specificInfo.realEstateSales.realEstateUnitNumber":
            return document.specificInfo.realEstateSales.realEstateUnitNumber;
        case "specificInfo.realEstateSales.actualTransactionAmountIncludingTax":
            return document.specificInfo.realEstateSales.actualTransactionAmountIncludingTax;
        case "specificInfo.realEstateSales.landValueAddedTaxProjectNumber":
            return document.specificInfo.realEstateSales.landValueAddedTaxProjectNumber;
        case "specificInfo.realEstateSales.crossRegionIdentifier":
            return document.specificInfo.realEstateSales.crossRegionIdentifier;
        case "specificInfo.realEstateSales.approvedTaxPrice":
            return document.specificInfo.realEstateSales.approvedTaxPrice;
        case "specificInfo.tractorAndHarvester.engineCode":
            return document.specificInfo.tractorAndHarvester.engineCode;
        case "specificInfo.tractorAndHarvester.chassisCode":
            return document.specificInfo.tractorAndHarvester.chassisCode;
        case "specificInfo.realEstateLease.realEstateWarrantNumber":
            return document.specificInfo.realEstateLease.realEstateWarrantNumber;
        case "specificInfo.realEstateLease.realEstateAddress":
            return document.specificInfo.realEstateLease.realEstateAddress;
        case "specificInfo.realEstateLease.leaseTermBeginsAndEnds":
            return document.specificInfo.realEstateLease.leaseTermBeginsAndEnds;
        case "specificInfo.realEstateLease.crossRegionIdentifier":
            return document.specificInfo.realEstateLease.crossRegionIdentifier;
        case "specificInfo.realEstateLease.plateNumber":
            return document.specificInfo.realEstateLease.plateNumber;
        case "specificInfo.freightServices":
            return document.specificInfo.freightServices;
        case "specificInfo.passengerTransportations":
            return document.specificInfo.passengerTransportations;
        case "specificInfo.tractorAndHarvester":
            return buildTractorAndHarvesterMap(document);
        case "specificInfo.realEstateLease":
            return buildRealEstateLeaseMap(document);
        case "specificInfo.taxationOfVehicleAndVesselUseTax":
            return buildTaxationOfVehicleAndVesselUseTaxMap(document);
        case "specificInfo.taxationOfVehicleAndVesselUseTax.policyNo":
            return document.specificInfo.taxationOfVehicleAndVesselUseTax.policyNo;
        case "specificInfo.taxationOfVehicleAndVesselUseTax.classNo":
            return document.specificInfo.taxationOfVehicleAndVesselUseTax.classNo;
        case "specificInfo.taxationOfVehicleAndVesselUseTax.taxPeriod":
            return document.specificInfo.taxationOfVehicleAndVesselUseTax.taxPeriod;
        case "specificInfo.taxationOfVehicleAndVesselUseTax.amount":
            return document.specificInfo.taxationOfVehicleAndVesselUseTax.amount;
        case "specificInfo.taxationOfVehicleAndVesselUseTax.lateFeeAmount":
            return document.specificInfo.taxationOfVehicleAndVesselUseTax.lateFeeAmount;
        case "specificInfo.taxationOfVehicleAndVesselUseTax.totalAmount":
            return document.specificInfo.taxationOfVehicleAndVesselUseTax.totalAmount;
        case "specificInfo.taxationOfVehicleAndVesselUseTax.frameNumber":
            return document.specificInfo.taxationOfVehicleAndVesselUseTax.frameNumber;
        case "specificInfo.medicalServiceOutpatient.bizCode":
            return document.specificInfo.medicalServiceOutpatient.bizCode;
        case "specificInfo.medicalServiceOutpatient.patientNumber":
            return document.specificInfo.medicalServiceOutpatient.patientNumber;
        case "specificInfo.medicalServiceOutpatient.medicalDate":
            return document.specificInfo.medicalServiceOutpatient.medicalDate;
        case "specificInfo.medicalServiceOutpatient.orgType":
            return document.specificInfo.medicalServiceOutpatient.orgType;
        case "specificInfo.medicalServiceOutpatient.otherOrgType":
            return document.specificInfo.medicalServiceOutpatient.otherOrgType;
        case "specificInfo.medicalServiceOutpatient.medicalInsuranceType":
            return document.specificInfo.medicalServiceOutpatient.medicalInsuranceType;
        case "specificInfo.medicalServiceOutpatient.otherMedicalInsuranceType":
            return document.specificInfo.medicalServiceOutpatient.otherMedicalInsuranceType;
        case "specificInfo.medicalServiceOutpatient.medicalInsuranceId":
            return document.specificInfo.medicalServiceOutpatient.medicalInsuranceId;
        case "specificInfo.medicalServiceOutpatient.gender":
            return document.specificInfo.medicalServiceOutpatient.gender;
        case "specificInfo.medicalServiceOutpatient.fundPayAmount":
            return document.specificInfo.medicalServiceOutpatient.fundPayAmount;
        case "specificInfo.medicalServiceOutpatient.otherPayAmount":
            return document.specificInfo.medicalServiceOutpatient.otherPayAmount;
        case "specificInfo.medicalServiceOutpatient.accountPayAmount":
            return document.specificInfo.medicalServiceOutpatient.accountPayAmount;
        case "specificInfo.medicalServiceOutpatient.ownPayAmount":
            return document.specificInfo.medicalServiceOutpatient.ownPayAmount;
        case "specificInfo.medicalServiceOutpatient.selfpaymentAmount":
            return document.specificInfo.medicalServiceOutpatient.selfpaymentAmount;
        case "specificInfo.medicalServiceOutpatient.selfpaymentCost":
            return document.specificInfo.medicalServiceOutpatient.selfpaymentCost;
        case "specificInfo.medicalServiceOutpatient.patientName":
            return document.specificInfo.medicalServiceOutpatient.patientName;
        case "specificInfo.medicalServiceOutpatient.patientIdType":
            return document.specificInfo.medicalServiceOutpatient.patientIdType;
        case "specificInfo.medicalServiceOutpatient.patientIdNumber":
            return document.specificInfo.medicalServiceOutpatient.patientIdNumber;
        case "specificInfo.medicalServiceOutpatient.provinceCustomElementCount":
            return document.specificInfo.medicalServiceOutpatient.provinceCustomElementCount;
        case "specificInfo.medicalServiceOutpatient.invoiceDetails":
            return document.specificInfo.medicalServiceOutpatient.invoiceDetails;
        case "specificInfo.medicalServiceOutpatient.provinceCustomElements":
            return document.specificInfo.medicalServiceOutpatient.provinceCustomElements;
        case "specificInfo.medicalServiceOutpatient.otherDetails":
            return document.specificInfo.medicalServiceOutpatient.otherDetails;
        case "specificInfo.medicalServicesInpatient.bizCode":
            return document.specificInfo.medicalServicesInpatient.bizCode;
        case "specificInfo.medicalServicesInpatient.caseNumber":
            return document.specificInfo.medicalServicesInpatient.caseNumber;
        case "specificInfo.medicalServicesInpatient.hospitalizationNumber":
            return document.specificInfo.medicalServicesInpatient.hospitalizationNumber;
        case "specificInfo.medicalServicesInpatient.departmentName":
            return document.specificInfo.medicalServicesInpatient.departmentName;
        case "specificInfo.medicalServicesInpatient.inHospitalDate":
            return document.specificInfo.medicalServicesInpatient.inHospitalDate;
        case "specificInfo.medicalServicesInpatient.outHospitalDate":
            return document.specificInfo.medicalServicesInpatient.outHospitalDate;
        case "specificInfo.medicalServicesInpatient.invoiceDetails":
            return document.specificInfo.medicalServicesInpatient.invoiceDetails;
        case "specificInfo.medicalServicesInpatient.feeDetails":
            return document.specificInfo.medicalServicesInpatient.feeDetails;
        case "specificInfo.medicalServicesInpatient.provinceCustomElements":
            return document.specificInfo.medicalServicesInpatient.provinceCustomElements;
        case "specificInfo.medicalServicesInpatient.prepayAmount":
            return document.specificInfo.medicalServicesInpatient.prepayAmount;
        case "specificInfo.medicalServicesInpatient.rechargeAmount":
            return document.specificInfo.medicalServicesInpatient.rechargeAmount;
        case "specificInfo.medicalServicesInpatient.refundAmount":
            return document.specificInfo.medicalServicesInpatient.refundAmount;
        case "specificInfo.medicalServicesInpatient.orgType":
            return document.specificInfo.medicalServicesInpatient.orgType;
        case "specificInfo.medicalServicesInpatient.otherOrgType":
            return document.specificInfo.medicalServicesInpatient.otherOrgType;
        case "specificInfo.medicalServicesInpatient.medicalInsuranceType":
            return document.specificInfo.medicalServicesInpatient.medicalInsuranceType;
        case "specificInfo.medicalServicesInpatient.otherMedicalInsuranceType":
            return document.specificInfo.medicalServicesInpatient.otherMedicalInsuranceType;
        case "specificInfo.medicalServicesInpatient.medicalInsuranceId":
            return document.specificInfo.medicalServicesInpatient.medicalInsuranceId;
        case "specificInfo.medicalServicesInpatient.gender":
            return document.specificInfo.medicalServicesInpatient.gender;
        case "specificInfo.medicalServicesInpatient.fundPayAmount":
            return document.specificInfo.medicalServicesInpatient.fundPayAmount;
        case "specificInfo.medicalServicesInpatient.otherPayAmount":
            return document.specificInfo.medicalServicesInpatient.otherPayAmount;
        case "specificInfo.medicalServicesInpatient.accountPayAmount":
            return document.specificInfo.medicalServicesInpatient.accountPayAmount;
        case "specificInfo.medicalServicesInpatient.ownPayAmount":
            return document.specificInfo.medicalServicesInpatient.ownPayAmount;
        case "specificInfo.medicalServicesInpatient.selfpaymentAmount":
            return document.specificInfo.medicalServicesInpatient.selfpaymentAmount;
        case "specificInfo.medicalServicesInpatient.selfpaymentCost":
            return document.specificInfo.medicalServicesInpatient.selfpaymentCost;
        case "specificInfo.medicalServicesInpatient.patientName":
            return document.specificInfo.medicalServicesInpatient.patientName;
        case "specificInfo.medicalServicesInpatient.patientIdType":
            return document.specificInfo.medicalServicesInpatient.patientIdType;
        case "specificInfo.medicalServicesInpatient.patientIdNumber":
            return document.specificInfo.medicalServicesInpatient.patientIdNumber;
        case "specificInfo.medicalServicesInpatient.provinceCustomElementCount":
            return document.specificInfo.medicalServicesInpatient.provinceCustomElementCount;
        case "specificInfo.medicalServicesInpatient.payerParty":
            return document.specificInfo.medicalServicesInpatient.payerParty;
        case "specificInfo.medicalServicesInpatient.payee":
            return document.specificInfo.medicalServicesInpatient.payee;
        case "additionalInfo.remark":
            return document.additionalInfo.remark;
        case "additionalInfo.additions":
            return document.additionalInfo.additions;
        case "additionalInfo.transactionRecords":
            return document.additionalInfo.transactionRecords;
        case "taxSupervisionInfo.invoiceNumber":
            return document.taxSupervisionInfo.invoiceNumber;
        case "taxSupervisionInfo.issueTime":
            return document.taxSupervisionInfo.issueTime;
        case "taxSupervisionInfo.taxBureauCode":
            return document.taxSupervisionInfo.taxBureauCode;
        case "taxSupervisionInfo.taxBureauName":
            return document.taxSupervisionInfo.taxBureauName;
        case "taxSupervisionInfo.raw":
            return document.taxSupervisionInfo.raw;
        default:
            return resolveValueByPath(document, fieldKey);
        }
    }

    private static Map<String, Object> buildConstructionServicesMap(InvoiceDocument document) {
        Map<String, Object> values = new LinkedHashMap<>();
        putIfHasValue(values, "occurredSite", document.specificInfo.constructionServices.occurredSite);
        putIfHasValue(values, "itemName", document.specificInfo.constructionServices.itemName);
        putIfHasValue(values, "landValueAddedTaxProjectNumber",
                document.specificInfo.constructionServices.landValueAddedTaxProjectNumber);
        putIfHasValue(values, "crossRegionIdentifier", document.specificInfo.constructionServices.crossRegionIdentifier);
        putIfHasValue(values, "details", document.specificInfo.constructionServices.details);
        return values.isEmpty() ? null : values;
    }

    private static Map<String, Object> buildRealEstateSalesMap(InvoiceDocument document) {
        Map<String, Object> values = new LinkedHashMap<>();
        putIfHasValue(values, "realEstateWarrantNumber", document.specificInfo.realEstateSales.realEstateWarrantNumber);
        putIfHasValue(values, "realEstateAddress", document.specificInfo.realEstateSales.realEstateAddress);
        putIfHasValue(values, "realEstateUnitNumber", document.specificInfo.realEstateSales.realEstateUnitNumber);
        putIfHasValue(values, "actualTransactionAmountIncludingTax",
                document.specificInfo.realEstateSales.actualTransactionAmountIncludingTax);
        putIfHasValue(values, "landValueAddedTaxProjectNumber",
                document.specificInfo.realEstateSales.landValueAddedTaxProjectNumber);
        putIfHasValue(values, "crossRegionIdentifier", document.specificInfo.realEstateSales.crossRegionIdentifier);
        putIfHasValue(values, "approvedTaxPrice", document.specificInfo.realEstateSales.approvedTaxPrice);
        return values.isEmpty() ? null : values;
    }

    private static Map<String, Object> buildMedicalServiceOutpatientMap(InvoiceDocument document) {
        if (!document.specificInfo.medicalServiceOutpatient.raw.isEmpty()) {
            return document.specificInfo.medicalServiceOutpatient.raw;
        }
        Map<String, Object> values = new LinkedHashMap<>();
        putIfHasValue(values, "bizCode", document.specificInfo.medicalServiceOutpatient.bizCode);
        putIfHasValue(values, "patientNumber", document.specificInfo.medicalServiceOutpatient.patientNumber);
        putIfHasValue(values, "medicalDate", document.specificInfo.medicalServiceOutpatient.medicalDate);
        putIfHasValue(values, "orgType", document.specificInfo.medicalServiceOutpatient.orgType);
        putIfHasValue(values, "otherOrgType", document.specificInfo.medicalServiceOutpatient.otherOrgType);
        putIfHasValue(values, "medicalInsuranceType", document.specificInfo.medicalServiceOutpatient.medicalInsuranceType);
        putIfHasValue(values, "otherMedicalInsuranceType",
                document.specificInfo.medicalServiceOutpatient.otherMedicalInsuranceType);
        putIfHasValue(values, "medicalInsuranceId", document.specificInfo.medicalServiceOutpatient.medicalInsuranceId);
        putIfHasValue(values, "gender", document.specificInfo.medicalServiceOutpatient.gender);
        putIfHasValue(values, "fundPayAmount", document.specificInfo.medicalServiceOutpatient.fundPayAmount);
        putIfHasValue(values, "otherPayAmount", document.specificInfo.medicalServiceOutpatient.otherPayAmount);
        putIfHasValue(values, "accountPayAmount", document.specificInfo.medicalServiceOutpatient.accountPayAmount);
        putIfHasValue(values, "ownPayAmount", document.specificInfo.medicalServiceOutpatient.ownPayAmount);
        putIfHasValue(values, "selfpaymentAmount", document.specificInfo.medicalServiceOutpatient.selfpaymentAmount);
        putIfHasValue(values, "selfpaymentCost", document.specificInfo.medicalServiceOutpatient.selfpaymentCost);
        putIfHasValue(values, "patientName", document.specificInfo.medicalServiceOutpatient.patientName);
        putIfHasValue(values, "patientIdType", document.specificInfo.medicalServiceOutpatient.patientIdType);
        putIfHasValue(values, "patientIdNumber", document.specificInfo.medicalServiceOutpatient.patientIdNumber);
        putIfHasValue(values, "provinceCustomElementCount",
                document.specificInfo.medicalServiceOutpatient.provinceCustomElementCount);
        putIfHasValue(values, "invoiceDetails", document.specificInfo.medicalServiceOutpatient.invoiceDetails);
        putIfHasValue(values, "provinceCustomElements", document.specificInfo.medicalServiceOutpatient.provinceCustomElements);
        putIfHasValue(values, "otherDetails", document.specificInfo.medicalServiceOutpatient.otherDetails);
        return values.isEmpty() ? null : values;
    }

    private static Map<String, Object> buildMedicalServicesInpatientMap(InvoiceDocument document) {
        if (!document.specificInfo.medicalServicesInpatient.raw.isEmpty()) {
            return document.specificInfo.medicalServicesInpatient.raw;
        }
        Map<String, Object> values = new LinkedHashMap<>();
        putIfHasValue(values, "bizCode", document.specificInfo.medicalServicesInpatient.bizCode);
        putIfHasValue(values, "caseNumber", document.specificInfo.medicalServicesInpatient.caseNumber);
        putIfHasValue(values, "hospitalizationNumber", document.specificInfo.medicalServicesInpatient.hospitalizationNumber);
        putIfHasValue(values, "departmentName", document.specificInfo.medicalServicesInpatient.departmentName);
        putIfHasValue(values, "inHospitalDate", document.specificInfo.medicalServicesInpatient.inHospitalDate);
        putIfHasValue(values, "outHospitalDate", document.specificInfo.medicalServicesInpatient.outHospitalDate);
        putIfHasValue(values, "prepayAmount", document.specificInfo.medicalServicesInpatient.prepayAmount);
        putIfHasValue(values, "rechargeAmount", document.specificInfo.medicalServicesInpatient.rechargeAmount);
        putIfHasValue(values, "refundAmount", document.specificInfo.medicalServicesInpatient.refundAmount);
        putIfHasValue(values, "orgType", document.specificInfo.medicalServicesInpatient.orgType);
        putIfHasValue(values, "otherOrgType", document.specificInfo.medicalServicesInpatient.otherOrgType);
        putIfHasValue(values, "medicalInsuranceType", document.specificInfo.medicalServicesInpatient.medicalInsuranceType);
        putIfHasValue(values, "otherMedicalInsuranceType",
                document.specificInfo.medicalServicesInpatient.otherMedicalInsuranceType);
        putIfHasValue(values, "medicalInsuranceId", document.specificInfo.medicalServicesInpatient.medicalInsuranceId);
        putIfHasValue(values, "gender", document.specificInfo.medicalServicesInpatient.gender);
        putIfHasValue(values, "fundPayAmount", document.specificInfo.medicalServicesInpatient.fundPayAmount);
        putIfHasValue(values, "otherPayAmount", document.specificInfo.medicalServicesInpatient.otherPayAmount);
        putIfHasValue(values, "accountPayAmount", document.specificInfo.medicalServicesInpatient.accountPayAmount);
        putIfHasValue(values, "ownPayAmount", document.specificInfo.medicalServicesInpatient.ownPayAmount);
        putIfHasValue(values, "selfpaymentAmount", document.specificInfo.medicalServicesInpatient.selfpaymentAmount);
        putIfHasValue(values, "selfpaymentCost", document.specificInfo.medicalServicesInpatient.selfpaymentCost);
        putIfHasValue(values, "patientName", document.specificInfo.medicalServicesInpatient.patientName);
        putIfHasValue(values, "patientIdType", document.specificInfo.medicalServicesInpatient.patientIdType);
        putIfHasValue(values, "patientIdNumber", document.specificInfo.medicalServicesInpatient.patientIdNumber);
        putIfHasValue(values, "provinceCustomElementCount",
                document.specificInfo.medicalServicesInpatient.provinceCustomElementCount);
        putIfHasValue(values, "payerParty", document.specificInfo.medicalServicesInpatient.payerParty);
        putIfHasValue(values, "payee", document.specificInfo.medicalServicesInpatient.payee);
        putIfHasValue(values, "invoiceDetails", document.specificInfo.medicalServicesInpatient.invoiceDetails);
        putIfHasValue(values, "provinceCustomElements", document.specificInfo.medicalServicesInpatient.provinceCustomElements);
        putIfHasValue(values, "otherDetails", document.specificInfo.medicalServicesInpatient.otherDetails);
        putIfHasValue(values, "feeDetails", document.specificInfo.medicalServicesInpatient.feeDetails);
        return values.isEmpty() ? null : values;
    }

    private static Map<String, Object> buildDifferentialTaxationMap(InvoiceDocument document) {
        Map<String, Object> values = new LinkedHashMap<>();
        putIfHasValue(values, "deduction", document.specificInfo.differentialTaxation.deduction);
        putIfHasValue(values, "salesIncludingTax", document.specificInfo.differentialTaxation.salesIncludingTax);
        return values.isEmpty() ? null : values;
    }

    private static Map<String, Object> buildRedEInvoiceMap(InvoiceDocument document) {
        Map<String, Object> values = new LinkedHashMap<>();
        putIfHasValue(values, "originalInvoiceCode", document.specificInfo.redEInvoice.originalInvoiceCode);
        putIfHasValue(values, "creditNoteNumber", document.specificInfo.redEInvoice.creditNoteNumber);
        putIfHasValue(values, "creditNoteUuid", document.specificInfo.redEInvoice.creditNoteUuid);
        return values.isEmpty() ? null : values;
    }

    private static Map<String, Object> buildTractorAndHarvesterMap(InvoiceDocument document) {
        Map<String, Object> values = new LinkedHashMap<>();
        putIfHasValue(values, "engineCode", document.specificInfo.tractorAndHarvester.engineCode);
        putIfHasValue(values, "chassisCode", document.specificInfo.tractorAndHarvester.chassisCode);
        return values.isEmpty() ? null : values;
    }

    private static Map<String, Object> buildRealEstateLeaseMap(InvoiceDocument document) {
        Map<String, Object> values = new LinkedHashMap<>();
        putIfHasValue(values, "realEstateWarrantNumber", document.specificInfo.realEstateLease.realEstateWarrantNumber);
        putIfHasValue(values, "realEstateAddress", document.specificInfo.realEstateLease.realEstateAddress);
        putIfHasValue(values, "leaseTermBeginsAndEnds", document.specificInfo.realEstateLease.leaseTermBeginsAndEnds);
        putIfHasValue(values, "crossRegionIdentifier", document.specificInfo.realEstateLease.crossRegionIdentifier);
        putIfHasValue(values, "plateNumber", document.specificInfo.realEstateLease.plateNumber);
        return values.isEmpty() ? null : values;
    }

    private static Map<String, Object> buildTaxationOfVehicleAndVesselUseTaxMap(InvoiceDocument document) {
        Map<String, Object> values = new LinkedHashMap<>();
        putIfHasValue(values, "policyNo", document.specificInfo.taxationOfVehicleAndVesselUseTax.policyNo);
        putIfHasValue(values, "classNo", document.specificInfo.taxationOfVehicleAndVesselUseTax.classNo);
        putIfHasValue(values, "taxPeriod", document.specificInfo.taxationOfVehicleAndVesselUseTax.taxPeriod);
        putIfHasValue(values, "amount", document.specificInfo.taxationOfVehicleAndVesselUseTax.amount);
        putIfHasValue(values, "lateFeeAmount", document.specificInfo.taxationOfVehicleAndVesselUseTax.lateFeeAmount);
        putIfHasValue(values, "totalAmount", document.specificInfo.taxationOfVehicleAndVesselUseTax.totalAmount);
        putIfHasValue(values, "frameNumber", document.specificInfo.taxationOfVehicleAndVesselUseTax.frameNumber);
        return values.isEmpty() ? null : values;
    }

    private static void putIfHasValue(Map<String, Object> target, String key, Object value) {
        if (hasValue(value)) {
            target.put(key, value);
        }
    }

    // 反射回退链只用于通用读取，不参与公开契约设计，主要服务规则、报表和调试。
    private static Object resolveValueByPath(Object current, String fieldKey) {
        if (current == null || StringUtils.isBlank(fieldKey)) {
            return null;
        }
        Object resolved = resolveValueBySegments(current, fieldKey.split("\\."), 0);
        return isSupportedResolvedValue(resolved) ? resolved : null;
    }

    private static Object resolveValueBySegments(Object current, String[] segments, int index) {
        if (current == null) {
            return null;
        }
        if (index >= segments.length) {
            return current;
        }
        if (current instanceof Collection<?> collection) {
            List<Object> values = new ArrayList<>();
            for (Object item : collection) {
                appendResolvedValue(values, resolveValueBySegments(item, segments, index));
            }
            return values.isEmpty() ? null : values;
        }
        if (current instanceof Map<?, ?> map) {
            return resolveValueBySegments(map.get(segments[index]), segments, index + 1);
        }

        Field field;
        try {
            field = current.getClass().getField(segments[index]);
        } catch (NoSuchFieldException ex) {
            return null;
        }

        try {
            return resolveValueBySegments(field.get(current), segments, index + 1);
        } catch (IllegalAccessException ex) {
            return null;
        }
    }

    private static void appendResolvedValue(List<Object> values, Object value) {
        if (!hasValue(value)) {
            return;
        }
        if (value instanceof Collection<?> collection) {
            for (Object item : collection) {
                appendResolvedValue(values, item);
            }
            return;
        }
        values.add(value);
    }

    private static boolean isSupportedResolvedValue(Object value) {
        return value == null
                || value instanceof String
                || value instanceof Number
                || value instanceof Boolean
                || value instanceof Enum<?>
                || value instanceof Collection<?>
                || value instanceof Map<?, ?>;
    }

    // “有值”判定统一收口在这里，避免不同模块对空串、空集合和空 map 的理解不一致。
    public static boolean hasValue(Object value) {
        if (value == null) {
            return false;
        }
        if (value instanceof String stringValue) {
            return StringUtils.isNotBlank(stringValue);
        }
        if (value instanceof Collection<?> collectionValue) {
            return !collectionValue.isEmpty();
        }
        if (value instanceof Map<?, ?> mapValue) {
            return !mapValue.isEmpty();
        }
        return true;
    }

    // 宽松金额解析器：先清掉常见货币符号和噪声字符，再尝试转 BigDecimal。
    public static BigDecimal parseDecimal(String rawValue) {
        if (StringUtils.isBlank(rawValue)) {
            return null;
        }
        String normalized = rawValue.replace("¥", "").replace(",", "").trim();
        normalized = normalized.replaceAll("[^0-9.\\-]", "");
        if (StringUtils.isBlank(normalized) || "-".equals(normalized) || ".".equals(normalized)) {
            return null;
        }
        try {
            return new BigDecimal(normalized);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String normalize(String rawValue) {
        return rawValue == null ? null : rawValue.replace('\u00A0', ' ').trim();
    }
}

