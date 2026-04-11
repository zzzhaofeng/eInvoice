package com.zhaofeng.einvoice.app.dto;

import java.math.BigDecimal;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.zhaofeng.einvoice.core.model.InvoiceDocument;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 面向外部业务方的票面视图。
 * 这里刻意只保留票面和业务相关字段，不把 parseMetadata、完整性、
 * 规则执行结果等内部实现细节默认暴露出去。
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public class PublicInvoiceView {

    // 对外视图裁剪会递归扫描很多 DTO，这里缓存 public 字段列表，避免每次都走反射元数据解析。
    private static final Map<Class<?>, Field[]> VISIBLE_FIELDS = new ConcurrentHashMap<>();

    @Schema(description = "公开票面校验令牌。若直接把 /parse 返回的 invoice 回传给 /validate，请原样保留此字段。")
    public String validationToken;
    public PublicDocumentInfo documentInfo;
    public InvoiceDocument.PartyInfo seller;
    public InvoiceDocument.PartyInfo buyer;
    public InvoiceDocument.TotalsInfo totals;
    public List<InvoiceDocument.LineItem> lineItems = new ArrayList<>();
    public InvoiceDocument.RemarksInfo remarks;
    public PublicSpecificInformation specificInfo;
    public InvoiceDocument.AdditionalInformation additionalInfo;
    public InvoiceDocument.TaxSupervisionInfo taxSupervisionInfo;

    public static PublicInvoiceView from(InvoiceDocument document) {
        PublicInvoiceView view = new PublicInvoiceView();
        PublicDocumentInfo documentInfo = PublicDocumentInfo.from(document.documentInfo);
        view.documentInfo = hasVisibleValue(documentInfo) ? documentInfo : null;
        view.seller = hasVisibleValue(document.seller) ? document.seller : null;
        view.buyer = hasVisibleValue(document.buyer) ? document.buyer : null;
        view.totals = hasVisibleValue(document.totals) ? document.totals : null;
        view.lineItems = document.lineItems == null ? new ArrayList<>() : document.lineItems;
        view.remarks = hasVisibleValue(document.remarks) ? document.remarks : null;
        view.specificInfo = sanitizeSpecificInfo(document.specificInfo);
        view.additionalInfo = hasVisibleValue(document.additionalInfo) ? document.additionalInfo : null;
        view.taxSupervisionInfo = hasVisibleValue(document.taxSupervisionInfo) ? document.taxSupervisionInfo : null;
        return view;
    }

    /**
     * 票面头部公共信息。
     * 这里不暴露来源格式、二维码原始串等非票面输出，只保留可直接给业务方使用的票面字段。
     */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class PublicDocumentInfo {
        public String invoiceNumber;
        public String issueDate;
        public String title;
        public String invoiceTypeCode;
        public String invoiceTypeName;
        public String eInvoiceTypeCode;
        public String eInvoiceTypeName;
        public String generalOrSpecialVatCode;
        public String generalOrSpecialVatName;
        public String redBlueFlag;
        public String label;
        public String platformNumber;
        public PublicQrInfo qrInfo;

        public static PublicDocumentInfo from(InvoiceDocument.DocumentInfo source) {
            PublicDocumentInfo target = new PublicDocumentInfo();
            if (source == null) {
                return target;
            }
            target.invoiceNumber = source.invoiceNumber;
            target.issueDate = source.issueDate;
            target.title = source.title;
            target.invoiceTypeCode = source.invoiceTypeCode;
            target.invoiceTypeName = source.invoiceTypeName;
            target.eInvoiceTypeCode = source.eInvoiceTypeCode;
            target.eInvoiceTypeName = source.eInvoiceTypeName;
            target.generalOrSpecialVatCode = source.generalOrSpecialVatCode;
            target.generalOrSpecialVatName = source.generalOrSpecialVatName;
            target.redBlueFlag = source.redBlueFlag;
            target.label = source.label;
            target.platformNumber = source.platformNumber;
            target.qrInfo = PublicQrInfo.from(source.qrInfo);
            if (!hasVisibleValue(target.qrInfo)) {
                target.qrInfo = null;
            }
            return target;
        }
    }

    /**
     * 对外二维码视图。
     * 仅暴露结构化字段，不暴露 rawPayload / checksum 这类内部调试或中间态字段。
     */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class PublicQrInfo {
        public String version;
        public String invoiceTypeCode;
        public String invoiceCode;
        public String invoiceNumber;
        public BigDecimal amountIncludingTax;
        public String issueDate;
        public String crc;

        public static PublicQrInfo from(InvoiceDocument.QrInfo source) {
            PublicQrInfo target = new PublicQrInfo();
            if (source == null) {
                return target;
            }
            target.version = source.version;
            target.invoiceTypeCode = source.invoiceTypeCode;
            target.invoiceCode = source.invoiceCode;
            target.invoiceNumber = source.invoiceNumber;
            target.amountIncludingTax = source.amountIncludingTax;
            target.issueDate = source.issueDate;
            target.crc = source.crc;
            return target;
        }
    }

    /**
     * 对外特定要素视图。
     * 这里用独立 public DTO 做白名单映射，避免内部 model 新增字段后直接穿透到默认对外响应。
     * 容器级门禁节点不再透传内部 present/raw 调试位，只保留已经公开承诺的 typed 字段。
     */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class PublicSpecificInformation {
        public PublicDifferentialTaxation differentialTaxation;
        public PublicRedEInvoice redEInvoice;
        public PublicConstructionServices constructionServices;
        public PublicRealEstateSales realEstateSales;
        public PublicMedicalServicesInpatient medicalServicesInpatient;
        public PublicMedicalServiceOutpatient medicalServiceOutpatient;
        public PublicTractorAndHarvester tractorAndHarvester;
        public PublicRealEstateLease realEstateLease;
        public List<PublicFreightService> freightServices = new ArrayList<>();
        public List<PublicPassengerTransportation> passengerTransportations = new ArrayList<>();
        public PublicTaxationOfVehicleAndVesselUseTax taxationOfVehicleAndVesselUseTax;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class PublicDifferentialTaxation {
        public String typeCode;
        public BigDecimal deduction;
        public BigDecimal salesIncludingTax;

        public static PublicDifferentialTaxation from(InvoiceDocument.DifferentialTaxation source) {
            PublicDifferentialTaxation target = new PublicDifferentialTaxation();
            if (source == null) {
                return target;
            }
            target.typeCode = source.typeCode;
            target.deduction = source.deduction;
            target.salesIncludingTax = source.salesIncludingTax;
            return target;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class PublicRedEInvoice {
        public String originalInvoiceCode;
        public String creditNoteNumber;

        public static PublicRedEInvoice from(InvoiceDocument.RedEInvoice source) {
            PublicRedEInvoice target = new PublicRedEInvoice();
            if (source == null) {
                return target;
            }
            target.originalInvoiceCode = source.originalInvoiceCode;
            target.creditNoteNumber = source.creditNoteNumber;
            return target;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class PublicConstructionServices {
        public String occurredSite;
        public String itemName;
        public String landValueAddedTaxProjectNumber;
        public String crossRegionIdentifier;
        public List<PublicConstructionServiceDetail> details = new ArrayList<>();

        public static PublicConstructionServices from(InvoiceDocument.ConstructionServices source) {
            PublicConstructionServices target = new PublicConstructionServices();
            if (source == null) {
                return target;
            }
            target.occurredSite = source.occurredSite;
            target.itemName = source.itemName;
            target.landValueAddedTaxProjectNumber = source.landValueAddedTaxProjectNumber;
            target.crossRegionIdentifier = source.crossRegionIdentifier;
            target.details = mapVisibleList(source.details, PublicConstructionServiceDetail::from);
            return target;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class PublicConstructionServiceDetail {
        public String name;
        public String occurredSite;
        public String itemName;
        public BigDecimal amount;
        public BigDecimal taxRate;
        public String taxRateDisplay;
        public BigDecimal taxAmount;

        public static PublicConstructionServiceDetail from(InvoiceDocument.ConstructionServiceDetail source) {
            PublicConstructionServiceDetail target = new PublicConstructionServiceDetail();
            if (source == null) {
                return target;
            }
            target.name = source.name;
            target.occurredSite = source.occurredSite;
            target.itemName = source.itemName;
            target.amount = source.amount;
            target.taxRate = source.taxRate;
            target.taxRateDisplay = source.taxRateDisplay;
            target.taxAmount = source.taxAmount;
            return target;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class PublicRealEstateSales {
        public String realEstateWarrantNumber;
        public String realEstateAddress;
        public String realEstateUnitNumber;
        public BigDecimal actualTransactionAmountIncludingTax;
        public String landValueAddedTaxProjectNumber;
        public String crossRegionIdentifier;
        public BigDecimal approvedTaxPrice;

        public static PublicRealEstateSales from(InvoiceDocument.RealEstateSales source) {
            PublicRealEstateSales target = new PublicRealEstateSales();
            if (source == null) {
                return target;
            }
            target.realEstateWarrantNumber = source.realEstateWarrantNumber;
            target.realEstateAddress = source.realEstateAddress;
            target.realEstateUnitNumber = source.realEstateUnitNumber;
            target.actualTransactionAmountIncludingTax = source.actualTransactionAmountIncludingTax;
            target.landValueAddedTaxProjectNumber = source.landValueAddedTaxProjectNumber;
            target.crossRegionIdentifier = source.crossRegionIdentifier;
            target.approvedTaxPrice = source.approvedTaxPrice;
            return target;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class PublicTractorAndHarvester {
        public String engineCode;
        public String chassisCode;

        public static PublicTractorAndHarvester from(InvoiceDocument.TractorAndHarvester source) {
            PublicTractorAndHarvester target = new PublicTractorAndHarvester();
            if (source == null) {
                return target;
            }
            target.engineCode = source.engineCode;
            target.chassisCode = source.chassisCode;
            return target;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class PublicRealEstateLease {
        public String realEstateWarrantNumber;
        public String realEstateAddress;
        public String leaseTermBeginsAndEnds;
        public String crossRegionIdentifier;
        public String plateNumber;

        public static PublicRealEstateLease from(InvoiceDocument.RealEstateLease source) {
            PublicRealEstateLease target = new PublicRealEstateLease();
            if (source == null) {
                return target;
            }
            target.realEstateWarrantNumber = source.realEstateWarrantNumber;
            target.realEstateAddress = source.realEstateAddress;
            target.leaseTermBeginsAndEnds = source.leaseTermBeginsAndEnds;
            target.crossRegionIdentifier = source.crossRegionIdentifier;
            target.plateNumber = source.plateNumber;
            return target;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class PublicFreightService {
        public String departure;
        public String destination;
        public String typeOfTransportationMeans;
        public String transportationMeansNo;
        public String nameOfGoodsTransported;

        public static PublicFreightService from(InvoiceDocument.FreightService source) {
            PublicFreightService target = new PublicFreightService();
            if (source == null) {
                return target;
            }
            target.departure = source.departure;
            target.destination = source.destination;
            target.typeOfTransportationMeans = source.typeOfTransportationMeans;
            target.transportationMeansNo = source.transportationMeansNo;
            target.nameOfGoodsTransported = source.nameOfGoodsTransported;
            return target;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class PublicPassengerTransportation {
        public String traveler;
        public String travelDate;
        public String departure;
        public String destination;
        public String grade;
        public String vehicleType;
        public String typeOfPassengerDocument;
        public String validIdNumber;

        public static PublicPassengerTransportation from(InvoiceDocument.PassengerTransportation source) {
            PublicPassengerTransportation target = new PublicPassengerTransportation();
            if (source == null) {
                return target;
            }
            target.traveler = source.traveler;
            target.travelDate = source.travelDate;
            target.departure = source.departure;
            target.destination = source.destination;
            target.grade = source.grade;
            target.vehicleType = source.vehicleType;
            target.typeOfPassengerDocument = source.typeOfPassengerDocument;
            target.validIdNumber = source.validIdNumber;
            return target;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class PublicTaxationOfVehicleAndVesselUseTax {
        public String policyNo;
        public String classNo;
        public String taxPeriod;
        public BigDecimal amount;
        public BigDecimal lateFeeAmount;
        public BigDecimal totalAmount;
        public String frameNumber;

        public static PublicTaxationOfVehicleAndVesselUseTax from(InvoiceDocument.TaxationOfVehicleAndVesselUseTax source) {
            PublicTaxationOfVehicleAndVesselUseTax target = new PublicTaxationOfVehicleAndVesselUseTax();
            if (source == null) {
                return target;
            }
            target.policyNo = source.policyNo;
            target.classNo = source.classNo;
            target.taxPeriod = source.taxPeriod;
            target.amount = source.amount;
            target.lateFeeAmount = source.lateFeeAmount;
            target.totalAmount = source.totalAmount;
            target.frameNumber = source.frameNumber;
            return target;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class PublicMedicalServicesInpatient {
        public String bizCode;
        public String caseNumber;
        public String hospitalizationNumber;
        public String departmentName;
        public String inHospitalDate;
        public String outHospitalDate;
        public BigDecimal prepayAmount;
        public BigDecimal rechargeAmount;
        public BigDecimal refundAmount;
        public String orgType;
        public String otherOrgType;
        public String medicalInsuranceType;
        public String otherMedicalInsuranceType;
        public String medicalInsuranceId;
        public String gender;
        public BigDecimal fundPayAmount;
        public BigDecimal otherPayAmount;
        public BigDecimal accountPayAmount;
        public BigDecimal ownPayAmount;
        public BigDecimal selfpaymentAmount;
        public BigDecimal selfpaymentCost;
        public String patientName;
        public String patientIdType;
        public String patientIdNumber;
        public BigDecimal provinceCustomElementCount;
        public String payerParty;
        public String payee;
        public List<PublicInpatientInvoiceDetail> invoiceDetails = new ArrayList<>();
        public List<PublicProvinceCustomElement> provinceCustomElements = new ArrayList<>();
        public List<PublicHospitalizationOtherDetail> otherDetails = new ArrayList<>();
        public List<PublicMedicalFeeDetail> feeDetails = new ArrayList<>();

        public static PublicMedicalServicesInpatient from(InvoiceDocument.MedicalServicesInpatient source) {
            PublicMedicalServicesInpatient target = new PublicMedicalServicesInpatient();
            if (source == null) {
                return target;
            }
            target.bizCode = source.bizCode;
            target.caseNumber = source.caseNumber;
            target.hospitalizationNumber = source.hospitalizationNumber;
            target.departmentName = source.departmentName;
            target.inHospitalDate = source.inHospitalDate;
            target.outHospitalDate = source.outHospitalDate;
            target.prepayAmount = source.prepayAmount;
            target.rechargeAmount = source.rechargeAmount;
            target.refundAmount = source.refundAmount;
            target.orgType = source.orgType;
            target.otherOrgType = source.otherOrgType;
            target.medicalInsuranceType = source.medicalInsuranceType;
            target.otherMedicalInsuranceType = source.otherMedicalInsuranceType;
            target.medicalInsuranceId = source.medicalInsuranceId;
            target.gender = source.gender;
            target.fundPayAmount = source.fundPayAmount;
            target.otherPayAmount = source.otherPayAmount;
            target.accountPayAmount = source.accountPayAmount;
            target.ownPayAmount = source.ownPayAmount;
            target.selfpaymentAmount = source.selfpaymentAmount;
            target.selfpaymentCost = source.selfpaymentCost;
            target.patientName = source.patientName;
            target.patientIdType = source.patientIdType;
            target.patientIdNumber = source.patientIdNumber;
            target.provinceCustomElementCount = source.provinceCustomElementCount;
            target.payerParty = source.payerParty;
            target.payee = source.payee;
            target.invoiceDetails = mapVisibleList(source.invoiceDetails, PublicInpatientInvoiceDetail::from);
            target.provinceCustomElements = mapVisibleList(source.provinceCustomElements, PublicProvinceCustomElement::from);
            target.otherDetails = mapVisibleList(source.otherDetails, PublicHospitalizationOtherDetail::from);
            target.feeDetails = mapVisibleList(source.feeDetails, PublicMedicalFeeDetail::from);
            return target;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class PublicMedicalServiceOutpatient {
        public String bizCode;
        public String patientNumber;
        public String medicalDate;
        public String orgType;
        public String otherOrgType;
        public String medicalInsuranceType;
        public String otherMedicalInsuranceType;
        public String medicalInsuranceId;
        public String gender;
        public BigDecimal fundPayAmount;
        public BigDecimal otherPayAmount;
        public BigDecimal accountPayAmount;
        public BigDecimal ownPayAmount;
        public BigDecimal selfpaymentAmount;
        public BigDecimal selfpaymentCost;
        public String patientName;
        public String patientIdType;
        public String patientIdNumber;
        public BigDecimal provinceCustomElementCount;
        public List<PublicOutpatientInvoiceDetail> invoiceDetails = new ArrayList<>();
        public List<PublicProvinceCustomElement> provinceCustomElements = new ArrayList<>();
        public List<PublicOutpatientOtherDetail> otherDetails = new ArrayList<>();

        public static PublicMedicalServiceOutpatient from(InvoiceDocument.MedicalServiceOutpatient source) {
            PublicMedicalServiceOutpatient target = new PublicMedicalServiceOutpatient();
            if (source == null) {
                return target;
            }
            target.bizCode = source.bizCode;
            target.patientNumber = source.patientNumber;
            target.medicalDate = source.medicalDate;
            target.orgType = source.orgType;
            target.otherOrgType = source.otherOrgType;
            target.medicalInsuranceType = source.medicalInsuranceType;
            target.otherMedicalInsuranceType = source.otherMedicalInsuranceType;
            target.medicalInsuranceId = source.medicalInsuranceId;
            target.gender = source.gender;
            target.fundPayAmount = source.fundPayAmount;
            target.otherPayAmount = source.otherPayAmount;
            target.accountPayAmount = source.accountPayAmount;
            target.ownPayAmount = source.ownPayAmount;
            target.selfpaymentAmount = source.selfpaymentAmount;
            target.selfpaymentCost = source.selfpaymentCost;
            target.patientName = source.patientName;
            target.patientIdType = source.patientIdType;
            target.patientIdNumber = source.patientIdNumber;
            target.provinceCustomElementCount = source.provinceCustomElementCount;
            target.invoiceDetails = mapVisibleList(source.invoiceDetails, PublicOutpatientInvoiceDetail::from);
            target.provinceCustomElements = mapVisibleList(source.provinceCustomElements, PublicProvinceCustomElement::from);
            target.otherDetails = mapVisibleList(source.otherDetails, PublicOutpatientOtherDetail::from);
            return target;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class PublicProvinceCustomElement {
        public String serialNumber;
        public String name;
        public String content;

        public static PublicProvinceCustomElement from(InvoiceDocument.ProvinceCustomElement source) {
            PublicProvinceCustomElement target = new PublicProvinceCustomElement();
            if (source == null) {
                return target;
            }
            target.serialNumber = source.serialNumber;
            target.name = source.name;
            target.content = source.content;
            return target;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class PublicOutpatientOtherDetail {
        public String detailSerialNumber;
        public String other;
        public String costDetails;
        public String miisCode;

        public static PublicOutpatientOtherDetail from(InvoiceDocument.OutpatientOtherDetail source) {
            PublicOutpatientOtherDetail target = new PublicOutpatientOtherDetail();
            if (source == null) {
                return target;
            }
            target.detailSerialNumber = source.detailSerialNumber;
            target.other = source.other;
            target.costDetails = source.costDetails;
            target.miisCode = source.miisCode;
            return target;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class PublicOutpatientInvoiceDetail {
        public String itemName;
        public String costDetails;
        public String unit;
        public String quantityDisplay;
        public BigDecimal quantity;
        public BigDecimal amount;
        public BigDecimal taxAmount;
        public String other;

        public static PublicOutpatientInvoiceDetail from(InvoiceDocument.OutpatientInvoiceDetail source) {
            PublicOutpatientInvoiceDetail target = new PublicOutpatientInvoiceDetail();
            if (source == null) {
                return target;
            }
            target.itemName = source.itemName;
            target.costDetails = source.costDetails;
            target.unit = source.unit;
            target.quantityDisplay = source.quantityDisplay;
            target.quantity = source.quantity;
            target.amount = source.amount;
            target.taxAmount = source.taxAmount;
            target.other = source.other;
            return target;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class PublicInpatientInvoiceDetail {
        public String serialNumber;
        public String itemName;
        public BigDecimal amount;
        public BigDecimal taxAmount;
        public String remark;

        public static PublicInpatientInvoiceDetail from(InvoiceDocument.InpatientInvoiceDetail source) {
            PublicInpatientInvoiceDetail target = new PublicInpatientInvoiceDetail();
            if (source == null) {
                return target;
            }
            target.serialNumber = source.serialNumber;
            target.itemName = source.itemName;
            target.amount = source.amount;
            target.taxAmount = source.taxAmount;
            target.remark = source.remark;
            return target;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class PublicHospitalizationOtherDetail {
        public String serialNumber;
        public String remark;

        public static PublicHospitalizationOtherDetail from(InvoiceDocument.HospitalizationOtherDetail source) {
            PublicHospitalizationOtherDetail target = new PublicHospitalizationOtherDetail();
            if (source == null) {
                return target;
            }
            target.serialNumber = source.serialNumber;
            target.remark = source.remark;
            return target;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class PublicMedicalFeeDetail {
        public String hospitalizationChargesDetailedSerialNumber;
        public String hospitalInvoiceDetailsSerialNumber;
        public String costDetails;
        public String meaUnits;
        public String quantityDisplay;
        public String quantityValueDisplay;
        public BigDecimal quantity;
        public BigDecimal amount;
        public BigDecimal comTaxAm;
        public String taxRateDisplay;
        public BigDecimal taxRate;
        public String miisCode;
        public String remark;

        public static PublicMedicalFeeDetail from(InvoiceDocument.MedicalFeeDetail source) {
            PublicMedicalFeeDetail target = new PublicMedicalFeeDetail();
            if (source == null) {
                return target;
            }
            target.hospitalizationChargesDetailedSerialNumber = source.hospitalizationChargesDetailedSerialNumber;
            target.hospitalInvoiceDetailsSerialNumber = source.hospitalInvoiceDetailsSerialNumber;
            target.costDetails = source.costDetails;
            target.meaUnits = source.meaUnits;
            target.quantityDisplay = source.quantityDisplay;
            target.quantityValueDisplay = source.quantityValueDisplay;
            target.quantity = source.quantity;
            target.amount = source.amount;
            target.comTaxAm = source.comTaxAm;
            target.taxRateDisplay = source.taxRateDisplay;
            target.taxRate = source.taxRate;
            target.miisCode = source.miisCode;
            target.remark = source.remark;
            return target;
        }
    }

    private static PublicSpecificInformation sanitizeSpecificInfo(InvoiceDocument.SpecificInformation source) {
        if (source == null) {
            return null;
        }
        PublicSpecificInformation target = new PublicSpecificInformation();
        target.differentialTaxation = visibleOrNull(PublicDifferentialTaxation.from(source.differentialTaxation));
        target.redEInvoice = visibleOrNull(PublicRedEInvoice.from(source.redEInvoice));
        target.constructionServices = visibleOrNull(PublicConstructionServices.from(source.constructionServices));
        target.realEstateSales = visibleOrNull(PublicRealEstateSales.from(source.realEstateSales));
        target.medicalServicesInpatient = visibleOrNull(PublicMedicalServicesInpatient.from(source.medicalServicesInpatient));
        target.medicalServiceOutpatient = visibleOrNull(PublicMedicalServiceOutpatient.from(source.medicalServiceOutpatient));
        target.tractorAndHarvester = visibleOrNull(PublicTractorAndHarvester.from(source.tractorAndHarvester));
        target.realEstateLease = visibleOrNull(PublicRealEstateLease.from(source.realEstateLease));
        target.freightServices = mapVisibleList(source.freightServices, PublicFreightService::from);
        target.passengerTransportations = mapVisibleList(source.passengerTransportations, PublicPassengerTransportation::from);
        target.taxationOfVehicleAndVesselUseTax = visibleOrNull(
                PublicTaxationOfVehicleAndVesselUseTax.from(source.taxationOfVehicleAndVesselUseTax));
        return hasVisibleValue(target) ? target : null;
    }

    private static <T> T visibleOrNull(T value) {
        return hasVisibleValue(value) ? value : null;
    }

    private static <S, T> List<T> mapVisibleList(List<S> source, Function<S, T> mapper) {
        if (source == null || source.isEmpty()) {
            return new ArrayList<>();
        }
        List<T> target = new ArrayList<>();
        for (S item : source) {
            T mapped = mapper.apply(item);
            if (hasVisibleValue(mapped)) {
                target.add(mapped);
            }
        }
        return target;
    }

    private static boolean hasVisibleValue(Object value) {
        if (value == null) {
            return false;
        }
        if (value instanceof CharSequence) {
            return !value.toString().isBlank();
        }
        if (value instanceof Number || value instanceof Boolean || value instanceof Enum<?>) {
            return true;
        }
        if (value instanceof Collection<?> collection) {
            return !collection.isEmpty() && collection.stream().anyMatch(PublicInvoiceView::hasVisibleValue);
        }
        if (value instanceof Map<?, ?> map) {
            return !map.isEmpty();
        }
        if (value.getClass().isArray()) {
            return Array.getLength(value) > 0;
        }
        for (Field field : visibleFields(value.getClass())) {
            if ("raw".equals(field.getName()) || "parseMetadata".equals(field.getName())) {
                continue;
            }
            try {
                if (hasVisibleValue(field.get(value))) {
                    return true;
                }
            } catch (IllegalAccessException ignored) {
                // 对外裁剪只依赖可访问字段；反射失败时直接跳过该字段。
            }
        }
        return false;
    }

    private static Field[] visibleFields(Class<?> type) {
        return VISIBLE_FIELDS.computeIfAbsent(type, Class::getFields);
    }
}
