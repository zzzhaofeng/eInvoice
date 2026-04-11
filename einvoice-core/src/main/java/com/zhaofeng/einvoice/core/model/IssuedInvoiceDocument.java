package com.zhaofeng.einvoice.core.model;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_EMPTY)
public class IssuedInvoiceDocument {

    public DocumentInfo documentInfo = new DocumentInfo();
    public PartyInfo seller = new PartyInfo();
    public PartyInfo buyer = new PartyInfo();
    public TotalsInfo totals = new TotalsInfo();
    public List<LineItem> lineItems = new ArrayList<>();
    public RemarksInfo remarks = new RemarksInfo();
    public SpecificInformation specificInfo = new SpecificInformation();
    public AdditionalInformation additionalInfo = new AdditionalInformation();
    public TaxSupervisionInfo taxSupervisionInfo = new TaxSupervisionInfo();
    public ParseMetadata parseMetadata = new ParseMetadata();

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class DocumentInfo {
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
        public String sourceFormat;
        public QrInfo qrInfo = new QrInfo();
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class QrInfo {
        public String rawPayload;
        public String version;
        public String invoiceTypeCode;
        public String invoiceCode;
        public String invoiceNumber;
        public BigDecimal amountIncludingTax;
        public String issueDate;
        public String checksum;
        public String crc;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class PartyInfo {
        public String name;
        public String taxId;
        public String address;
        public String phone;
        public String account;
        public String bankName;
        public String bankAccount;
        public String naturalPersonFlag;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class TotalsInfo {
        public BigDecimal amountExcludingTax;
        public BigDecimal taxAmount;
        public BigDecimal amountIncludingTax;
        public String amountIncludingTaxUpper;
        public String specialTaxRateDescription;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class LineItem {
        public String serialNumber;
        public String name;
        public String plateNumber;
        public String vehicleType;
        public String travelDateStart;
        public String travelDateEnd;
        public String model;
        public String unit;
        public BigDecimal count;
        public BigDecimal price;
        public BigDecimal amount;
        public BigDecimal taxRate;
        public String taxRateDisplay;
        public BigDecimal taxAmount;
        public BigDecimal amountIncludingTax;
        public String taxClassificationCode;
        public String lineNature;
        public String preferentialPolicyFlag;
        public String correspondingBlueLineNumber;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class RemarksInfo {
        public String remark;
        public String payee;
        public String reviewer;
        public String drawer;
        public String paymentChannel;
        public String transactionNumber;
        public List<BankInfo> bankInfos = new ArrayList<>();
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class BankInfo {
        public String party;
        public String bankName;
        public String bankAccount;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class SpecificInformation {
        public SpecificElementNode agriculturalProductsSales = new SpecificElementNode();
        public SpecificElementNode agriculturalProductsPurchase = new SpecificElementNode();
        public SpecificElementNode photovoltaicPurchase = new SpecificElementNode();
        public SpecificElementNode rareEarth = new SpecificElementNode();
        public SpecificElementNode refinedOil = new SpecificElementNode();
        public SpecificElementNode tobacco = new SpecificElementNode();
        public SpecificElementNode electronicTobacco = new SpecificElementNode();
        public DifferentialTaxation differentialTaxation = new DifferentialTaxation();
        public RedEInvoice redEInvoice = new RedEInvoice();
        public ConstructionServices constructionServices = new ConstructionServices();
        public RealEstateSales realEstateSales = new RealEstateSales();
        public MedicalServicesInpatient medicalServicesInpatient = new MedicalServicesInpatient();
        public MedicalServiceOutpatient medicalServiceOutpatient = new MedicalServiceOutpatient();
        public TractorAndHarvester tractorAndHarvester = new TractorAndHarvester();
        public RealEstateLease realEstateLease = new RealEstateLease();
        public List<FreightService> freightServices = new ArrayList<>();
        public List<PassengerTransportation> passengerTransportations = new ArrayList<>();
        public TaxationOfVehicleAndVesselUseTax taxationOfVehicleAndVesselUseTax = new TaxationOfVehicleAndVesselUseTax();
        @JsonIgnore
        public Map<String, Object> raw = new LinkedHashMap<>();
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class SpecificElementNode {
        public Boolean present;
        @JsonIgnore
        public Map<String, Object> raw = new LinkedHashMap<>();
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class DifferentialTaxation {
        public String typeCode;
        public BigDecimal deduction;
        public BigDecimal salesIncludingTax;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class RedEInvoice {
        public String originalInvoiceCode;
        public String creditNoteNumber;
        public String creditNoteUuid;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class ConstructionServices {
        public String occurredSite;
        public String itemName;
        public String landValueAddedTaxProjectNumber;
        public String crossRegionIdentifier;
        public List<ConstructionServiceDetail> details = new ArrayList<>();
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class ConstructionServiceDetail {
        public String name;
        public String occurredSite;
        public String itemName;
        public BigDecimal amount;
        public BigDecimal taxRate;
        public String taxRateDisplay;
        public BigDecimal taxAmount;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class RealEstateSales {
        public String realEstateWarrantNumber;
        public String realEstateAddress;
        public String realEstateUnitNumber;
        public BigDecimal actualTransactionAmountIncludingTax;
        public String landValueAddedTaxProjectNumber;
        public String crossRegionIdentifier;
        public BigDecimal approvedTaxPrice;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class TractorAndHarvester {
        public String engineCode;
        public String chassisCode;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class RealEstateLease {
        public String realEstateWarrantNumber;
        public String realEstateAddress;
        public String leaseTermBeginsAndEnds;
        public String crossRegionIdentifier;
        public String plateNumber;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class FreightService {
        public String departure;
        public String destination;
        public String typeOfTransportationMeans;
        public String transportationMeansNo;
        public String nameOfGoodsTransported;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class PassengerTransportation {
        public String traveler;
        public String travelDate;
        public String departure;
        public String destination;
        public String grade;
        public String vehicleType;
        public String typeOfPassengerDocument;
        public String validIdNumber;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class TaxationOfVehicleAndVesselUseTax {
        public String policyNo;
        public String classNo;
        public String taxPeriod;
        public BigDecimal amount;
        public BigDecimal lateFeeAmount;
        public BigDecimal totalAmount;
        public String frameNumber;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class MedicalServicesInpatient {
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
        public List<InpatientInvoiceDetail> invoiceDetails = new ArrayList<>();
        public List<ProvinceCustomElement> provinceCustomElements = new ArrayList<>();
        public List<HospitalizationOtherDetail> otherDetails = new ArrayList<>();
        public List<MedicalFeeDetail> feeDetails = new ArrayList<>();
        @JsonIgnore
        public Map<String, Object> raw = new LinkedHashMap<>();
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class MedicalServiceOutpatient {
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
        public List<OutpatientInvoiceDetail> invoiceDetails = new ArrayList<>();
        public List<ProvinceCustomElement> provinceCustomElements = new ArrayList<>();
        public List<OutpatientOtherDetail> otherDetails = new ArrayList<>();
        @JsonIgnore
        public Map<String, Object> raw = new LinkedHashMap<>();
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class ProvinceCustomElement {
        public String serialNumber;
        public String name;
        public String content;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class OutpatientOtherDetail {
        public String detailSerialNumber;
        public String other;
        public String costDetails;
        public String miisCode;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class OutpatientInvoiceDetail {
        public String itemName;
        public String costDetails;
        public String unit;
        public String quantityDisplay;
        public BigDecimal quantity;
        public BigDecimal amount;
        public BigDecimal taxAmount;
        public String other;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class InpatientInvoiceDetail {
        public String serialNumber;
        public String itemName;
        public BigDecimal amount;
        public BigDecimal taxAmount;
        public String remark;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class HospitalizationOtherDetail {
        public String serialNumber;
        public String remark;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class MedicalFeeDetail {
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
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class AdditionalInformation {
        public String remark;
        public List<AdditionalEntry> additions = new ArrayList<>();
        public List<TransactionRecord> transactionRecords = new ArrayList<>();
        @JsonIgnore
        public Map<String, Object> raw = new LinkedHashMap<>();
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class AdditionalEntry {
        public String information;
        public String informationType;
        public String informationValue;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class TransactionRecord {
        public String paymentChannel;
        public String transactionNumber;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class TaxSupervisionInfo {
        public String invoiceNumber;
        public String issueTime;
        public String taxBureauCode;
        public String taxBureauName;
        @JsonIgnore
        public Map<String, Object> raw = new LinkedHashMap<>();
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class ParseMetadata {
        public String fileName;
        public String sourceFormat;
        public SourceFormat requestedSourceFormat = SourceFormat.AUTO;
        public SourceFormat detectedSourceFormat = SourceFormat.AUTO;
        public String templateId;
        public String requestedTemplateId = "AUTO";
        public String matchedTemplateId;
        public String extractionMode;
        public String layoutProfileId;
        public String parserVersion;
        public String invoiceTypeDetectedFrom;
        public String ofdEmbeddedXmlEntry;
        public String ofdParseStrategy;
        public List<String> evidenceFlags = new ArrayList<>();
        public List<String> degradedReasons = new ArrayList<>();
        public Map<String, FieldSource> fieldSources = new LinkedHashMap<>();

        @JsonIgnore
        private transient FieldSourceIndex fieldSourceIndex;

        @JsonIgnore
        public String xmlVersion;

        // 统一通过这里读 field source，避免在完整性/校验链上重复做祖先回溯。
        public boolean hasFieldSource(String fieldKey) {
            return fieldSources.containsKey(fieldKey);
        }

        public boolean hasAncestorFieldSource(String fieldKey) {
            return fieldSourceIndex().hasAncestorFieldSource(fieldKey);
        }

        public boolean hasFieldSourceStrategyOrAncestor(String fieldKey, String expectedStrategy) {
            return fieldSourceIndex().hasFieldSourceStrategyOrAncestor(fieldKey, expectedStrategy);
        }

        public void putFieldSource(String fieldKey, FieldSource fieldSource) {
            fieldSources.put(fieldKey, fieldSource);
            fieldSourceIndex = null;
        }

        private FieldSourceIndex fieldSourceIndex() {
            if (fieldSourceIndex == null) {
                fieldSourceIndex = new FieldSourceIndex(fieldSources);
            }
            return fieldSourceIndex;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class FieldSource {
        public String source;
        public String strategy;
        public String note;
    }

    private static final class FieldSourceIndex {
        private final FieldSourceNode root = new FieldSourceNode();

        private FieldSourceIndex(Map<String, FieldSource> fieldSources) {
            fieldSources.forEach(this::addFieldSource);
        }

        private boolean hasAncestorFieldSource(String fieldKey) {
            return matches(fieldKey, null, false);
        }

        private boolean hasFieldSourceStrategyOrAncestor(String fieldKey, String expectedStrategy) {
            String normalizedStrategy = normalizeStrategy(expectedStrategy);
            if (normalizedStrategy == null) {
                return false;
            }
            return matches(fieldKey, normalizedStrategy, true);
        }

        private boolean matches(String fieldKey, String normalizedStrategy, boolean includeSelf) {
            if (fieldKey == null || fieldKey.isBlank()) {
                return false;
            }

            FieldSourceNode current = root;
            int start = 0;
            while (start < fieldKey.length()) {
                int dotIndex = fieldKey.indexOf('.', start);
                String segment = dotIndex >= 0 ? fieldKey.substring(start, dotIndex) : fieldKey.substring(start);
                if (segment.isEmpty()) {
                    return false;
                }

                current = current.children.get(segment);
                if (current == null) {
                    return false;
                }

                boolean lastSegment = dotIndex < 0;
                if ((!lastSegment || includeSelf) && current.matches(normalizedStrategy)) {
                    return true;
                }
                if (lastSegment) {
                    return false;
                }
                start = dotIndex + 1;
            }
            return false;
        }

        private void addFieldSource(String fieldKey, FieldSource fieldSource) {
            if (fieldKey == null || fieldKey.isBlank()) {
                return;
            }

            FieldSourceNode current = root;
            int start = 0;
            while (start < fieldKey.length()) {
                int dotIndex = fieldKey.indexOf('.', start);
                String segment = dotIndex >= 0 ? fieldKey.substring(start, dotIndex) : fieldKey.substring(start);
                if (segment.isEmpty()) {
                    return;
                }

                current = current.children.computeIfAbsent(segment, ignored -> new FieldSourceNode());
                if (dotIndex < 0) {
                    break;
                }
                start = dotIndex + 1;
            }

            current.present = true;
            String normalizedStrategy = normalizeStrategy(fieldSource == null ? null : fieldSource.strategy);
            if (normalizedStrategy != null) {
                current.strategies.add(normalizedStrategy);
            }
        }

        private String normalizeStrategy(String strategy) {
            if (strategy == null) {
                return null;
            }
            String normalized = strategy.trim();
            if (normalized.isEmpty()) {
                return null;
            }
            return normalized.toLowerCase(Locale.ROOT);
        }
    }

    private static final class FieldSourceNode {
        private final Map<String, FieldSourceNode> children = new HashMap<>();
        private final Set<String> strategies = new HashSet<>();
        private boolean present;

        private boolean matches(String normalizedStrategy) {
            if (!present) {
                return false;
            }
            return normalizedStrategy == null || strategies.contains(normalizedStrategy);
        }
    }
}

