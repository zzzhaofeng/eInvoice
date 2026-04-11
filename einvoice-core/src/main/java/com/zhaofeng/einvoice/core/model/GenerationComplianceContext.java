package com.zhaofeng.einvoice.core.model;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_EMPTY)
public class GenerationComplianceContext {

    public String invoiceTypeCode;
    public String regionCode;
    public String specificElementCode;
    public String acquisitionInvoiceTypeCode;
    public String differentialTaxationTypeCode;
    public String exportPolicyCode;
    public String vatImmediateRefundCode;
    public DeviceInfo deviceInfo = new DeviceInfo();
    public SellerAuthentication sellerAuthentication = new SellerAuthentication();
    public GenerationFlags flags = new GenerationFlags();
    public RedInvoiceContext redInvoiceContext = new RedInvoiceContext();
    public Map<String, Object> extensions = new LinkedHashMap<>();

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class DeviceInfo {
        public String serverAddress;
        public String macAddress;
        public String cpuSerialNumber;
        public String motherboardSerialNumber;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class SellerAuthentication {
        public String authenticationMethod;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class GenerationFlags {
        public String showSellerBankInfoFlag;
        public String showBuyerBankInfoFlag;
        public String settlementMethodCode;
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class RedInvoiceContext {
        public String originalBlueInvoiceNumber;
        public String creditNoteNumber;
        public String creditNoteUuid;
        public String confirmationStatusCode;
        public String confirmationUsedFlag;
        public String confirmationValidFlag;
        public ConfirmationSummary confirmationSummary = new ConfirmationSummary();
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class ConfirmationSummary {
        public String invoiceTypeCode;
        public String invoiceTypeName;
        public String sellerName;
        public String sellerTaxId;
        public String buyerName;
        public String buyerTaxId;
        public BigDecimal amountExcludingTax;
        public BigDecimal taxAmount;
        public BigDecimal amountIncludingTax;
        public List<ConfirmationLineItem> lineItems = new ArrayList<>();
    }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public static class ConfirmationLineItem {
        public String name;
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
    }
}

