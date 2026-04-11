package com.zhaofeng.einvoice.core.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;

import com.zhaofeng.einvoice.core.model.Finding;
import com.zhaofeng.einvoice.core.model.GenerationComplianceContext;
import com.zhaofeng.einvoice.core.model.InvoiceDocument;
import com.zhaofeng.einvoice.core.model.SourceFormat;
import com.zhaofeng.einvoice.core.model.ValidationResult;
import com.zhaofeng.einvoice.core.model.ValidationScope;
import com.zhaofeng.einvoice.core.spec.SpecAssetModels;
import com.zhaofeng.einvoice.core.spec.SpecCatalog;
import com.zhaofeng.einvoice.core.support.FieldPathAccessor;
import com.zhaofeng.einvoice.core.support.QrSupport;
import com.zhaofeng.einvoice.core.support.TextNormalizationSupport;

/**
 * 统一校验引擎。
 * 负责在同一份 InvoiceDocument 上串行执行公共规则、票种规则和二维码规则。
 */
public class ValidationEngine {

    private static final BigDecimal CENT_TOLERANCE = new BigDecimal("0.01");
    private static final BigDecimal LINE_TAX_FORMULA_TOLERANCE = new BigDecimal("0.06");
    private static final BigDecimal LINE_TAX_TOLERANCE = new BigDecimal("1.27");
    private static final Set<String> VALID_INVOICE_TYPE_CODES = Set.of("01", "02");
    private static final Set<String> VALID_RED_BLUE_FLAGS = Set.of("0", "1");
    private static final Set<String> VALID_MEDICAL_INSURANCE_TYPE_CODES = Set.of("01", "02", "03", "04", "05");
    private static final Set<String> VALID_MEDICAL_GENDER_CODES = Set.of("1", "2");
    private static final Set<String> VALID_LINE_NATURE_CODES = Set.of("00", "01", "02");
    private static final Set<String> VALID_PREFERENTIAL_POLICY_FLAGS = Set.of(
            "01", "02", "03", "04", "05", "06", "07", "08", "09",
            "10", "11", "12", "13", "14", "15", "16", "17", "18");
    private static final Map<String, String> VALID_E_INVOICE_TYPE_DICTIONARY = Map.ofEntries(
            Map.entry("01", "电子发票"),
            Map.entry("02", "机动车销售电子统一发票"),
            Map.entry("03", "二手车销售电子统一发票"));
    private static final Map<String, String> VALID_GENERAL_OR_SPECIAL_VAT_DICTIONARY = Map.ofEntries(
            Map.entry("01", "增值税专用发票"),
            Map.entry("02", "普通发票"),
            Map.entry("03", "机动车统一销售发票"),
            Map.entry("04", "二手车统一销售发票"),
            Map.entry("05", "铁路电子客票"),
            Map.entry("06", "航空运输客票电子行程单"));
    private static final Pattern TAX_ID_PATTERN = Pattern.compile("^[0-9A-Z]{15,20}$");
    private static final List<DateTimeFormatter> DOCUMENT_ISSUE_DATE_FORMATTERS = List.of(
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("yyyy/MM/dd"),
            DateTimeFormatter.ofPattern("yyyy年MM月dd日"));
    private static final DateTimeFormatter QR_ISSUE_DATE_FORMATTER = DateTimeFormatter.BASIC_ISO_DATE;
    private static final DateTimeFormatter MEDICAL_OUTPATIENT_DATE_FORMATTER = DateTimeFormatter
            .ofPattern("uuuu-MM-dd HH:mm:ss")
            .withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter MEDICAL_INPATIENT_DATE_FORMATTER = DateTimeFormatter.BASIC_ISO_DATE
            .withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter REAL_ESTATE_LEASE_DATE_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE
            .withResolverStyle(ResolverStyle.STRICT);
    private static final Pattern REAL_ESTATE_LEASE_TERM_PATTERN = Pattern.compile(
            "^(?<start>\\d{4}-\\d{2}-\\d{2})(?:\\s+|\\s*至\\s*)(?<end>\\d{4}-\\d{2}-\\d{2})$");

    private final SpecCatalog specCatalog;

    public ValidationEngine(SpecCatalog specCatalog) {
        this.specCatalog = specCatalog;
    }

    // 规则执行顺序固定收敛在这里，便于保证报表、测试和对外行为一致。
    public ValidationResult validate(InvoiceDocument invoiceDocument, GenerationComplianceContext generationContext,
            ValidationScope scope) {
        InvoiceDocument document = invoiceDocument == null ? new InvoiceDocument() : invoiceDocument;

        ValidationResult result = new ValidationResult();
        result.scope = scope == null ? ValidationScope.DOCUMENT_ONLY : scope;

        SourceFormat sourceFormat = resolveSourceFormat(document);
        Set<String> executedRules = new HashSet<>();

        validateRequiredFields(document, result, sourceFormat, executedRules);
        validateIssueDateFormat(document, result, sourceFormat, result.scope, executedRules);
        validateInvoiceNumber(document, result, sourceFormat, result.scope, executedRules);
        validateInvoiceTypeCodeRange(document, result, sourceFormat, result.scope, executedRules);
        validateHeaderInvoiceTypeDictionary(document, result, sourceFormat, result.scope, executedRules);
        validateStructuredXmlVersion(document, result, sourceFormat, result.scope, executedRules);
        validateRedBlueFlagRange(document, result, sourceFormat, result.scope, executedRules);
        validateAmountBalance(document, result, sourceFormat, result.scope, executedRules);
        validateLineItems(document, result, sourceFormat, result.scope, executedRules);
        validateMedicalProvinceCustomElementCount(document, result, sourceFormat, result.scope, executedRules);
        validateMedicalProvinceCustomElementPairs(document, result, sourceFormat, result.scope, executedRules);
        validateMedicalOrgTypeMutualExclusive(document, result, sourceFormat, result.scope, executedRules);
        validateMedicalInsuranceTypeMutualExclusive(document, result, sourceFormat, result.scope, executedRules);
        validateMedicalInsuranceTypeRange(document, result, sourceFormat, result.scope, executedRules);
        validateMedicalGenderRange(document, result, sourceFormat, result.scope, executedRules);
        validateMedicalDateFormat(document, result, sourceFormat, result.scope, executedRules);
        validateMedicalIdFieldLength(document, result, sourceFormat, result.scope, executedRules);
        validateMedicalBasicFieldLength(document, result, sourceFormat, result.scope, executedRules);
        validateMedicalPaymentAmountFormat(document, result, sourceFormat, result.scope, executedRules);
        validateMedicalListFieldFormat(document, result, sourceFormat, result.scope, executedRules);
        validateMedicalInpatientFeeDetailQuantityLength(document, result, sourceFormat, result.scope, executedRules);
        validateMedicalListSerialNumbers(document, result, sourceFormat, result.scope, executedRules);
        validateMedicalInpatientFeeDetailReference(document, result, sourceFormat, result.scope, executedRules);
        validateMedicalInpatientFeeDetailAmountMatch(document, result, sourceFormat, result.scope, executedRules);
        validateMedicalInvoiceDetailSumMatch(document, result, sourceFormat, result.scope, executedRules);
        validatePartyContactFieldLength(document, result, sourceFormat, result.scope, executedRules);
        validateBuyerTaxId(document, result, sourceFormat, result.scope, executedRules);
        validateTaxIdFormat(document, result, sourceFormat, result.scope, executedRules);
        validatePlatformNumberFieldLength(document, result, sourceFormat, result.scope, executedRules);
        validateConstructionServiceFieldFormat(document, result, sourceFormat, result.scope, executedRules);
        validateNaturalPersonBuyer(document, result, sourceFormat, result.scope, executedRules);
        validatePaymentInfoRemark(document, result, sourceFormat, result.scope, executedRules);
        validateBankInfoRemark(document, generationContext, result, sourceFormat, result.scope, executedRules);
        validateRemarkCoreFieldLength(document, result, sourceFormat, result.scope, executedRules);
        validateRemarkLayout(document, generationContext, result, sourceFormat, result.scope, executedRules);
        validateLabelRule(document, result, sourceFormat, result.scope, executedRules);
        validateSpecificElementTypeMatch(document, result, sourceFormat, result.scope, executedRules);
        validateDifferentialTaxation(document, result, sourceFormat, result.scope, executedRules);
        validateRedInvoice(document, result, sourceFormat, result.scope, executedRules);
        validateVehicleAndVesselTax(document, result, sourceFormat, result.scope, executedRules);
        validateRealEstateLease(document, result, sourceFormat, result.scope, executedRules);
        validateRealEstateSale(document, result, sourceFormat, result.scope, executedRules);
        validateQrInfo(document, result, sourceFormat, result.scope, executedRules);
        validateQrCrcFormat(document, result, sourceFormat, result.scope, executedRules);
        validateFullComplianceContext(generationContext, result, document, sourceFormat, result.scope, executedRules);

        result.executedRuleCount = executedRules.size();
        result.skippedRuleCount = countApplicableImplementedRules(document, sourceFormat, result.scope) - result.executedRuleCount;
        if (result.skippedRuleCount < 0) {
            result.skippedRuleCount = 0;
        }
        result.passed = result.findings.stream().noneMatch(finding -> "ERROR".equals(finding.severity));
        return result;
    }

    private void validateRequiredFields(InvoiceDocument invoiceDocument, ValidationResult result, SourceFormat sourceFormat,
            Set<String> executedRules) {
        if (!beginRule("required-common", invoiceDocument, sourceFormat, ValidationScope.DOCUMENT_ONLY, executedRules)) {
            return;
        }
        for (SpecAssetModels.FieldCatalogEntry field : specCatalog.getFieldCatalog()) {
            if (!field.required || !field.visibleSources.contains(sourceFormat.name())) {
                continue;
            }
            Object value = FieldPathAccessor.getValue(invoiceDocument, field.key);
            if (!FieldPathAccessor.hasValue(value)) {
                addFinding(result, "ERROR", "required-common", field.key, field.name + "不能为空");
            }
        }
    }

    private void validateIssueDateFormat(InvoiceDocument invoiceDocument, ValidationResult result, SourceFormat sourceFormat,
            ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("issue-date-format", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }
        if (StringUtils.isNotBlank(invoiceDocument.documentInfo.issueDate)
                && !isValidDocumentIssueDate(invoiceDocument.documentInfo.issueDate)) {
            addFinding(result, "ERROR", "issue-date-format", "documentInfo.issueDate",
                    "开票日期格式不符合当前支持的规范格式");
        }
        if (StringUtils.isNotBlank(invoiceDocument.documentInfo.qrInfo.issueDate)
                && !isValidQrIssueDate(invoiceDocument.documentInfo.qrInfo.issueDate)) {
            addFinding(result, "ERROR", "issue-date-format", "documentInfo.qrInfo.issueDate",
                    "二维码中的开票日期必须符合 yyyyMMdd");
        }
    }

    private void validateInvoiceNumber(InvoiceDocument invoiceDocument, ValidationResult result, SourceFormat sourceFormat,
            ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("invoice-number-format", invoiceDocument, sourceFormat, scope, executedRules)
                || StringUtils.isBlank(invoiceDocument.documentInfo.invoiceNumber)) {
            return;
        }
        if (!invoiceDocument.documentInfo.invoiceNumber.matches("\\d{20}")) {
            addFinding(result, "ERROR", "invoice-number-format", "documentInfo.invoiceNumber",
                    "发票号码必须为 20 位数字");
        }
    }

    private void validateInvoiceTypeCodeRange(InvoiceDocument invoiceDocument, ValidationResult result, SourceFormat sourceFormat,
            ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("invoice-type-code-range", invoiceDocument, sourceFormat, scope, executedRules)
                || StringUtils.isBlank(invoiceDocument.documentInfo.invoiceTypeCode)) {
            return;
        }
        if (!VALID_INVOICE_TYPE_CODES.contains(invoiceDocument.documentInfo.invoiceTypeCode)) {
            addFinding(result, "ERROR", "invoice-type-code-range", "documentInfo.invoiceTypeCode",
                    "发票票种代码只能为 01 或 02");
        }
    }

    private void validateHeaderInvoiceTypeDictionary(InvoiceDocument invoiceDocument, ValidationResult result,
            SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("header-invoice-type-dictionary", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }

        validateHeaderCodeNamePair(result,
                "documentInfo.eInvoiceTypeCode",
                "documentInfo.eInvoiceTypeName",
                invoiceDocument.documentInfo.eInvoiceTypeCode,
                invoiceDocument.documentInfo.eInvoiceTypeName,
                VALID_E_INVOICE_TYPE_DICTIONARY,
                "EInvoiceType");
        validateHeaderCodeNamePair(result,
                "documentInfo.generalOrSpecialVatCode",
                "documentInfo.generalOrSpecialVatName",
                invoiceDocument.documentInfo.generalOrSpecialVatCode,
                invoiceDocument.documentInfo.generalOrSpecialVatName,
                VALID_GENERAL_OR_SPECIAL_VAT_DICTIONARY,
                "GeneralOrSpecialVAT");
    }

    private void validateRedBlueFlagRange(InvoiceDocument invoiceDocument, ValidationResult result, SourceFormat sourceFormat,
            ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("red-blue-flag-range", invoiceDocument, sourceFormat, scope, executedRules)
                || StringUtils.isBlank(invoiceDocument.documentInfo.redBlueFlag)) {
            return;
        }
        if (!VALID_RED_BLUE_FLAGS.contains(invoiceDocument.documentInfo.redBlueFlag)) {
            addFinding(result, "ERROR", "red-blue-flag-range", "documentInfo.redBlueFlag",
                    "红蓝字标志只能为 0 或 1");
        }
    }

    private void validateAmountBalance(InvoiceDocument invoiceDocument, ValidationResult result, SourceFormat sourceFormat,
            ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("amount-balance", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }
        BigDecimal excludingTax = invoiceDocument.totals.amountExcludingTax;
        BigDecimal taxAmount = invoiceDocument.totals.taxAmount;
        BigDecimal includingTax = invoiceDocument.totals.amountIncludingTax;
        if (excludingTax == null || taxAmount == null || includingTax == null) {
            return;
        }
        BigDecimal diff = excludingTax.add(taxAmount).subtract(includingTax).abs();
        if (diff.compareTo(CENT_TOLERANCE) > 0) {
            addFinding(result, "ERROR", "amount-balance", "totals.amountIncludingTax",
                    "金额合计与税额合计之和应等于价税合计");
        }
    }

    private void validateLineItems(InvoiceDocument invoiceDocument, ValidationResult result, SourceFormat sourceFormat,
            ValidationScope scope, Set<String> executedRules) {
        boolean quantityPriceRule = beginRule("line-item-quantity-price-pair", invoiceDocument, sourceFormat, scope,
                executedRules);
        boolean amountFormulaRule = beginRule("line-item-amount-formula", invoiceDocument, sourceFormat, scope,
                executedRules);
        boolean amountSumRule = beginRule("line-item-amount-sum", invoiceDocument, sourceFormat, scope, executedRules);
        boolean taxFormulaRule = beginRule("line-item-tax-formula", invoiceDocument, sourceFormat, scope, executedRules);
        boolean taxCalculationSumRule = beginRule("line-item-tax-calculation-sum", invoiceDocument, sourceFormat, scope,
                executedRules);
        boolean taxSumRule = beginRule("line-item-tax-sum", invoiceDocument, sourceFormat, scope, executedRules);
        boolean fieldFormatRule = beginRule("line-item-field-format", invoiceDocument, sourceFormat, scope, executedRules);
        boolean dictionaryRule = beginRule("line-item-dictionary", invoiceDocument, sourceFormat, scope, executedRules);
        boolean serialRule = beginRule("serial-number-increment", invoiceDocument, sourceFormat, scope, executedRules);
        boolean specialTaxDisplayRule = beginRule("special-tax-rate-display", invoiceDocument, sourceFormat, scope,
                executedRules);

        BigDecimal amountSum = BigDecimal.ZERO;
        BigDecimal taxCalculationSum = BigDecimal.ZERO;
        BigDecimal taxSum = BigDecimal.ZERO;
        int previousSerial = 0;
        boolean differentialTaxation = hasDifferentialTaxation(invoiceDocument);
        boolean canValidateTaxCalculationSum = !differentialTaxation;
        boolean hasTaxCalculationLine = false;
        for (int index = 0; index < invoiceDocument.lineItems.size(); index++) {
            InvoiceDocument.LineItem lineItem = invoiceDocument.lineItems.get(index);
            boolean specialTaxDisplay = isSpecialTaxDisplay(lineItem.taxRateDisplay);

            if (quantityPriceRule) {
                boolean hasCount = lineItem.count != null;
                boolean hasPrice = lineItem.price != null;
                if (hasCount != hasPrice) {
                    addFinding(result, "ERROR", "line-item-quantity-price-pair", "lineItems[" + index + "]",
                            "数量和单价应同时为空或同时不为空");
                }
            }

            if (amountFormulaRule && lineItem.count != null && lineItem.price != null && lineItem.amount != null) {
                BigDecimal diff = lineItem.price.multiply(lineItem.count).subtract(lineItem.amount).abs();
                if (diff.compareTo(CENT_TOLERANCE) > 0) {
                    addFinding(result, "ERROR", "line-item-amount-formula", "lineItems[" + index + "].amount",
                            "明细金额应等于数量乘以单价");
                }
            }

            if (fieldFormatRule) {
                validateLineItemFieldFormat(result, lineItem, index);
            }

            if (dictionaryRule) {
                validateLineItemDictionary(result, lineItem, index);
            }

            if (taxFormulaRule && !differentialTaxation
                    && lineItem.amount != null
                    && lineItem.taxRate != null
                    && lineItem.taxAmount != null
                    && !isSpecialTaxDisplay(lineItem.taxRateDisplay)) {
                BigDecimal diff = lineItem.amount.multiply(lineItem.taxRate).subtract(lineItem.taxAmount).abs();
                if (diff.compareTo(LINE_TAX_FORMULA_TOLERANCE) > 0) {
                    addFinding(result, "WARN", "line-item-tax-formula", "lineItems[" + index + "].taxAmount",
                            "普通征税场景下，明细税额应与不含税金额乘以税率一致");
                }
            }

            if (taxCalculationSumRule && canValidateTaxCalculationSum) {
                if (specialTaxDisplay) {
                    canValidateTaxCalculationSum = false;
                } else if (lineItem.amount == null || lineItem.taxRate == null) {
                    canValidateTaxCalculationSum = false;
                } else {
                    hasTaxCalculationLine = true;
                    taxCalculationSum = taxCalculationSum.add(lineItem.amount.multiply(lineItem.taxRate));
                }
            }

            if (serialRule && StringUtils.isNotBlank(lineItem.serialNumber)) {
                Integer serialNumber = parseInteger(lineItem.serialNumber);
                if (serialNumber == null) {
                    addFinding(result, "ERROR", "serial-number-increment", "lineItems[" + index + "].serialNumber",
                            "明细序号必须为正整数");
                } else {
                    int expected = index == 0 ? 1 : previousSerial + 1;
                    if (serialNumber != expected) {
                        addFinding(result, "ERROR", "serial-number-increment", "lineItems[" + index + "].serialNumber",
                                "明细序号应从 1 开始按 1 递增");
                    }
                    previousSerial = serialNumber;
                }
            } else if (serialRule) {
                addFinding(result, "ERROR", "serial-number-increment", "lineItems[" + index + "].serialNumber",
                        "明细序号不能为空");
            }

            if (specialTaxDisplayRule && violatesSpecialTaxDisplay(lineItem, differentialTaxation)
                    && lineItem.taxAmount != null
                    && lineItem.taxAmount.compareTo(BigDecimal.ZERO) != 0) {
                addFinding(result, "WARN", "special-tax-rate-display", "lineItems[" + index + "].taxAmount",
                        "免税、不征税或零税率等特殊税率场景下，税额应为空或为 0");
            }

            if (lineItem.amount != null) {
                amountSum = amountSum.add(lineItem.amount);
            }
            if (lineItem.taxAmount != null) {
                taxSum = taxSum.add(lineItem.taxAmount);
            }
        }

        if (amountSumRule && invoiceDocument.totals.amountExcludingTax != null && !invoiceDocument.lineItems.isEmpty()) {
            BigDecimal diff = amountSum.subtract(invoiceDocument.totals.amountExcludingTax).abs();
            if (diff.compareTo(CENT_TOLERANCE) > 0) {
                addFinding(result, "ERROR", "line-item-amount-sum", "totals.amountExcludingTax",
                        "全部明细金额之和应与合计金额一致");
            }
        }
        if (taxCalculationSumRule
                && canValidateTaxCalculationSum
                && hasTaxCalculationLine
                && invoiceDocument.totals.taxAmount != null
                && !invoiceDocument.lineItems.isEmpty()) {
            BigDecimal diff = taxCalculationSum.subtract(invoiceDocument.totals.taxAmount).abs();
            if (diff.compareTo(LINE_TAX_TOLERANCE) > 0) {
                addFinding(result, "WARN", "line-item-tax-calculation-sum", "totals.taxAmount",
                        "普通征税场景下，按明细金额和税率计算的税额汇总与合计税额相差超过 1.27");
            }
        }
        if (taxSumRule && invoiceDocument.totals.taxAmount != null && !invoiceDocument.lineItems.isEmpty()) {
            BigDecimal diff = taxSum.subtract(invoiceDocument.totals.taxAmount).abs();
            if (diff.compareTo(LINE_TAX_TOLERANCE) > 0) {
                addFinding(result, "WARN", "line-item-tax-sum", "totals.taxAmount",
                        "全部明细税额之和与合计税额相差超过 1.27");
            }
        }
    }

    private void validateLineItemFieldFormat(ValidationResult result, InvoiceDocument.LineItem lineItem, int index) {
        String fieldPrefix = "lineItems[" + index + "]";
        validateTextMaxLength(result, "line-item-field-format", fieldPrefix + ".serialNumber", lineItem.serialNumber, 8,
                "明细序号长度不能超过 8");
        // 当前统一模型中的 name 同时承接 XML ItemName / ProjectName 等语义，按正文中更宽的项目名称 600 位约束。
        validateTextMaxLength(result, "line-item-field-format", fieldPrefix + ".name", lineItem.name, 600,
                "项目名称长度不能超过 600");
        validateTextMaxLength(result, "line-item-field-format", fieldPrefix + ".model", lineItem.model, 150,
                "规格型号长度不能超过 150");
        validateTextMaxLength(result, "line-item-field-format", fieldPrefix + ".unit", lineItem.unit, 300,
                "单位长度不能超过 300");
        validateNormalizedDecimalMaxPrecisionScale(result, "line-item-field-format", fieldPrefix + ".amount",
                lineItem.amount, 18, 2, "金额必须符合 number(18,2)");
        validateNormalizedDecimalMaxPrecisionScale(result, "line-item-field-format", fieldPrefix + ".taxRate",
                lineItem.taxRate, 16, 6, "税率（征收率）必须符合 number(16,6)");
        validateNormalizedDecimalMaxPrecisionScale(result, "line-item-field-format", fieldPrefix + ".taxAmount",
                lineItem.taxAmount, 18, 2, "税额必须符合 number(18,2)");
        validateNormalizedDecimalMaxPrecisionScale(result, "line-item-field-format", fieldPrefix + ".amountIncludingTax",
                lineItem.amountIncludingTax, 18, 2, "含税金额必须符合 number(18,2)");
        validateTextMaxLength(result, "line-item-field-format", fieldPrefix + ".taxClassificationCode",
                lineItem.taxClassificationCode, 19, "商品和服务税收分类编码长度不能超过 19");
        validateTextMaxLength(result, "line-item-field-format", fieldPrefix + ".correspondingBlueLineNumber",
                lineItem.correspondingBlueLineNumber, 8, "对应蓝字发票明细序号长度不能超过 8");
    }

    private void validateLineItemDictionary(ValidationResult result, InvoiceDocument.LineItem lineItem, int index) {
        String fieldPrefix = "lineItems[" + index + "]";
        validateValueInSet(result, "line-item-dictionary", fieldPrefix + ".lineNature", lineItem.lineNature,
                VALID_LINE_NATURE_CODES, "发票行性质取值必须为 00、01 或 02");
        validateValueInSet(result, "line-item-dictionary", fieldPrefix + ".preferentialPolicyFlag",
                lineItem.preferentialPolicyFlag, VALID_PREFERENTIAL_POLICY_FLAGS,
                "优惠政策标识取值必须为 01 到 18");
    }

    private void validateBuyerTaxId(InvoiceDocument invoiceDocument, ValidationResult result, SourceFormat sourceFormat,
            ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("buyer-tax-id-required-for-special", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }
        if (StringUtils.isBlank(invoiceDocument.buyer.taxId)) {
            addFinding(result, "ERROR", "buyer-tax-id-required-for-special", "buyer.taxId",
                    "专用发票的购买方纳税人识别号不能为空");
        }
    }

    private void validateMedicalProvinceCustomElementCount(InvoiceDocument invoiceDocument, ValidationResult result,
            SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("medical-province-custom-element-count-match", invoiceDocument, sourceFormat, scope,
                executedRules)) {
            return;
        }

        validateProvinceCustomElementCount(result,
                "specificInfo.medicalServiceOutpatient.provinceCustomElementCount",
                invoiceDocument.specificInfo.medicalServiceOutpatient.provinceCustomElementCount,
                invoiceDocument.specificInfo.medicalServiceOutpatient.provinceCustomElements,
                "门诊");
        validateProvinceCustomElementCount(result,
                "specificInfo.medicalServicesInpatient.provinceCustomElementCount",
                invoiceDocument.specificInfo.medicalServicesInpatient.provinceCustomElementCount,
                invoiceDocument.specificInfo.medicalServicesInpatient.provinceCustomElements,
                "住院");
    }

    private void validateMedicalProvinceCustomElementPairs(InvoiceDocument invoiceDocument, ValidationResult result,
            SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("medical-province-custom-element-name-content-pair", invoiceDocument, sourceFormat, scope,
                executedRules)) {
            return;
        }

        validateProvinceCustomElementPairs(result,
                "specificInfo.medicalServiceOutpatient.provinceCustomElements",
                invoiceDocument.specificInfo.medicalServiceOutpatient.provinceCustomElements,
                "门诊");
        validateProvinceCustomElementPairs(result,
                "specificInfo.medicalServicesInpatient.provinceCustomElements",
                invoiceDocument.specificInfo.medicalServicesInpatient.provinceCustomElements,
                "住院");
    }

    private void validateMedicalOrgTypeMutualExclusive(InvoiceDocument invoiceDocument, ValidationResult result,
            SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("medical-org-type-mutual-exclusive", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }

        validateMutuallyExclusiveTextPair(result,
                "medical-org-type-mutual-exclusive",
                "specificInfo.medicalServiceOutpatient.otherOrgType",
                invoiceDocument.specificInfo.medicalServiceOutpatient.orgType,
                invoiceDocument.specificInfo.medicalServiceOutpatient.otherOrgType,
                "门诊医疗机构类型代码和其他医疗机构类型只能填写一个");
        validateMutuallyExclusiveTextPair(result,
                "medical-org-type-mutual-exclusive",
                "specificInfo.medicalServicesInpatient.otherOrgType",
                invoiceDocument.specificInfo.medicalServicesInpatient.orgType,
                invoiceDocument.specificInfo.medicalServicesInpatient.otherOrgType,
                "住院医疗机构类型代码和其他医疗机构类型只能填写一个");
    }

    private void validateMedicalInsuranceTypeMutualExclusive(InvoiceDocument invoiceDocument, ValidationResult result,
            SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("medical-insurance-type-mutual-exclusive", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }

        validateMutuallyExclusiveTextPair(result,
                "medical-insurance-type-mutual-exclusive",
                "specificInfo.medicalServiceOutpatient.otherMedicalInsuranceType",
                invoiceDocument.specificInfo.medicalServiceOutpatient.medicalInsuranceType,
                invoiceDocument.specificInfo.medicalServiceOutpatient.otherMedicalInsuranceType,
                "门诊医保类型代码和其他医保类型只能填写一个");
        validateMutuallyExclusiveTextPair(result,
                "medical-insurance-type-mutual-exclusive",
                "specificInfo.medicalServicesInpatient.otherMedicalInsuranceType",
                invoiceDocument.specificInfo.medicalServicesInpatient.medicalInsuranceType,
                invoiceDocument.specificInfo.medicalServicesInpatient.otherMedicalInsuranceType,
                "住院医保类型代码和其他医保类型只能填写一个");
    }

    private void validateMedicalInsuranceTypeRange(InvoiceDocument invoiceDocument, ValidationResult result,
            SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("medical-insurance-type-range", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }

        validateValueInSet(result,
                "medical-insurance-type-range",
                "specificInfo.medicalServiceOutpatient.medicalInsuranceType",
                invoiceDocument.specificInfo.medicalServiceOutpatient.medicalInsuranceType,
                VALID_MEDICAL_INSURANCE_TYPE_CODES,
                "门诊医保类型代码取值范围应为 01、02、03、04、05");
        validateValueInSet(result,
                "medical-insurance-type-range",
                "specificInfo.medicalServicesInpatient.medicalInsuranceType",
                invoiceDocument.specificInfo.medicalServicesInpatient.medicalInsuranceType,
                VALID_MEDICAL_INSURANCE_TYPE_CODES,
                "住院医保类型代码取值范围应为 01、02、03、04、05");
    }

    private void validateMedicalGenderRange(InvoiceDocument invoiceDocument, ValidationResult result,
            SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("medical-gender-range", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }

        validateValueInSet(result,
                "medical-gender-range",
                "specificInfo.medicalServiceOutpatient.gender",
                invoiceDocument.specificInfo.medicalServiceOutpatient.gender,
                VALID_MEDICAL_GENDER_CODES,
                "门诊性别代码取值范围应为 1 或 2");
        validateValueInSet(result,
                "medical-gender-range",
                "specificInfo.medicalServicesInpatient.gender",
                invoiceDocument.specificInfo.medicalServicesInpatient.gender,
                VALID_MEDICAL_GENDER_CODES,
                "住院性别代码取值范围应为 1 或 2");
    }

    private void validateMedicalDateFormat(InvoiceDocument invoiceDocument, ValidationResult result,
            SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("medical-date-format", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }

        validateDateTimeFormat(result,
                "medical-date-format",
                "specificInfo.medicalServiceOutpatient.medicalDate",
                invoiceDocument.specificInfo.medicalServiceOutpatient.medicalDate,
                MEDICAL_OUTPATIENT_DATE_FORMATTER,
                "门诊就诊时间必须符合 yyyy-MM-dd HH:mm:ss");
        validateDateFormat(result,
                "medical-date-format",
                "specificInfo.medicalServicesInpatient.inHospitalDate",
                invoiceDocument.specificInfo.medicalServicesInpatient.inHospitalDate,
                MEDICAL_INPATIENT_DATE_FORMATTER,
                "住院时间起必须符合 yyyyMMdd");
        validateDateFormat(result,
                "medical-date-format",
                "specificInfo.medicalServicesInpatient.outHospitalDate",
                invoiceDocument.specificInfo.medicalServicesInpatient.outHospitalDate,
                MEDICAL_INPATIENT_DATE_FORMATTER,
                "住院时间止必须符合 yyyyMMdd");
    }

    private void validateMedicalIdFieldLength(InvoiceDocument invoiceDocument, ValidationResult result,
            SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("medical-id-field-length", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }

        validateTextMaxLength(result,
                "medical-id-field-length",
                "specificInfo.medicalServiceOutpatient.medicalInsuranceId",
                invoiceDocument.specificInfo.medicalServiceOutpatient.medicalInsuranceId,
                20,
                "门诊医保编号长度不能超过 20");
        validateTextMaxLength(result,
                "medical-id-field-length",
                "specificInfo.medicalServiceOutpatient.patientIdType",
                invoiceDocument.specificInfo.medicalServiceOutpatient.patientIdType,
                3,
                "门诊患者身份证件类型长度不能超过 3");
        validateTextMaxLength(result,
                "medical-id-field-length",
                "specificInfo.medicalServiceOutpatient.patientIdNumber",
                invoiceDocument.specificInfo.medicalServiceOutpatient.patientIdNumber,
                30,
                "门诊患者身份证件号码长度不能超过 30");
        validateTextMaxLength(result,
                "medical-id-field-length",
                "specificInfo.medicalServicesInpatient.medicalInsuranceId",
                invoiceDocument.specificInfo.medicalServicesInpatient.medicalInsuranceId,
                20,
                "住院医保编号长度不能超过 20");
        validateTextMaxLength(result,
                "medical-id-field-length",
                "specificInfo.medicalServicesInpatient.patientIdType",
                invoiceDocument.specificInfo.medicalServicesInpatient.patientIdType,
                3,
                "住院患者身份证件类型长度不能超过 3");
        validateTextMaxLength(result,
                "medical-id-field-length",
                "specificInfo.medicalServicesInpatient.patientIdNumber",
                invoiceDocument.specificInfo.medicalServicesInpatient.patientIdNumber,
                30,
                "住院患者身份证件号码长度不能超过 30");
    }

    private void validateMedicalBasicFieldLength(InvoiceDocument invoiceDocument, ValidationResult result,
            SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("medical-basic-field-length", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }

        validateTextMaxLength(result,
                "medical-basic-field-length",
                "specificInfo.medicalServiceOutpatient.bizCode",
                invoiceDocument.specificInfo.medicalServiceOutpatient.bizCode,
                40,
                "门诊业务流水号长度不能超过 40");
        validateTextMaxLength(result,
                "medical-basic-field-length",
                "specificInfo.medicalServiceOutpatient.patientNumber",
                invoiceDocument.specificInfo.medicalServiceOutpatient.patientNumber,
                16,
                "门诊号长度不能超过 16");
        validateTextMaxLength(result,
                "medical-basic-field-length",
                "specificInfo.medicalServiceOutpatient.orgType",
                invoiceDocument.specificInfo.medicalServiceOutpatient.orgType,
                4,
                "门诊医疗机构类型代码长度不能超过 4");
        validateTextMaxLength(result,
                "medical-basic-field-length",
                "specificInfo.medicalServiceOutpatient.otherOrgType",
                invoiceDocument.specificInfo.medicalServiceOutpatient.otherOrgType,
                100,
                "门诊其他医疗机构类型长度不能超过 100");
        validateTextMaxLength(result,
                "medical-basic-field-length",
                "specificInfo.medicalServiceOutpatient.otherMedicalInsuranceType",
                invoiceDocument.specificInfo.medicalServiceOutpatient.otherMedicalInsuranceType,
                100,
                "门诊其他医保类型长度不能超过 100");
        validateTextMaxLength(result,
                "medical-basic-field-length",
                "specificInfo.medicalServiceOutpatient.patientName",
                invoiceDocument.specificInfo.medicalServiceOutpatient.patientName,
                150,
                "门诊患者姓名长度不能超过 150");

        validateTextMaxLength(result,
                "medical-basic-field-length",
                "specificInfo.medicalServicesInpatient.bizCode",
                invoiceDocument.specificInfo.medicalServicesInpatient.bizCode,
                40,
                "住院业务流水号长度不能超过 40");
        validateTextMaxLength(result,
                "medical-basic-field-length",
                "specificInfo.medicalServicesInpatient.caseNumber",
                invoiceDocument.specificInfo.medicalServicesInpatient.caseNumber,
                20,
                "住院病历号长度不能超过 20");
        validateTextMaxLength(result,
                "medical-basic-field-length",
                "specificInfo.medicalServicesInpatient.hospitalizationNumber",
                invoiceDocument.specificInfo.medicalServicesInpatient.hospitalizationNumber,
                20,
                "住院号长度不能超过 20");
        validateTextMaxLength(result,
                "medical-basic-field-length",
                "specificInfo.medicalServicesInpatient.departmentName",
                invoiceDocument.specificInfo.medicalServicesInpatient.departmentName,
                100,
                "住院科别长度不能超过 100");
        validateTextMaxLength(result,
                "medical-basic-field-length",
                "specificInfo.medicalServicesInpatient.orgType",
                invoiceDocument.specificInfo.medicalServicesInpatient.orgType,
                4,
                "住院医疗机构类型代码长度不能超过 4");
        validateTextMaxLength(result,
                "medical-basic-field-length",
                "specificInfo.medicalServicesInpatient.otherOrgType",
                invoiceDocument.specificInfo.medicalServicesInpatient.otherOrgType,
                100,
                "住院其他医疗机构类型长度不能超过 100");
        validateTextMaxLength(result,
                "medical-basic-field-length",
                "specificInfo.medicalServicesInpatient.otherMedicalInsuranceType",
                invoiceDocument.specificInfo.medicalServicesInpatient.otherMedicalInsuranceType,
                100,
                "住院其他医保类型长度不能超过 100");
        validateTextMaxLength(result,
                "medical-basic-field-length",
                "specificInfo.medicalServicesInpatient.patientName",
                invoiceDocument.specificInfo.medicalServicesInpatient.patientName,
                150,
                "住院患者姓名长度不能超过 150");
        validateTextMaxLength(result,
                "medical-basic-field-length",
                "specificInfo.medicalServicesInpatient.payerParty",
                invoiceDocument.specificInfo.medicalServicesInpatient.payerParty,
                100,
                "住院付款方长度不能超过 100");
        validateTextMaxLength(result,
                "medical-basic-field-length",
                "specificInfo.medicalServicesInpatient.payee",
                invoiceDocument.specificInfo.medicalServicesInpatient.payee,
                100,
                "住院收款单位长度不能超过 100");
    }

    private void validateMedicalPaymentAmountFormat(InvoiceDocument invoiceDocument, ValidationResult result,
            SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("medical-payment-amount-format", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }

        validateDecimalMaxPrecisionScale(result,
                "medical-payment-amount-format",
                "specificInfo.medicalServiceOutpatient.fundPayAmount",
                invoiceDocument.specificInfo.medicalServiceOutpatient.fundPayAmount,
                18,
                4,
                "门诊医保统筹基金支付必须符合 number(18,4)");
        validateDecimalMaxPrecisionScale(result,
                "medical-payment-amount-format",
                "specificInfo.medicalServiceOutpatient.otherPayAmount",
                invoiceDocument.specificInfo.medicalServiceOutpatient.otherPayAmount,
                18,
                4,
                "门诊其他支付必须符合 number(18,4)");
        validateDecimalMaxPrecisionScale(result,
                "medical-payment-amount-format",
                "specificInfo.medicalServiceOutpatient.accountPayAmount",
                invoiceDocument.specificInfo.medicalServiceOutpatient.accountPayAmount,
                18,
                4,
                "门诊个人账户支付必须符合 number(18,4)");
        validateDecimalMaxPrecisionScale(result,
                "medical-payment-amount-format",
                "specificInfo.medicalServiceOutpatient.ownPayAmount",
                invoiceDocument.specificInfo.medicalServiceOutpatient.ownPayAmount,
                18,
                4,
                "门诊个人现金支付必须符合 number(18,4)");
        validateDecimalMaxPrecisionScale(result,
                "medical-payment-amount-format",
                "specificInfo.medicalServiceOutpatient.selfpaymentAmount",
                invoiceDocument.specificInfo.medicalServiceOutpatient.selfpaymentAmount,
                18,
                4,
                "门诊个人自付必须符合 number(18,4)");
        validateDecimalMaxPrecisionScale(result,
                "medical-payment-amount-format",
                "specificInfo.medicalServiceOutpatient.selfpaymentCost",
                invoiceDocument.specificInfo.medicalServiceOutpatient.selfpaymentCost,
                18,
                4,
                "门诊个人自费必须符合 number(18,4)");

        validateDecimalMaxPrecisionScale(result,
                "medical-payment-amount-format",
                "specificInfo.medicalServicesInpatient.prepayAmount",
                invoiceDocument.specificInfo.medicalServicesInpatient.prepayAmount,
                18,
                4,
                "住院预缴金额必须符合 number(18,4)");
        validateDecimalMaxPrecisionScale(result,
                "medical-payment-amount-format",
                "specificInfo.medicalServicesInpatient.rechargeAmount",
                invoiceDocument.specificInfo.medicalServicesInpatient.rechargeAmount,
                18,
                4,
                "住院补缴金额必须符合 number(18,4)");
        validateDecimalMaxPrecisionScale(result,
                "medical-payment-amount-format",
                "specificInfo.medicalServicesInpatient.refundAmount",
                invoiceDocument.specificInfo.medicalServicesInpatient.refundAmount,
                18,
                4,
                "住院退费金额必须符合 number(18,4)");
        validateDecimalMaxPrecisionScale(result,
                "medical-payment-amount-format",
                "specificInfo.medicalServicesInpatient.fundPayAmount",
                invoiceDocument.specificInfo.medicalServicesInpatient.fundPayAmount,
                18,
                4,
                "住院医保统筹基金支付必须符合 number(18,4)");
        validateDecimalMaxPrecisionScale(result,
                "medical-payment-amount-format",
                "specificInfo.medicalServicesInpatient.otherPayAmount",
                invoiceDocument.specificInfo.medicalServicesInpatient.otherPayAmount,
                18,
                4,
                "住院其他支付必须符合 number(18,4)");
        validateDecimalMaxPrecisionScale(result,
                "medical-payment-amount-format",
                "specificInfo.medicalServicesInpatient.accountPayAmount",
                invoiceDocument.specificInfo.medicalServicesInpatient.accountPayAmount,
                18,
                4,
                "住院个人账户支付必须符合 number(18,4)");
        validateDecimalMaxPrecisionScale(result,
                "medical-payment-amount-format",
                "specificInfo.medicalServicesInpatient.ownPayAmount",
                invoiceDocument.specificInfo.medicalServicesInpatient.ownPayAmount,
                18,
                4,
                "住院个人现金支付必须符合 number(18,4)");
        validateDecimalMaxPrecisionScale(result,
                "medical-payment-amount-format",
                "specificInfo.medicalServicesInpatient.selfpaymentAmount",
                invoiceDocument.specificInfo.medicalServicesInpatient.selfpaymentAmount,
                18,
                4,
                "住院个人自付必须符合 number(18,4)");
        validateDecimalMaxPrecisionScale(result,
                "medical-payment-amount-format",
                "specificInfo.medicalServicesInpatient.selfpaymentCost",
                invoiceDocument.specificInfo.medicalServicesInpatient.selfpaymentCost,
                18,
                4,
                "住院个人自费必须符合 number(18,4)");
    }

    private void validateMedicalListFieldFormat(InvoiceDocument invoiceDocument, ValidationResult result,
            SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("medical-list-field-format", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }

        for (int index = 0; index < invoiceDocument.specificInfo.medicalServiceOutpatient.invoiceDetails.size(); index++) {
            InvoiceDocument.OutpatientInvoiceDetail detail = invoiceDocument.specificInfo.medicalServiceOutpatient.invoiceDetails
                    .get(index);
            if (detail == null) {
                continue;
            }

            String fieldPrefix = "specificInfo.medicalServiceOutpatient.invoiceDetails[" + index + "]";
            validateTextMaxLength(result, "medical-list-field-format", fieldPrefix + ".itemName", detail.itemName, 600,
                    "门诊发票明细项目名称长度不能超过 600");
            validateTextMaxLength(result, "medical-list-field-format", fieldPrefix + ".unit", detail.unit, 300,
                    "门诊发票明细单位长度不能超过 300");
            validateTextMaxLength(result, "medical-list-field-format", fieldPrefix + ".quantityDisplay",
                    detail.quantityDisplay, 25, "门诊发票明细数量原文长度不能超过 25");
            validateDecimalMaxPrecisionScale(result, "medical-list-field-format", fieldPrefix + ".amount", detail.amount,
                    18, 2, "门诊发票明细金额必须符合 number(18,2)");
            validateDecimalMaxPrecisionScale(result, "medical-list-field-format", fieldPrefix + ".taxAmount",
                    detail.taxAmount, 18, 2, "门诊发票明细税额必须符合 number(18,2)");
        }

        for (int index = 0; index < invoiceDocument.specificInfo.medicalServiceOutpatient.provinceCustomElements.size(); index++) {
            InvoiceDocument.ProvinceCustomElement element = invoiceDocument.specificInfo.medicalServiceOutpatient.provinceCustomElements
                    .get(index);
            if (element == null) {
                continue;
            }

            String fieldPrefix = "specificInfo.medicalServiceOutpatient.provinceCustomElements[" + index + "]";
            validateTextMaxLength(result, "medical-list-field-format", fieldPrefix + ".serialNumber",
                    element.serialNumber, 2, "门诊省市自定义要素序号长度不能超过 2");
            validateTextMaxLength(result, "medical-list-field-format", fieldPrefix + ".name", element.name, 100,
                    "门诊省市自定义要素名称长度不能超过 100");
            validateTextMaxLength(result, "medical-list-field-format", fieldPrefix + ".content", element.content, 100,
                    "门诊省市自定义要素内容长度不能超过 100");
        }

        for (int index = 0; index < invoiceDocument.specificInfo.medicalServiceOutpatient.otherDetails.size(); index++) {
            InvoiceDocument.OutpatientOtherDetail detail = invoiceDocument.specificInfo.medicalServiceOutpatient.otherDetails
                    .get(index);
            if (detail == null) {
                continue;
            }

            String fieldPrefix = "specificInfo.medicalServiceOutpatient.otherDetails[" + index + "]";
            validateTextMaxLength(result, "medical-list-field-format", fieldPrefix + ".detailSerialNumber",
                    detail.detailSerialNumber, 8, "门诊其他明细序号长度不能超过 8");
            validateTextMaxLength(result, "medical-list-field-format", fieldPrefix + ".other", detail.other, 100,
                    "门诊其他明细“其他”长度不能超过 100");
            validateTextMaxLength(result, "medical-list-field-format", fieldPrefix + ".costDetails", detail.costDetails,
                    100, "门诊其他明细费用明细长度不能超过 100");
            validateTextMaxLength(result, "medical-list-field-format", fieldPrefix + ".miisCode", detail.miisCode, 50,
                    "门诊其他明细贯标码长度不能超过 50");
        }

        for (int index = 0; index < invoiceDocument.specificInfo.medicalServicesInpatient.invoiceDetails.size(); index++) {
            InvoiceDocument.InpatientInvoiceDetail detail = invoiceDocument.specificInfo.medicalServicesInpatient.invoiceDetails
                    .get(index);
            if (detail == null) {
                continue;
            }

            String fieldPrefix = "specificInfo.medicalServicesInpatient.invoiceDetails[" + index + "]";
            validateTextMaxLength(result, "medical-list-field-format", fieldPrefix + ".itemName", detail.itemName, 600,
                    "住院发票明细项目名称长度不能超过 600");
            validateDecimalMaxPrecisionScale(result, "medical-list-field-format", fieldPrefix + ".amount", detail.amount,
                    18, 2, "住院发票明细金额必须符合 number(18,2)");
            validateDecimalMaxPrecisionScale(result, "medical-list-field-format", fieldPrefix + ".taxAmount",
                    detail.taxAmount, 18, 2, "住院发票明细税额必须符合 number(18,2)");
        }

        for (int index = 0; index < invoiceDocument.specificInfo.medicalServicesInpatient.provinceCustomElements.size(); index++) {
            InvoiceDocument.ProvinceCustomElement element = invoiceDocument.specificInfo.medicalServicesInpatient.provinceCustomElements
                    .get(index);
            if (element == null) {
                continue;
            }

            String fieldPrefix = "specificInfo.medicalServicesInpatient.provinceCustomElements[" + index + "]";
            validateTextMaxLength(result, "medical-list-field-format", fieldPrefix + ".serialNumber",
                    element.serialNumber, 2, "住院省市自定义要素序号长度不能超过 2");
            validateTextMaxLength(result, "medical-list-field-format", fieldPrefix + ".name", element.name, 100,
                    "住院省市自定义要素名称长度不能超过 100");
            validateTextMaxLength(result, "medical-list-field-format", fieldPrefix + ".content", element.content, 100,
                    "住院省市自定义要素内容长度不能超过 100");
        }

        for (int index = 0; index < invoiceDocument.specificInfo.medicalServicesInpatient.otherDetails.size(); index++) {
            InvoiceDocument.HospitalizationOtherDetail detail = invoiceDocument.specificInfo.medicalServicesInpatient.otherDetails
                    .get(index);
            if (detail == null) {
                continue;
            }

            String fieldPrefix = "specificInfo.medicalServicesInpatient.otherDetails[" + index + "]";
            validateTextMaxLength(result, "medical-list-field-format", fieldPrefix + ".serialNumber",
                    detail.serialNumber, 8, "住院其他明细序号长度不能超过 8");
            validateTextMaxLength(result, "medical-list-field-format", fieldPrefix + ".remark", detail.remark, 100,
                    "住院其他明细备注长度不能超过 100");
        }

        for (int index = 0; index < invoiceDocument.specificInfo.medicalServicesInpatient.feeDetails.size(); index++) {
            InvoiceDocument.MedicalFeeDetail detail = invoiceDocument.specificInfo.medicalServicesInpatient.feeDetails
                    .get(index);
            if (detail == null) {
                continue;
            }

            String fieldPrefix = "specificInfo.medicalServicesInpatient.feeDetails[" + index + "]";
            validateTextMaxLength(result, "medical-list-field-format",
                    fieldPrefix + ".hospitalizationChargesDetailedSerialNumber",
                    detail.hospitalizationChargesDetailedSerialNumber, 8, "住院收费明细序号长度不能超过 8");
            validateTextMaxLength(result, "medical-list-field-format",
                    fieldPrefix + ".hospitalInvoiceDetailsSerialNumber",
                    detail.hospitalInvoiceDetailsSerialNumber, 8, "住院发票明细序号长度不能超过 8");
            validateTextMaxLength(result, "medical-list-field-format", fieldPrefix + ".costDetails",
                    detail.costDetails, 100, "住院收费明细费用明细长度不能超过 100");
            validateTextMaxLength(result, "medical-list-field-format", fieldPrefix + ".meaUnits", detail.meaUnits, 300,
                    "住院收费明细单位长度不能超过 300");
            validateDecimalMaxPrecisionScale(result, "medical-list-field-format", fieldPrefix + ".amount", detail.amount,
                    18, 2, "住院收费明细金额必须符合 number(18,2)");
            validateDecimalMaxPrecisionScale(result, "medical-list-field-format", fieldPrefix + ".comTaxAm",
                    detail.comTaxAm, 18, 2, "住院收费明细税额必须符合 number(18,2)");
            validateDecimalMaxPrecisionScale(result, "medical-list-field-format", fieldPrefix + ".taxRate",
                    detail.taxRate, 16, 6, "住院收费明细税率必须符合 number(16,6)");
            validateTextMaxLength(result, "medical-list-field-format", fieldPrefix + ".miisCode", detail.miisCode, 50,
                    "住院收费明细贯标码长度不能超过 50");
            validateTextMaxLength(result, "medical-list-field-format", fieldPrefix + ".remark", detail.remark, 100,
                    "住院收费明细备注长度不能超过 100");
        }
    }

    private void validateMedicalInpatientFeeDetailQuantityLength(InvoiceDocument invoiceDocument, ValidationResult result,
            SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("medical-inpatient-fee-detail-quantity-length", invoiceDocument, sourceFormat, scope,
                executedRules)) {
            return;
        }

        for (int index = 0; index < invoiceDocument.specificInfo.medicalServicesInpatient.feeDetails.size(); index++) {
            InvoiceDocument.MedicalFeeDetail detail = invoiceDocument.specificInfo.medicalServicesInpatient.feeDetails
                    .get(index);
            if (detail == null) {
                continue;
            }

            validateTextMaxLength(result, "medical-inpatient-fee-detail-quantity-length",
                    "specificInfo.medicalServicesInpatient.feeDetails[" + index + "].quantityValueDisplay",
                    detail.quantityValueDisplay, 25, "住院收费明细数量原文长度不能超过 25");
        }
    }

    private void validateMedicalListSerialNumbers(InvoiceDocument invoiceDocument, ValidationResult result,
            SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("medical-list-serial-number-check", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }

        validateSequentialPositiveIntegerSerials(result,
                "specificInfo.medicalServiceOutpatient.provinceCustomElements",
                invoiceDocument.specificInfo.medicalServiceOutpatient.provinceCustomElements,
                entry -> entry.serialNumber,
                "serialNumber",
                "门诊省市自定义要素");
        validateSequentialPositiveIntegerSerials(result,
                "specificInfo.medicalServiceOutpatient.otherDetails",
                invoiceDocument.specificInfo.medicalServiceOutpatient.otherDetails,
                detail -> detail.detailSerialNumber,
                "detailSerialNumber",
                "门诊其他明细");
        validateSequentialPositiveIntegerSerials(result,
                "specificInfo.medicalServicesInpatient.provinceCustomElements",
                invoiceDocument.specificInfo.medicalServicesInpatient.provinceCustomElements,
                entry -> entry.serialNumber,
                "serialNumber",
                "住院省市自定义要素");
        validateSequentialPositiveIntegerSerials(result,
                "specificInfo.medicalServicesInpatient.invoiceDetails",
                invoiceDocument.specificInfo.medicalServicesInpatient.invoiceDetails,
                detail -> detail.serialNumber,
                "serialNumber",
                "住院发票明细");
        validateSequentialPositiveIntegerSerials(result,
                "specificInfo.medicalServicesInpatient.otherDetails",
                invoiceDocument.specificInfo.medicalServicesInpatient.otherDetails,
                detail -> detail.serialNumber,
                "serialNumber",
                "住院其他明细");
        validateSequentialPositiveIntegerSerials(result,
                "specificInfo.medicalServicesInpatient.feeDetails",
                invoiceDocument.specificInfo.medicalServicesInpatient.feeDetails,
                detail -> detail.hospitalizationChargesDetailedSerialNumber,
                "hospitalizationChargesDetailedSerialNumber",
                "住院收费明细");
        validatePositiveIntegerSerials(result,
                "specificInfo.medicalServicesInpatient.feeDetails",
                invoiceDocument.specificInfo.medicalServicesInpatient.feeDetails,
                detail -> detail.hospitalInvoiceDetailsSerialNumber,
                "hospitalInvoiceDetailsSerialNumber",
                "住院发票明细序号");
    }

    private void validateMedicalInpatientFeeDetailReference(InvoiceDocument invoiceDocument, ValidationResult result,
            SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("medical-inpatient-fee-detail-reference-match", invoiceDocument, sourceFormat, scope,
                executedRules)) {
            return;
        }

        Set<Integer> availableSerialNumbers = collectMedicalInpatientInvoiceDetailSerialNumbers(invoiceDocument);
        if (availableSerialNumbers.isEmpty()) {
            return;
        }

        for (int index = 0; index < invoiceDocument.specificInfo.medicalServicesInpatient.feeDetails.size(); index++) {
            InvoiceDocument.MedicalFeeDetail detail = invoiceDocument.specificInfo.medicalServicesInpatient.feeDetails.get(index);
            String rawSerialNumber = StringUtils.trimToEmpty(detail.hospitalInvoiceDetailsSerialNumber);
            if (StringUtils.isBlank(rawSerialNumber)) {
                continue;
            }

            Integer serialNumber = parseInteger(rawSerialNumber);
            if (serialNumber == null || serialNumber <= 0) {
                continue;
            }
            if (!availableSerialNumbers.contains(serialNumber)) {
                addFinding(result, "ERROR", "medical-inpatient-fee-detail-reference-match",
                        "specificInfo.medicalServicesInpatient.feeDetails[" + index
                                + "].hospitalInvoiceDetailsSerialNumber",
                        "住院收费明细中的住院发票明细序号未匹配到主票发票明细序号");
            }
        }
    }

    private void validateMedicalInpatientFeeDetailAmountMatch(InvoiceDocument invoiceDocument, ValidationResult result,
            SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("medical-inpatient-fee-detail-amount-match", invoiceDocument, sourceFormat, scope,
                executedRules)) {
            return;
        }

        Map<Integer, String> targetFieldPrefixes = new java.util.HashMap<>();
        Map<Integer, BigDecimal> targetAmounts = new java.util.HashMap<>();
        Map<Integer, BigDecimal> targetTaxAmounts = new java.util.HashMap<>();
        collectMedicalInpatientMainDetailValues(invoiceDocument, targetFieldPrefixes, targetAmounts, targetTaxAmounts);
        if (targetFieldPrefixes.isEmpty()) {
            return;
        }

        Map<Integer, BigDecimal> feeDetailAmountSums = new java.util.HashMap<>();
        Map<Integer, BigDecimal> feeDetailTaxSums = new java.util.HashMap<>();
        for (InvoiceDocument.MedicalFeeDetail detail : invoiceDocument.specificInfo.medicalServicesInpatient.feeDetails) {
            Integer serialNumber = parseInteger(detail.hospitalInvoiceDetailsSerialNumber);
            if (serialNumber == null || serialNumber <= 0) {
                continue;
            }
            if (detail.amount != null) {
                feeDetailAmountSums.merge(serialNumber, detail.amount, BigDecimal::add);
            }
            if (detail.comTaxAm != null) {
                feeDetailTaxSums.merge(serialNumber, detail.comTaxAm, BigDecimal::add);
            }
        }

        Set<Integer> referencedSerialNumbers = new HashSet<>();
        referencedSerialNumbers.addAll(feeDetailAmountSums.keySet());
        referencedSerialNumbers.addAll(feeDetailTaxSums.keySet());
        for (Integer serialNumber : referencedSerialNumbers) {
            String fieldPrefix = targetFieldPrefixes.get(serialNumber);
            if (StringUtils.isBlank(fieldPrefix)) {
                continue;
            }

            BigDecimal feeAmountSum = feeDetailAmountSums.get(serialNumber);
            BigDecimal targetAmount = targetAmounts.get(serialNumber);
            if (feeAmountSum != null && targetAmount != null
                    && feeAmountSum.subtract(targetAmount).abs().compareTo(CENT_TOLERANCE) > 0) {
                addFinding(result, "ERROR", "medical-inpatient-fee-detail-amount-match", fieldPrefix + ".amount",
                        "住院收费明细按住院发票明细序号汇总后的金额应与主票发票明细金额一致");
            }

            BigDecimal feeTaxSum = feeDetailTaxSums.get(serialNumber);
            BigDecimal targetTaxAmount = targetTaxAmounts.get(serialNumber);
            if (feeTaxSum != null && targetTaxAmount != null
                    && feeTaxSum.subtract(targetTaxAmount).abs().compareTo(CENT_TOLERANCE) > 0) {
                addFinding(result, "ERROR", "medical-inpatient-fee-detail-amount-match", fieldPrefix + ".taxAmount",
                        "住院收费明细按住院发票明细序号汇总后的税额应与主票发票明细税额一致");
            }
        }
    }

    private void validateMedicalInvoiceDetailSumMatch(InvoiceDocument invoiceDocument, ValidationResult result,
            SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        validateMedicalInvoiceDetailAmountSumMatch(invoiceDocument, result, sourceFormat, scope, executedRules);
        validateMedicalInvoiceDetailTaxSumMatch(invoiceDocument, result, sourceFormat, scope, executedRules);
    }

    private void validateMedicalInvoiceDetailAmountSumMatch(InvoiceDocument invoiceDocument, ValidationResult result,
            SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("medical-invoice-detail-amount-sum-match", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }

        if (!invoiceDocument.specificInfo.medicalServiceOutpatient.invoiceDetails.isEmpty()) {
            validateMedicalInvoiceDetailAmountTotal(invoiceDocument, result,
                    invoiceDocument.specificInfo.medicalServiceOutpatient.invoiceDetails.stream()
                            .map(detail -> detail.amount)
                            .filter(Objects::nonNull)
                            .reduce(BigDecimal.ZERO, BigDecimal::add));
        }
        if (!invoiceDocument.specificInfo.medicalServicesInpatient.invoiceDetails.isEmpty()) {
            validateMedicalInvoiceDetailAmountTotal(invoiceDocument, result,
                    invoiceDocument.specificInfo.medicalServicesInpatient.invoiceDetails.stream()
                            .map(detail -> detail.amount)
                            .filter(Objects::nonNull)
                            .reduce(BigDecimal.ZERO, BigDecimal::add));
        }
    }

    private void validateMedicalInvoiceDetailTaxSumMatch(InvoiceDocument invoiceDocument, ValidationResult result,
            SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("medical-invoice-detail-tax-sum-match", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }

        if (!invoiceDocument.specificInfo.medicalServiceOutpatient.invoiceDetails.isEmpty()) {
            validateMedicalInvoiceDetailTaxTotal(invoiceDocument, result,
                    invoiceDocument.specificInfo.medicalServiceOutpatient.invoiceDetails.stream()
                            .map(detail -> detail.taxAmount)
                            .filter(Objects::nonNull)
                            .reduce(BigDecimal.ZERO, BigDecimal::add));
        }
        if (!invoiceDocument.specificInfo.medicalServicesInpatient.invoiceDetails.isEmpty()) {
            validateMedicalInvoiceDetailTaxTotal(invoiceDocument, result,
                    invoiceDocument.specificInfo.medicalServicesInpatient.invoiceDetails.stream()
                            .map(detail -> detail.taxAmount)
                            .filter(Objects::nonNull)
                            .reduce(BigDecimal.ZERO, BigDecimal::add));
        }
    }

    private void validateTaxIdFormat(InvoiceDocument invoiceDocument, ValidationResult result, SourceFormat sourceFormat,
            ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("tax-id-format", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }
        validateTaxIdValue(invoiceDocument.seller.taxId, "seller.taxId", result);
        validateTaxIdValue(invoiceDocument.buyer.taxId, "buyer.taxId", result);
    }

    private void validatePlatformNumberFieldLength(InvoiceDocument invoiceDocument, ValidationResult result,
            SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("platform-number-field-length", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }
        validateTextMaxLength(result, "platform-number-field-length", "documentInfo.platformNumber",
                invoiceDocument.documentInfo.platformNumber, 20, "平台编号长度不能超过 20");
    }

    private void validateNaturalPersonBuyer(InvoiceDocument invoiceDocument, ValidationResult result, SourceFormat sourceFormat,
            ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("natural-person-buyer-name-suffix", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }
        if (StringUtils.isBlank(invoiceDocument.buyer.name)
                || (!invoiceDocument.buyer.name.endsWith("（个人）") && !invoiceDocument.buyer.name.endsWith("(个人)"))) {
            addFinding(result, "ERROR", "natural-person-buyer-name-suffix", "buyer.name",
                    "自然人购买方名称应以（个人）结尾");
        }
    }

    private void validatePartyContactFieldLength(InvoiceDocument invoiceDocument, ValidationResult result,
            SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("party-contact-field-length", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }

        validateTextMaxLength(result, "party-contact-field-length", "seller.name", invoiceDocument.seller.name, 300,
                "销售方名称长度不能超过 300");
        validateTextMaxLength(result, "party-contact-field-length", "seller.address", invoiceDocument.seller.address, 300,
                "销售方地址长度不能超过 300");
        validateTextMaxLength(result, "party-contact-field-length", "seller.phone", invoiceDocument.seller.phone, 60,
                "销售方电话长度不能超过 60");
        validateTextMaxLength(result, "party-contact-field-length", "seller.bankName", invoiceDocument.seller.bankName, 120,
                "销售方开户行长度不能超过 120");
        validateTextMaxLength(result, "party-contact-field-length", "seller.bankAccount",
                invoiceDocument.seller.bankAccount, 50, "销售方账号长度不能超过 50");
        validateTextMaxLength(result, "party-contact-field-length", "buyer.name", invoiceDocument.buyer.name, 300,
                "购买方名称长度不能超过 300");
        validateTextMaxLength(result, "party-contact-field-length", "buyer.address", invoiceDocument.buyer.address, 300,
                "购买方地址长度不能超过 300");
        validateTextMaxLength(result, "party-contact-field-length", "buyer.phone", invoiceDocument.buyer.phone, 60,
                "购买方电话长度不能超过 60");
        validateTextMaxLength(result, "party-contact-field-length", "buyer.bankName", invoiceDocument.buyer.bankName, 120,
                "购买方开户行长度不能超过 120");
        validateTextMaxLength(result, "party-contact-field-length", "buyer.bankAccount",
                invoiceDocument.buyer.bankAccount, 50, "购买方账号长度不能超过 50");
    }

    private void validatePaymentInfoRemark(InvoiceDocument invoiceDocument, ValidationResult result, SourceFormat sourceFormat,
            ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("payment-info-remark-rule", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }

        validatePaymentInfoPair(invoiceDocument.remarks.paymentChannel, invoiceDocument.remarks.transactionNumber,
                "remarks", result);

        for (int index = 0; index < invoiceDocument.additionalInfo.transactionRecords.size(); index++) {
            InvoiceDocument.TransactionRecord record = invoiceDocument.additionalInfo.transactionRecords.get(index);
            validatePaymentInfoPair(record.paymentChannel, record.transactionNumber,
                    "additionalInfo.transactionRecords[" + index + "]", result);
        }
    }

    private void validateBankInfoRemark(InvoiceDocument invoiceDocument, GenerationComplianceContext generationContext,
            ValidationResult result, SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("bank-info-remark-rule", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }

        for (int index = 0; index < invoiceDocument.remarks.bankInfos.size(); index++) {
            InvoiceDocument.BankInfo bankInfo = invoiceDocument.remarks.bankInfos.get(index);
            if (StringUtils.isBlank(bankInfo.party)) {
                addFinding(result, "WARN", "bank-info-remark-rule", "remarks.bankInfos[" + index + "].party",
                        "备注中的银行信息应明确标注属于购方还是销方");
            }
            if (StringUtils.isBlank(bankInfo.bankName) || StringUtils.isBlank(bankInfo.bankAccount)) {
                addFinding(result, "WARN", "bank-info-remark-rule", "remarks.bankInfos[" + index + "]",
                        "备注中的银行信息应同时包含开户银行和账号");
            }
        }

        if (scope != ValidationScope.FULL_COMPLIANCE || generationContext == null) {
            return;
        }

        validateRequiredBankInfoForFlag(invoiceDocument, generationContext.flags.showBuyerBankInfoFlag, "buyer", result);
        validateRequiredBankInfoForFlag(invoiceDocument, generationContext.flags.showSellerBankInfoFlag, "seller", result);
    }

    private void validateRemarkCoreFieldLength(InvoiceDocument invoiceDocument, ValidationResult result,
            SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("remark-core-field-length", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }

        validateTextMaxLength(result, "remark-core-field-length", "remarks.remark", invoiceDocument.remarks.remark, 450,
                "备注长度不能超过 450");
        validateTextMaxLength(result, "remark-core-field-length", "remarks.payee", invoiceDocument.remarks.payee, 150,
                "收款人姓名长度不能超过 150");
        validateTextMaxLength(result, "remark-core-field-length", "remarks.reviewer", invoiceDocument.remarks.reviewer, 75,
                "复核人姓名长度不能超过 75");
        validateTextMaxLength(result, "remark-core-field-length", "remarks.drawer", invoiceDocument.remarks.drawer, 300,
                "开票人长度不能超过 300");
    }

    private void validateRemarkLayout(InvoiceDocument invoiceDocument, GenerationComplianceContext generationContext,
            ValidationResult result, SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("remark-layout-order-rule", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }

        String remarkText = StringUtils.trimToEmpty(invoiceDocument.remarks.remark);
        boolean requiresPaymentLine = hasPaymentInfo(invoiceDocument);
        boolean requiresPayeeReviewerLine = StringUtils.isNotBlank(invoiceDocument.remarks.payee)
                && StringUtils.isNotBlank(invoiceDocument.remarks.reviewer);
        boolean requiresBuyerBankLine = shouldDisplayBankInfo(generationContext, "buyer");
        boolean requiresSellerBankLine = shouldDisplayBankInfo(generationContext, "seller");

        if (StringUtils.isBlank(remarkText)) {
            if (scope == ValidationScope.DOCUMENT_ONLY && generationContext == null) {
                return;
            }
            if (requiresPaymentLine || requiresPayeeReviewerLine || requiresBuyerBankLine || requiresSellerBankLine) {
                addFinding(result, "WARN", "remark-layout-order-rule", "remarks.remark",
                        "备注栏缺少版式规则要求的结构化内容");
            }
            return;
        }

        List<String> lines = splitRemarkLines(remarkText);
        int buyerBankLine = findRemarkLineIndex(lines, this::containsBuyerBankMarker);
        int sellerBankLine = findRemarkLineIndex(lines, this::containsSellerBankMarker);
        int payeeReviewerLine = findRemarkLineIndex(lines, this::containsPayeeReviewerMarker);
        int paymentLine = findRemarkLineIndex(lines, this::containsPaymentMarker);

        if (requiresBuyerBankLine && buyerBankLine < 0) {
            addFinding(result, "WARN", "remark-layout-order-rule", "remarks.remark",
                    "当购方银行信息展示标志为 Y 时，备注栏应展示购方开户银行和账号");
        }
        if (requiresSellerBankLine && sellerBankLine < 0) {
            addFinding(result, "WARN", "remark-layout-order-rule", "remarks.remark",
                    "当销方银行信息展示标志为 Y 时，备注栏应展示销方开户银行和账号");
        }
        if (requiresPayeeReviewerLine && payeeReviewerLine < 0) {
            addFinding(result, "WARN", "remark-layout-order-rule", "remarks.remark",
                    "备注栏应同时展示收款人和复核人");
        }
        if (requiresPaymentLine && paymentLine < 0) {
            addFinding(result, "WARN", "remark-layout-order-rule", "remarks.remark",
                    "备注栏应展示支付渠道和交易单号");
        }

        if (buyerBankLine >= 0) {
            validateRemarkBankLine(result, lines.get(buyerBankLine), "buyer");
        }
        if (sellerBankLine >= 0) {
            validateRemarkBankLine(result, lines.get(sellerBankLine), "seller");
        }
        if (payeeReviewerLine >= 0 && containsAny(lines.get(payeeReviewerLine),
                "支付渠道", "交易单号", "购方开户银行", "销方开户银行")) {
            addFinding(result, "WARN", "remark-layout-order-rule", "remarks.remark",
                    "收款人和复核人应单独占一行展示");
        }
        if (paymentLine >= 0 && containsAny(lines.get(paymentLine),
                "收款人", "复核人", "购方开户银行", "销方开户银行")) {
            addFinding(result, "WARN", "remark-layout-order-rule", "remarks.remark",
                    "支付信息应单独占一行展示");
        }

        if (buyerBankLine >= 0 && sellerBankLine >= 0 && buyerBankLine > sellerBankLine) {
            addFinding(result, "WARN", "remark-layout-order-rule", "remarks.remark",
                    "备注栏中购方银行信息应排在销方银行信息之前");
        }
        if (payeeReviewerLine >= 0
                && ((buyerBankLine >= 0 && buyerBankLine > payeeReviewerLine)
                        || (sellerBankLine >= 0 && sellerBankLine > payeeReviewerLine))) {
            addFinding(result, "WARN", "remark-layout-order-rule", "remarks.remark",
                    "备注栏中的银行信息应排在收款人/复核人之前");
        }
        if (paymentLine >= 0) {
            if ((buyerBankLine >= 0 && buyerBankLine > paymentLine)
                    || (sellerBankLine >= 0 && sellerBankLine > paymentLine)
                    || (payeeReviewerLine >= 0 && payeeReviewerLine > paymentLine)) {
                addFinding(result, "WARN", "remark-layout-order-rule", "remarks.remark",
                        "备注栏中的支付信息应排在银行信息和收款人/复核人之后");
            }
            if (paymentLine != lines.size() - 1) {
                addFinding(result, "WARN", "remark-layout-order-rule", "remarks.remark",
                        "支付信息应展示在备注栏最后一行");
            }
        }
    }

    private void validateLabelRule(InvoiceDocument invoiceDocument, ValidationResult result, SourceFormat sourceFormat,
            ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("label-rule", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }

        String label = StringUtils.trimToEmpty(invoiceDocument.documentInfo.label);
        for (SpecAssetModels.InvoiceTypeDefinition invoiceType : specCatalog.getInvoiceTypes()) {
            if (!"specific".equalsIgnoreCase(invoiceType.category)
                    || (StringUtils.isBlank(invoiceType.tagText) && !invoiceType.hiddenLabel)) {
                continue;
            }

            boolean profileIndicatesType = sourceFormat == SourceFormat.PDF
                    && specCatalog.pdfProfileMatchesInvoiceType(invoiceDocument.parseMetadata.matchedTemplateId, invoiceType.code);
            boolean hasSpecificTypeData = hasSpecificTypeData(invoiceDocument, invoiceType) || profileIndicatesType;
            boolean labelMatches = labelMatchesInvoiceType(label, invoiceType);

            if (invoiceType.hiddenLabel) {
                if (labelMatches) {
                    addFinding(result, "WARN", "label-rule", "documentInfo.label",
                            "特定要素 " + invoiceType.name + " 属于隐性标签，不应展示在票面上");
                }
                continue;
            }

            if (requiresVisibleLabel(invoiceDocument, invoiceType) && hasSpecificTypeData && !labelMatches) {
                addFinding(result, "WARN", "label-rule", "documentInfo.label",
                        "特定要素 " + invoiceType.name + " 应展示标签 " + invoiceType.tagText);
            }

            if (sourceFormat != SourceFormat.PDF && !hasSpecificTypeData && labelMatches) {
                addFinding(result, "WARN", "label-rule", "documentInfo.label",
                        "票面已出现标签 " + invoiceType.tagText + "，但未找到对应的特定要素数据");
            }

            if ("differential_taxation".equals(invoiceType.code)
                    && labelMatches
                    && !containsAny(label, "差额开票", "全额开票")) {
                addFinding(result, "WARN", "label-rule", "documentInfo.label",
                        "差额征税标签应包含“全额开票”或“差额开票”");
            }
        }
    }

    private void validateSpecificElementTypeMatch(InvoiceDocument invoiceDocument, ValidationResult result,
            SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("specific-element-type-match", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }

        String referenceText = buildSpecificElementReferenceText(invoiceDocument);
        for (SpecAssetModels.InvoiceTypeDefinition invoiceType : specCatalog.getInvoiceTypes()) {
            if (!"specific".equalsIgnoreCase(invoiceType.category) || !supportsSpecificTypeDataDetection(invoiceType)) {
                continue;
            }

            boolean hasSpecificTypeData = hasSpecificTypeData(invoiceDocument, invoiceType);
            boolean hasSpecificTypePresentation = hasSpecificTypePresentation(referenceText, invoiceType);

            if (hasSpecificTypeData && requiresSpecificTypePresentation(invoiceType) && !hasSpecificTypePresentation) {
                addFinding(result, "ERROR", "specific-element-type-match",
                        requiresVisibleLabel(invoiceDocument, invoiceType) ? "documentInfo.label" : "documentInfo.title",
                        "已存在特定要素 " + invoiceType.name + "，但缺少预期的票面标签或标题标识");
            }

            if (sourceFormat != SourceFormat.PDF
                    && !invoiceType.hiddenLabel
                    && !hasSpecificTypeData
                    && hasSpecificTypePresentation) {
                addFinding(result, "ERROR", "specific-element-type-match", "specificInfo.raw",
                        "票面标签或标题已指向特定要素 " + invoiceType.name
                                + "，但未找到匹配的特定要素节点");
            }
        }
    }

    private void validateDifferentialTaxation(InvoiceDocument invoiceDocument, ValidationResult result, SourceFormat sourceFormat,
            ValidationScope scope, Set<String> executedRules) {
        boolean singleLineRule = beginRule("differential-tax-single-line-only", invoiceDocument, sourceFormat, scope,
                executedRules);
        boolean taxFormulaRule = beginRule("differential-tax-line-tax-formula", invoiceDocument, sourceFormat, scope,
                executedRules);

        if (singleLineRule && invoiceDocument.lineItems.size() > 1) {
            addFinding(result, "ERROR", "differential-tax-single-line-only", "lineItems",
                    "差额征税发票只能包含一行明细");
        }
        if (!taxFormulaRule
                || invoiceDocument.specificInfo.differentialTaxation.salesIncludingTax == null
                || invoiceDocument.specificInfo.differentialTaxation.deduction == null
                || invoiceDocument.lineItems.isEmpty()) {
            return;
        }

        InvoiceDocument.LineItem lineItem = invoiceDocument.lineItems.get(0);
        if (lineItem.taxRate == null || lineItem.taxAmount == null) {
            return;
        }

        BigDecimal effectiveDeduction = usesDeductionInDifferentialTaxCalculation(invoiceDocument)
                ? invoiceDocument.specificInfo.differentialTaxation.deduction
                : BigDecimal.ZERO;
        BigDecimal expectedTaxAmount = calculateDifferentialExpectedTaxAmount(
                invoiceDocument.specificInfo.differentialTaxation.salesIncludingTax,
                effectiveDeduction,
                lineItem.taxRate);
        BigDecimal actualTaxAmount = isRedInvoice(invoiceDocument) ? lineItem.taxAmount.abs() : lineItem.taxAmount;
        BigDecimal diff = expectedTaxAmount.subtract(actualTaxAmount).abs();
        BigDecimal tolerance = isRedInvoice(invoiceDocument) ? LINE_TAX_TOLERANCE : LINE_TAX_FORMULA_TOLERANCE;
        if (diff.compareTo(tolerance) > 0) {
            addFinding(result, "WARN", "differential-tax-line-tax-formula", "lineItems[0].taxAmount",
                    "差额征税场景下，首行税额应与含税销售额、扣除额和税率反算结果一致");
        }
    }

    private void validateRedInvoice(InvoiceDocument invoiceDocument, ValidationResult result, SourceFormat sourceFormat,
            ValidationScope scope, Set<String> executedRules) {
        boolean redCoreFieldsRule = beginRule("red-invoice-core-fields", invoiceDocument, sourceFormat, scope, executedRules);
        boolean redFieldLengthRule = beginRule("red-invoice-field-length", invoiceDocument, sourceFormat, scope,
                executedRules);
        boolean redNegativeAmountRule = beginRule("red-invoice-negative-amount", invoiceDocument, sourceFormat, scope,
                executedRules);

        if (redCoreFieldsRule && (StringUtils.isBlank(invoiceDocument.specificInfo.redEInvoice.originalInvoiceCode)
                || StringUtils.isBlank(invoiceDocument.specificInfo.redEInvoice.creditNoteNumber))) {
            addFinding(result, "ERROR", "red-invoice-core-fields", "specificInfo.redEInvoice",
                    "红字发票核心字段不完整");
        }

        if (redFieldLengthRule) {
            validateTextMaxLength(result, "red-invoice-field-length", "specificInfo.redEInvoice.originalInvoiceCode",
                    invoiceDocument.specificInfo.redEInvoice.originalInvoiceCode, 20,
                    "被红冲蓝字数电发票号码长度不能超过 20");
            validateTextMaxLength(result, "red-invoice-field-length", "specificInfo.redEInvoice.creditNoteNumber",
                    invoiceDocument.specificInfo.redEInvoice.creditNoteNumber, 20,
                    "红字发票信息确认单编号长度不能超过 20");
        }

        if (!redNegativeAmountRule) {
            return;
        }
        if (invoiceDocument.totals.amountExcludingTax != null
                && invoiceDocument.totals.amountExcludingTax.compareTo(BigDecimal.ZERO) >= 0) {
            addFinding(result, "ERROR", "red-invoice-negative-amount", "totals.amountExcludingTax",
                    "红字发票金额合计必须小于 0");
        }
        if (invoiceDocument.totals.taxAmount != null && invoiceDocument.totals.taxAmount.compareTo(BigDecimal.ZERO) >= 0) {
            addFinding(result, "ERROR", "red-invoice-negative-amount", "totals.taxAmount",
                    "红字发票税额合计必须小于 0");
        }
        if (invoiceDocument.totals.amountIncludingTax != null
                && invoiceDocument.totals.amountIncludingTax.compareTo(BigDecimal.ZERO) >= 0) {
            addFinding(result, "ERROR", "red-invoice-negative-amount", "totals.amountIncludingTax",
                    "红字发票价税合计必须小于 0");
        }
        for (int index = 0; index < invoiceDocument.lineItems.size(); index++) {
            InvoiceDocument.LineItem lineItem = invoiceDocument.lineItems.get(index);
            if (lineItem.amount != null && lineItem.amount.compareTo(BigDecimal.ZERO) >= 0) {
                addFinding(result, "ERROR", "red-invoice-negative-amount", "lineItems[" + index + "].amount",
                        "红字发票明细金额必须小于 0");
            }
            if (lineItem.taxAmount != null && lineItem.taxAmount.compareTo(BigDecimal.ZERO) >= 0) {
                addFinding(result, "ERROR", "red-invoice-negative-amount", "lineItems[" + index + "].taxAmount",
                        "红字发票明细税额必须小于 0");
            }
        }
    }

    private void validateVehicleAndVesselTax(InvoiceDocument invoiceDocument, ValidationResult result, SourceFormat sourceFormat,
            ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("vehicle-vessel-tax-total-balance", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }
        InvoiceDocument.TaxationOfVehicleAndVesselUseTax taxation = invoiceDocument.specificInfo.taxationOfVehicleAndVesselUseTax;
        if (taxation.amount == null || taxation.lateFeeAmount == null || taxation.totalAmount == null) {
            return;
        }
        BigDecimal diff = taxation.amount.add(taxation.lateFeeAmount).subtract(taxation.totalAmount).abs();
        if (diff.compareTo(CENT_TOLERANCE) > 0) {
            addFinding(result, "ERROR", "vehicle-vessel-tax-total-balance",
                    "specificInfo.taxationOfVehicleAndVesselUseTax.totalAmount",
                    "代收车船税金额与滞纳金金额之和应等于金额合计");
        }
    }

    private void validateConstructionServiceFieldFormat(InvoiceDocument invoiceDocument, ValidationResult result,
            SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("construction-service-field-format", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }

        InvoiceDocument.ConstructionServices constructionServices = invoiceDocument.specificInfo.constructionServices;
        validateTextMaxLength(result, "construction-service-field-format",
                "specificInfo.constructionServices.occurredSite",
                constructionServices.occurredSite, 120, "建筑服务发生地长度不能超过 120");
        validateTextMaxLength(result, "construction-service-field-format",
                "specificInfo.constructionServices.itemName",
                constructionServices.itemName, 80, "建筑项目名称长度不能超过 80");
        validateTextMaxLength(result, "construction-service-field-format",
                "specificInfo.constructionServices.landValueAddedTaxProjectNumber",
                constructionServices.landValueAddedTaxProjectNumber, 16, "建筑服务土地增值税项目编号长度不能超过 16");
        validateTextMaxLength(result, "construction-service-field-format",
                "specificInfo.constructionServices.crossRegionIdentifier",
                constructionServices.crossRegionIdentifier, 1, "建筑服务跨地（市）标志长度不能超过 1");
        for (int index = 0; index < constructionServices.details.size(); index++) {
            InvoiceDocument.ConstructionServiceDetail detail = constructionServices.details.get(index);
            String lineNumber = "第" + (index + 1) + "条建筑服务明细";
            validateTextMaxLength(result, "construction-service-field-format",
                    "specificInfo.constructionServices.details.occurredSite",
                    detail.occurredSite, 120, lineNumber + "的发生地长度不能超过 120");
            validateTextMaxLength(result, "construction-service-field-format",
                    "specificInfo.constructionServices.details.itemName",
                    detail.itemName, 80, lineNumber + "的项目名称长度不能超过 80");
        }
    }

    private void validateRealEstateSale(InvoiceDocument invoiceDocument, ValidationResult result, SourceFormat sourceFormat,
            ValidationScope scope, Set<String> executedRules) {
        validateRealEstateSaleFieldFormat(invoiceDocument, result, sourceFormat, scope, executedRules);
        validateRealEstateSaleApprovedTaxPriceRequiredFields(invoiceDocument, result, sourceFormat, scope,
                executedRules);
    }

    private void validateRealEstateLease(InvoiceDocument invoiceDocument, ValidationResult result,
            SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("real-estate-lease-field-format", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }

        InvoiceDocument.RealEstateLease realEstateLease = invoiceDocument.specificInfo.realEstateLease;
        validateTextMaxLength(result,
                "real-estate-lease-field-format",
                "specificInfo.realEstateLease.realEstateWarrantNumber",
                realEstateLease.realEstateWarrantNumber,
                28,
                "不动产租赁产权证书号码长度不能超过 28");
        validateTextMaxLength(result,
                "real-estate-lease-field-format",
                "specificInfo.realEstateLease.realEstateAddress",
                realEstateLease.realEstateAddress,
                120,
                "不动产租赁不动产地址长度不能超过 120");
        validateTextMaxLength(result,
                "real-estate-lease-field-format",
                "specificInfo.realEstateLease.leaseTermBeginsAndEnds",
                realEstateLease.leaseTermBeginsAndEnds,
                40,
                "不动产租赁租赁期起止长度不能超过 40");
        validateRealEstateLeaseTermFormat(result,
                "specificInfo.realEstateLease.leaseTermBeginsAndEnds",
                realEstateLease.leaseTermBeginsAndEnds);
        validateTextMaxLength(result,
                "real-estate-lease-field-format",
                "specificInfo.realEstateLease.crossRegionIdentifier",
                realEstateLease.crossRegionIdentifier,
                1,
                "不动产租赁跨地（市）标志长度不能超过 1");
    }

    private void validateRealEstateSaleFieldFormat(InvoiceDocument invoiceDocument, ValidationResult result,
            SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("real-estate-sale-field-format", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }

        InvoiceDocument.RealEstateSales realEstateSales = invoiceDocument.specificInfo.realEstateSales;
        validateTextMaxLength(result,
                "real-estate-sale-field-format",
                "specificInfo.realEstateSales.realEstateWarrantNumber",
                realEstateSales.realEstateWarrantNumber,
                28,
                "不动产销售产权证书号码长度不能超过 28");
        validateTextMaxLength(result,
                "real-estate-sale-field-format",
                "specificInfo.realEstateSales.realEstateAddress",
                realEstateSales.realEstateAddress,
                120,
                "不动产销售不动产地址长度不能超过 120");
        validateTextMaxLength(result,
                "real-estate-sale-field-format",
                "specificInfo.realEstateSales.realEstateUnitNumber",
                realEstateSales.realEstateUnitNumber,
                28,
                "不动产销售不动产单元编码长度不能超过 28");
        validateDecimalMaxPrecisionScale(result,
                "real-estate-sale-field-format",
                "specificInfo.realEstateSales.actualTransactionAmountIncludingTax",
                realEstateSales.actualTransactionAmountIncludingTax,
                18,
                2,
                "不动产销售房屋实际成交含税金额必须符合 number(18,2)");
        validateTextMaxLength(result,
                "real-estate-sale-field-format",
                "specificInfo.realEstateSales.landValueAddedTaxProjectNumber",
                realEstateSales.landValueAddedTaxProjectNumber,
                16,
                "不动产销售土地增值税项目编号长度不能超过 16");
        validateTextMaxLength(result,
                "real-estate-sale-field-format",
                "specificInfo.realEstateSales.crossRegionIdentifier",
                realEstateSales.crossRegionIdentifier,
                1,
                "不动产销售跨地（市）标志长度不能超过 1");
        validateDecimalMaxPrecisionScale(result,
                "real-estate-sale-field-format",
                "specificInfo.realEstateSales.approvedTaxPrice",
                realEstateSales.approvedTaxPrice,
                18,
                2,
                "不动产销售核定计税价格必须符合 number(18,2)");
    }

    private void validateRealEstateSaleApprovedTaxPriceRequiredFields(InvoiceDocument invoiceDocument,
            ValidationResult result, SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("real-estate-sale-approved-tax-price-required-fields", invoiceDocument, sourceFormat, scope,
                executedRules)) {
            return;
        }
        InvoiceDocument.RealEstateSales realEstateSales = invoiceDocument.specificInfo.realEstateSales;
        if (realEstateSales.approvedTaxPrice == null) {
            return;
        }
        if (realEstateSales.actualTransactionAmountIncludingTax == null) {
            addFinding(result, "ERROR", "real-estate-sale-approved-tax-price-required-fields",
                    "specificInfo.realEstateSales.actualTransactionAmountIncludingTax",
                    "不动产销售服务按核定计税价格征税时，实际成交含税金额不能为空");
        }
    }

    private void validateQrInfo(InvoiceDocument invoiceDocument, ValidationResult result, SourceFormat sourceFormat,
            ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("qr-core-fields", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }
        // 这里只校验“当前路径下应当可见”的核心二维码字段，不对不可见字段误报缺失。
        InvoiceDocument.QrInfo qrInfo = invoiceDocument.documentInfo.qrInfo;
        if (isVisibleQrFieldMissing(invoiceDocument, "documentInfo.qrInfo.version", sourceFormat, qrInfo.version)
                || isVisibleQrFieldMissing(invoiceDocument, "documentInfo.qrInfo.invoiceTypeCode", sourceFormat,
                        qrInfo.invoiceTypeCode)
                || isVisibleQrFieldMissing(invoiceDocument, "documentInfo.qrInfo.invoiceNumber", sourceFormat,
                        qrInfo.invoiceNumber)
                || isVisibleQrFieldMissing(invoiceDocument, "documentInfo.qrInfo.amountIncludingTax", sourceFormat,
                        qrInfo.amountIncludingTax)
                || isVisibleQrFieldMissing(invoiceDocument, "documentInfo.qrInfo.issueDate", sourceFormat,
                        qrInfo.issueDate)
                || isVisibleQrFieldMissing(invoiceDocument, "documentInfo.qrInfo.crc", sourceFormat, qrInfo.crc)) {
            addFinding(result, "WARN", "qr-core-fields", "documentInfo.qrInfo", "二维码核心字段不完整");
        }
    }

    private void validateQrCrcFormat(InvoiceDocument invoiceDocument, ValidationResult result, SourceFormat sourceFormat,
            ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("qr-crc-format", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }

        InvoiceDocument.QrInfo qrInfo = invoiceDocument.documentInfo.qrInfo;
        // CRC 规则只在字段可见时生效；XML 子集路径和 OFD 文本降级路径不会被强制要求提供 CRC。
        if (!isQrFieldVisible(invoiceDocument, "documentInfo.qrInfo.crc", sourceFormat)) {
            return;
        }
        if (StringUtils.isBlank(qrInfo.crc)) {
            return;
        }
        if (!QrSupport.isCrcFormatValid(qrInfo.crc)) {
            addFinding(result, "WARN", "qr-crc-format", "documentInfo.qrInfo.crc",
                    "二维码 CRC 必须为 4 位十六进制字符");
            return;
        }

        String expectedCrc = QrSupport.computePayloadCrc(qrInfo.rawPayload);
        if (StringUtils.isBlank(expectedCrc)) {
            return;
        }
        if (!StringUtils.equalsIgnoreCase(qrInfo.crc, expectedCrc)) {
            addFinding(result, "WARN", "qr-crc-format", "documentInfo.qrInfo.crc",
                    resolveQrCrcMismatchMessage(invoiceDocument, qrInfo));
        }
    }

    private String resolveQrCrcMismatchMessage(InvoiceDocument invoiceDocument, InvoiceDocument.QrInfo qrInfo) {
        return specCatalog.findQrCrcEvidence(
                invoiceDocument.parseMetadata.fileName,
                qrInfo.rawPayload,
                qrInfo.crc,
                qrInfo.invoiceTypeCode)
                .filter(entry -> "pending".equalsIgnoreCase(entry.evidenceStatus))
                .map(entry -> "二维码 CRC 与解码主串计算结果不一致；当前样本 CRC 算法规格证据待补，暂不据此调整实现")
                .orElse("二维码 CRC 与解码主串计算结果不一致");
    }

    private void validateFullComplianceContext(GenerationComplianceContext generationContext, ValidationResult result,
            InvoiceDocument invoiceDocument, SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (scope != ValidationScope.FULL_COMPLIANCE) {
            return;
        }
        if (!beginRule("generation-context-presence", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }
        if (generationContext == null) {
            addFinding(result, "WARN", "generation-context-presence", "generationContext",
                    "已请求 FULL_COMPLIANCE 校验，但缺少 generationContext");
            return;
        }

        validateDifferentialTaxationFullCompliance(generationContext, result, invoiceDocument, sourceFormat, scope, executedRules);
        validateRedInvoiceConfirmationMatch(generationContext, result, invoiceDocument, sourceFormat, scope, executedRules);
    }

    private void validateDifferentialTaxationFullCompliance(GenerationComplianceContext generationContext, ValidationResult result,
            InvoiceDocument invoiceDocument, SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("differential-tax-required-fields", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }

        boolean hasTypeCode = StringUtils.isNotBlank(generationContext.differentialTaxationTypeCode);
        boolean hasDeduction = invoiceDocument.specificInfo.differentialTaxation.deduction != null;
        if (hasTypeCode && hasDeduction) {
            return;
        }

        if (!hasTypeCode) {
            addFinding(result, "ERROR", "differential-tax-required-fields",
                    "generationContext.differentialTaxationTypeCode",
                    "FULL_COMPLIANCE 校验时，差额征税类型代码不能为空");
        }
        if (!hasDeduction) {
            addFinding(result, "ERROR", "differential-tax-required-fields",
                    "specificInfo.differentialTaxation.deduction",
                    "FULL_COMPLIANCE 校验时，差额征税扣除额不能为空");
        }
    }

    private void validateRedInvoiceConfirmationMatch(GenerationComplianceContext generationContext, ValidationResult result,
            InvoiceDocument invoiceDocument, SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("red-invoice-confirmation-match", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }

        GenerationComplianceContext.RedInvoiceContext redInvoiceContext = generationContext.redInvoiceContext;
        if (!hasRedInvoiceConfirmationContext(redInvoiceContext)) {
            addFinding(result, "ERROR", "red-invoice-confirmation-match", "generationContext.redInvoiceContext",
                    "FULL_COMPLIANCE 校验红字发票时，必须提供红字确认单上下文");
            return;
        }

        if (StringUtils.isBlank(redInvoiceContext.originalBlueInvoiceNumber)) {
            addFinding(result, "ERROR", "red-invoice-confirmation-match",
                    "generationContext.redInvoiceContext.originalBlueInvoiceNumber",
                    "FULL_COMPLIANCE 校验红字发票时，对应蓝字发票号码不能为空");
        }
        if (StringUtils.isBlank(redInvoiceContext.creditNoteNumber)) {
            addFinding(result, "ERROR", "red-invoice-confirmation-match",
                    "generationContext.redInvoiceContext.creditNoteNumber",
                    "FULL_COMPLIANCE 校验红字发票时，红字确认单编号不能为空");
        }

        compareRequiredText(result, "red-invoice-confirmation-match", "specificInfo.redEInvoice.originalInvoiceCode",
                invoiceDocument.specificInfo.redEInvoice.originalInvoiceCode,
                redInvoiceContext.originalBlueInvoiceNumber, "对应蓝字发票号码");
        compareRequiredText(result, "red-invoice-confirmation-match", "specificInfo.redEInvoice.creditNoteNumber",
                invoiceDocument.specificInfo.redEInvoice.creditNoteNumber,
                redInvoiceContext.creditNoteNumber, "红字确认单编号");
        compareOptionalText(result, "red-invoice-confirmation-match", "specificInfo.redEInvoice.creditNoteUuid",
                invoiceDocument.specificInfo.redEInvoice.creditNoteUuid,
                redInvoiceContext.creditNoteUuid, "红字确认单 UUID");
        validateRedInvoiceConfirmationState(result, redInvoiceContext);

        GenerationComplianceContext.ConfirmationSummary summary = redInvoiceContext.confirmationSummary;
        if (!hasRedInvoiceConfirmationSummary(summary)) {
            addFinding(result, "ERROR", "red-invoice-confirmation-match",
                    "generationContext.redInvoiceContext.confirmationSummary",
                    "FULL_COMPLIANCE 校验红字发票时，必须提供红字确认单主要信息");
            return;
        }

        compareOptionalText(result, "red-invoice-confirmation-match", "documentInfo.invoiceTypeCode",
                invoiceDocument.documentInfo.invoiceTypeCode, summary.invoiceTypeCode, "发票票种代码");
        compareOptionalText(result, "red-invoice-confirmation-match", "documentInfo.invoiceTypeName",
                invoiceDocument.documentInfo.invoiceTypeName, summary.invoiceTypeName, "发票票种名称");
        compareOptionalText(result, "red-invoice-confirmation-match", "seller.name",
                invoiceDocument.seller.name, summary.sellerName, "销售方名称");
        compareOptionalText(result, "red-invoice-confirmation-match", "seller.taxId",
                invoiceDocument.seller.taxId, summary.sellerTaxId, "销售方纳税人识别号");
        compareOptionalText(result, "red-invoice-confirmation-match", "buyer.name",
                invoiceDocument.buyer.name, summary.buyerName, "购买方名称");
        compareOptionalText(result, "red-invoice-confirmation-match", "buyer.taxId",
                invoiceDocument.buyer.taxId, summary.buyerTaxId, "购买方纳税人识别号");

        compareOptionalAbsDecimal(result, "red-invoice-confirmation-match", "totals.amountExcludingTax",
                invoiceDocument.totals.amountExcludingTax, summary.amountExcludingTax, "金额合计");
        compareOptionalAbsDecimal(result, "red-invoice-confirmation-match", "totals.taxAmount",
                invoiceDocument.totals.taxAmount, summary.taxAmount, "税额合计");
        compareOptionalAbsDecimal(result, "red-invoice-confirmation-match", "totals.amountIncludingTax",
                invoiceDocument.totals.amountIncludingTax, summary.amountIncludingTax, "价税合计");

        if (invoiceDocument.lineItems.isEmpty() && summary.lineItems.isEmpty()) {
            return;
        }
        if (summary.lineItems.isEmpty()) {
            addFinding(result, "ERROR", "red-invoice-confirmation-match",
                    "generationContext.redInvoiceContext.confirmationSummary.lineItems",
                    "FULL_COMPLIANCE 校验红字发票时，必须提供红字确认单明细信息");
            return;
        }
        if (invoiceDocument.lineItems.size() != summary.lineItems.size()) {
            addFinding(result, "ERROR", "red-invoice-confirmation-match", "lineItems",
                    "红字发票明细行数与红字确认单不一致");
        }

        int lineCount = Math.min(invoiceDocument.lineItems.size(), summary.lineItems.size());
        for (int index = 0; index < lineCount; index++) {
            InvoiceDocument.LineItem lineItem = invoiceDocument.lineItems.get(index);
            GenerationComplianceContext.ConfirmationLineItem confirmationLineItem = summary.lineItems.get(index);
            compareOptionalText(result, "red-invoice-confirmation-match", "lineItems[" + index + "].name",
                    lineItem.name, confirmationLineItem.name, "第" + (index + 1) + "行项目名称");
            compareOptionalText(result, "red-invoice-confirmation-match", "lineItems[" + index + "].model",
                    lineItem.model, confirmationLineItem.model, "第" + (index + 1) + "行规格型号");
            compareOptionalText(result, "red-invoice-confirmation-match", "lineItems[" + index + "].unit",
                    lineItem.unit, confirmationLineItem.unit, "第" + (index + 1) + "行单位");
            compareOptionalAbsDecimal(result, "red-invoice-confirmation-match", "lineItems[" + index + "].count",
                    lineItem.count, confirmationLineItem.count, "第" + (index + 1) + "行数量");
            compareOptionalAbsDecimal(result, "red-invoice-confirmation-match", "lineItems[" + index + "].price",
                    lineItem.price, confirmationLineItem.price, "第" + (index + 1) + "行单价");
            compareOptionalAbsDecimal(result, "red-invoice-confirmation-match", "lineItems[" + index + "].amount",
                    lineItem.amount, confirmationLineItem.amount, "第" + (index + 1) + "行金额");
            compareOptionalDecimal(result, "red-invoice-confirmation-match", "lineItems[" + index + "].taxRate",
                    lineItem.taxRate, confirmationLineItem.taxRate, "第" + (index + 1) + "行税率");
            compareOptionalText(result, "red-invoice-confirmation-match", "lineItems[" + index + "].taxRateDisplay",
                    lineItem.taxRateDisplay, confirmationLineItem.taxRateDisplay, "第" + (index + 1) + "行税率展示");
            compareOptionalAbsDecimal(result, "red-invoice-confirmation-match", "lineItems[" + index + "].taxAmount",
                    lineItem.taxAmount, confirmationLineItem.taxAmount, "第" + (index + 1) + "行税额");
            compareOptionalAbsDecimal(result, "red-invoice-confirmation-match",
                    "lineItems[" + index + "].amountIncludingTax",
                    lineItem.amountIncludingTax, confirmationLineItem.amountIncludingTax, "第" + (index + 1) + "行含税金额");
            compareOptionalText(result, "red-invoice-confirmation-match",
                    "lineItems[" + index + "].taxClassificationCode",
                    lineItem.taxClassificationCode, confirmationLineItem.taxClassificationCode,
                    "第" + (index + 1) + "行税收分类编码");
        }
    }

    private void validateTaxIdValue(String taxId, String fieldKey, ValidationResult result) {
        if (StringUtils.isBlank(taxId)) {
            return;
        }
        if (!TAX_ID_PATTERN.matcher(taxId).matches()) {
            addFinding(result, "ERROR", "tax-id-format", fieldKey,
                    "纳税人识别号必须为 15 到 20 位的大写字母或数字");
        }
    }

    private int countApplicableImplementedRules(InvoiceDocument invoiceDocument, SourceFormat sourceFormat,
            ValidationScope scope) {
        return (int) specCatalog.getValidationRules().stream()
                .filter(rule -> rule.implemented)
                .filter(rule -> isRuleApplicable(rule.id, invoiceDocument, sourceFormat, scope))
                .count();
    }

    private boolean beginRule(String ruleId, InvoiceDocument invoiceDocument, SourceFormat sourceFormat,
            ValidationScope scope, Set<String> executedRules) {
        if (!isRuleApplicable(ruleId, invoiceDocument, sourceFormat, scope)) {
            return false;
        }
        executedRules.add(ruleId);
        return true;
    }

    private boolean isRuleApplicable(String ruleId, InvoiceDocument invoiceDocument, SourceFormat sourceFormat,
            ValidationScope scope) {
        SpecAssetModels.ValidationRuleDefinition rule = findRule(ruleId);
        if (rule == null || !rule.implemented) {
            return false;
        }
        if (!rule.appliesTo.isEmpty() && !rule.appliesTo.contains(sourceFormat.name())) {
            return false;
        }
        if (StringUtils.isNotBlank(rule.scope) && !scope.name().equalsIgnoreCase(rule.scope)) {
            return false;
        }
        return switch (ruleId) {
        case "header-invoice-type-dictionary" -> hasHeaderInvoiceTypeInfo(invoiceDocument);
        case "buyer-tax-id-required-for-special" -> isSpecialInvoice(invoiceDocument);
        case "natural-person-buyer-name-suffix" -> isNaturalPersonBuyer(invoiceDocument);
        case "party-contact-field-length" -> hasAnyValue(
                invoiceDocument.seller.name,
                invoiceDocument.seller.address,
                invoiceDocument.seller.phone,
                invoiceDocument.seller.bankName,
                invoiceDocument.seller.bankAccount,
                invoiceDocument.buyer.name,
                invoiceDocument.buyer.address,
                invoiceDocument.buyer.phone,
                invoiceDocument.buyer.bankName,
                invoiceDocument.buyer.bankAccount);
        case "platform-number-field-length" -> StringUtils.isNotBlank(invoiceDocument.documentInfo.platformNumber);
        case "construction-service-field-format" -> hasConstructionServices(invoiceDocument);
        case "line-item-field-format" -> !invoiceDocument.lineItems.isEmpty();
        case "line-item-dictionary" -> !invoiceDocument.lineItems.isEmpty();
        case "remark-core-field-length" -> hasAnyValue(
                invoiceDocument.remarks.remark,
                invoiceDocument.remarks.payee,
                invoiceDocument.remarks.reviewer,
                invoiceDocument.remarks.drawer);
        case "payment-info-remark-rule" -> supportsPaymentInfo(invoiceDocument, sourceFormat);
        case "medical-list-serial-number-check" -> hasAnyValue(
                invoiceDocument.specificInfo.medicalServiceOutpatient.provinceCustomElements,
                invoiceDocument.specificInfo.medicalServiceOutpatient.otherDetails,
                invoiceDocument.specificInfo.medicalServicesInpatient.provinceCustomElements,
                invoiceDocument.specificInfo.medicalServicesInpatient.invoiceDetails,
                invoiceDocument.specificInfo.medicalServicesInpatient.otherDetails,
                invoiceDocument.specificInfo.medicalServicesInpatient.feeDetails);
        case "medical-province-custom-element-count-match" -> hasAnyValue(
                invoiceDocument.specificInfo.medicalServiceOutpatient.provinceCustomElementCount,
                invoiceDocument.specificInfo.medicalServiceOutpatient.provinceCustomElements,
                invoiceDocument.specificInfo.medicalServicesInpatient.provinceCustomElementCount,
                invoiceDocument.specificInfo.medicalServicesInpatient.provinceCustomElements);
        case "medical-province-custom-element-name-content-pair" -> hasAnyValue(
                invoiceDocument.specificInfo.medicalServiceOutpatient.provinceCustomElements,
                invoiceDocument.specificInfo.medicalServicesInpatient.provinceCustomElements);
        case "medical-org-type-mutual-exclusive" -> hasAnyValue(
                invoiceDocument.specificInfo.medicalServiceOutpatient.orgType,
                invoiceDocument.specificInfo.medicalServiceOutpatient.otherOrgType,
                invoiceDocument.specificInfo.medicalServicesInpatient.orgType,
                invoiceDocument.specificInfo.medicalServicesInpatient.otherOrgType);
        case "medical-insurance-type-mutual-exclusive" -> hasAnyValue(
                invoiceDocument.specificInfo.medicalServiceOutpatient.medicalInsuranceType,
                invoiceDocument.specificInfo.medicalServiceOutpatient.otherMedicalInsuranceType,
                invoiceDocument.specificInfo.medicalServicesInpatient.medicalInsuranceType,
                invoiceDocument.specificInfo.medicalServicesInpatient.otherMedicalInsuranceType);
        case "medical-insurance-type-range" -> hasAnyValue(
                invoiceDocument.specificInfo.medicalServiceOutpatient.medicalInsuranceType,
                invoiceDocument.specificInfo.medicalServicesInpatient.medicalInsuranceType);
        case "medical-gender-range" -> hasAnyValue(
                invoiceDocument.specificInfo.medicalServiceOutpatient.gender,
                invoiceDocument.specificInfo.medicalServicesInpatient.gender);
        case "medical-date-format" -> hasAnyValue(
                invoiceDocument.specificInfo.medicalServiceOutpatient.medicalDate,
                invoiceDocument.specificInfo.medicalServicesInpatient.inHospitalDate,
                invoiceDocument.specificInfo.medicalServicesInpatient.outHospitalDate);
        case "medical-id-field-length" -> hasAnyValue(
                invoiceDocument.specificInfo.medicalServiceOutpatient.medicalInsuranceId,
                invoiceDocument.specificInfo.medicalServiceOutpatient.patientIdType,
                invoiceDocument.specificInfo.medicalServiceOutpatient.patientIdNumber,
                invoiceDocument.specificInfo.medicalServicesInpatient.medicalInsuranceId,
                invoiceDocument.specificInfo.medicalServicesInpatient.patientIdType,
                invoiceDocument.specificInfo.medicalServicesInpatient.patientIdNumber);
        case "medical-basic-field-length" -> hasAnyValue(
                invoiceDocument.specificInfo.medicalServiceOutpatient.bizCode,
                invoiceDocument.specificInfo.medicalServiceOutpatient.patientNumber,
                invoiceDocument.specificInfo.medicalServiceOutpatient.orgType,
                invoiceDocument.specificInfo.medicalServiceOutpatient.otherOrgType,
                invoiceDocument.specificInfo.medicalServiceOutpatient.otherMedicalInsuranceType,
                invoiceDocument.specificInfo.medicalServiceOutpatient.patientName,
                invoiceDocument.specificInfo.medicalServicesInpatient.bizCode,
                invoiceDocument.specificInfo.medicalServicesInpatient.caseNumber,
                invoiceDocument.specificInfo.medicalServicesInpatient.hospitalizationNumber,
                invoiceDocument.specificInfo.medicalServicesInpatient.departmentName,
                invoiceDocument.specificInfo.medicalServicesInpatient.orgType,
                invoiceDocument.specificInfo.medicalServicesInpatient.otherOrgType,
                invoiceDocument.specificInfo.medicalServicesInpatient.otherMedicalInsuranceType,
                invoiceDocument.specificInfo.medicalServicesInpatient.patientName,
                invoiceDocument.specificInfo.medicalServicesInpatient.payerParty,
                invoiceDocument.specificInfo.medicalServicesInpatient.payee);
        case "medical-payment-amount-format" -> hasAnyValue(
                invoiceDocument.specificInfo.medicalServiceOutpatient.fundPayAmount,
                invoiceDocument.specificInfo.medicalServiceOutpatient.otherPayAmount,
                invoiceDocument.specificInfo.medicalServiceOutpatient.accountPayAmount,
                invoiceDocument.specificInfo.medicalServiceOutpatient.ownPayAmount,
                invoiceDocument.specificInfo.medicalServiceOutpatient.selfpaymentAmount,
                invoiceDocument.specificInfo.medicalServiceOutpatient.selfpaymentCost,
                invoiceDocument.specificInfo.medicalServicesInpatient.prepayAmount,
                invoiceDocument.specificInfo.medicalServicesInpatient.rechargeAmount,
                invoiceDocument.specificInfo.medicalServicesInpatient.refundAmount,
                invoiceDocument.specificInfo.medicalServicesInpatient.fundPayAmount,
                invoiceDocument.specificInfo.medicalServicesInpatient.otherPayAmount,
                invoiceDocument.specificInfo.medicalServicesInpatient.accountPayAmount,
                invoiceDocument.specificInfo.medicalServicesInpatient.ownPayAmount,
                invoiceDocument.specificInfo.medicalServicesInpatient.selfpaymentAmount,
                invoiceDocument.specificInfo.medicalServicesInpatient.selfpaymentCost);
        case "medical-list-field-format" -> hasAnyValue(
                invoiceDocument.specificInfo.medicalServiceOutpatient.invoiceDetails,
                invoiceDocument.specificInfo.medicalServiceOutpatient.provinceCustomElements,
                invoiceDocument.specificInfo.medicalServiceOutpatient.otherDetails,
                invoiceDocument.specificInfo.medicalServicesInpatient.invoiceDetails,
                invoiceDocument.specificInfo.medicalServicesInpatient.provinceCustomElements,
                invoiceDocument.specificInfo.medicalServicesInpatient.otherDetails,
                invoiceDocument.specificInfo.medicalServicesInpatient.feeDetails);
        case "medical-inpatient-fee-detail-quantity-length" -> !invoiceDocument.specificInfo.medicalServicesInpatient.feeDetails
                .isEmpty();
        case "medical-inpatient-fee-detail-reference-match" -> !invoiceDocument.specificInfo.medicalServicesInpatient.feeDetails
                .isEmpty()
                && hasAnyValue(
                        invoiceDocument.lineItems,
                        invoiceDocument.specificInfo.medicalServicesInpatient.invoiceDetails);
        case "medical-inpatient-fee-detail-amount-match" -> !invoiceDocument.specificInfo.medicalServicesInpatient.feeDetails
                .isEmpty()
                && hasAnyValue(
                        invoiceDocument.lineItems,
                        invoiceDocument.specificInfo.medicalServicesInpatient.invoiceDetails);
        case "medical-invoice-detail-amount-sum-match",
                "medical-invoice-detail-tax-sum-match" -> sourceFormat == SourceFormat.PDF
                && hasAnyValue(
                        invoiceDocument.specificInfo.medicalServiceOutpatient.invoiceDetails,
                        invoiceDocument.specificInfo.medicalServicesInpatient.invoiceDetails);
        case "differential-tax-required-fields", "differential-tax-single-line-only" -> hasDifferentialTaxation(invoiceDocument);
        case "red-invoice-core-fields", "red-invoice-field-length", "red-invoice-negative-amount",
                "red-invoice-confirmation-match" -> isRedInvoice(invoiceDocument);
        case "vehicle-vessel-tax-total-balance" -> hasVehicleAndVesselTax(invoiceDocument);
        case "real-estate-lease-field-format" -> hasRealEstateLease(invoiceDocument);
        case "real-estate-sale-field-format",
                "real-estate-sale-approved-tax-price-required-fields" -> hasRealEstateSale(invoiceDocument);
        case "xml-version-v4-035" -> isStructuredXmlVersionApplicable(invoiceDocument, sourceFormat);
        case "qr-core-fields", "qr-crc-format" -> hasVisibleQrInfo(invoiceDocument, sourceFormat);
        default -> true;
        };
    }

    private SpecAssetModels.ValidationRuleDefinition findRule(String ruleId) {
        return specCatalog.findValidationRule(ruleId).orElse(null);
    }

    private SourceFormat resolveSourceFormat(InvoiceDocument invoiceDocument) {
        if (invoiceDocument.parseMetadata.detectedSourceFormat != null
                && invoiceDocument.parseMetadata.detectedSourceFormat != SourceFormat.AUTO) {
            return resolveEffectiveValidationFormat(invoiceDocument, invoiceDocument.parseMetadata.detectedSourceFormat);
        }
        if (StringUtils.isNotBlank(invoiceDocument.parseMetadata.sourceFormat)) {
            try {
                return resolveEffectiveValidationFormat(invoiceDocument,
                        SourceFormat.valueOf(invoiceDocument.parseMetadata.sourceFormat));
            } catch (IllegalArgumentException ignored) {
                return SourceFormat.AUTO;
            }
        }
        return SourceFormat.AUTO;
    }

    private SourceFormat resolveEffectiveValidationFormat(InvoiceDocument invoiceDocument, SourceFormat sourceFormat) {
        if (sourceFormat == SourceFormat.OFD
                && ("text-fallback".equalsIgnoreCase(invoiceDocument.parseMetadata.ofdParseStrategy)
                        || StringUtils.startsWithIgnoreCase(invoiceDocument.parseMetadata.extractionMode, "ofd-layout-text"))) {
            return SourceFormat.PDF;
        }
        return sourceFormat;
    }

    private boolean isValidDocumentIssueDate(String rawValue) {
        for (DateTimeFormatter formatter : DOCUMENT_ISSUE_DATE_FORMATTERS) {
            try {
                formatter.parse(rawValue);
                return true;
            } catch (DateTimeParseException ignored) {
                // Try next pattern.
            }
        }
        return false;
    }

    private boolean isValidQrIssueDate(String rawValue) {
        try {
            LocalDate.parse(rawValue, QR_ISSUE_DATE_FORMATTER);
            return rawValue.length() == 8;
        } catch (DateTimeParseException ignored) {
            return false;
        }
    }

    private boolean isValidDateTime(String rawValue, DateTimeFormatter formatter) {
        try {
            LocalDateTime.parse(rawValue, formatter);
            return true;
        } catch (DateTimeParseException ignored) {
            return false;
        }
    }

    private boolean isValidDate(String rawValue, DateTimeFormatter formatter, int expectedLength) {
        try {
            LocalDate.parse(rawValue, formatter);
            return rawValue.length() == expectedLength;
        } catch (DateTimeParseException ignored) {
            return false;
        }
    }

    private void validateHeaderCodeNamePair(ValidationResult result, String codeFieldKey, String nameFieldKey,
            String rawCode, String rawName, Map<String, String> dictionary, String nodeName) {
        String code = StringUtils.trimToEmpty(rawCode);
        String name = StringUtils.trimToEmpty(rawName);
        boolean hasCode = StringUtils.isNotBlank(code);
        boolean hasName = StringUtils.isNotBlank(name);
        if (!hasCode && !hasName) {
            return;
        }
        if (hasCode && !hasName) {
            addFinding(result, "ERROR", "header-invoice-type-dictionary", nameFieldKey,
                    nodeName + " 提供代码时必须同时提供名称");
            return;
        }
        if (!hasCode) {
            addFinding(result, "ERROR", "header-invoice-type-dictionary", codeFieldKey,
                    nodeName + " 提供名称时必须同时提供代码");
            return;
        }

        String expectedName = dictionary.get(code);
        if (expectedName == null) {
            addFinding(result, "ERROR", "header-invoice-type-dictionary", codeFieldKey,
                    nodeName + " 代码超出规范字典范围");
            return;
        }
        if (!StringUtils.equals(expectedName, name)) {
            addFinding(result, "ERROR", "header-invoice-type-dictionary", nameFieldKey,
                    nodeName + " 的代码和名称必须与当前规范字典一致");
        }
    }

    private void validateStructuredXmlVersion(InvoiceDocument invoiceDocument, ValidationResult result,
            SourceFormat sourceFormat, ValidationScope scope, Set<String> executedRules) {
        if (!beginRule("xml-version-v4-035", invoiceDocument, sourceFormat, scope, executedRules)) {
            return;
        }
        if (!isStructuredXmlVersionCompliant(invoiceDocument.parseMetadata.xmlVersion)) {
            addFinding(result, "ERROR", "xml-version-v4-035", "parseMetadata",
                    "结构化 XML 路径的 Version 必须固定为 0.35");
        }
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

    private boolean isNaturalPersonBuyer(InvoiceDocument invoiceDocument) {
        return "Y".equalsIgnoreCase(StringUtils.trimToEmpty(invoiceDocument.buyer.naturalPersonFlag));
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

    private boolean usesDeductionInDifferentialTaxCalculation(InvoiceDocument invoiceDocument) {
        String typeCode = StringUtils.trimToEmpty(invoiceDocument.specificInfo.differentialTaxation.typeCode);
        if ("01".equals(typeCode)) {
            return false;
        }
        if ("02".equals(typeCode)) {
            return true;
        }

        String label = StringUtils.trimToEmpty(invoiceDocument.documentInfo.label);
        if (label.contains("全额开票")) {
            return false;
        }
        if (label.contains("差额开票")) {
            return true;
        }
        return true;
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

    private boolean hasQrData(InvoiceDocument invoiceDocument) {
        InvoiceDocument.QrInfo qrInfo = invoiceDocument.documentInfo.qrInfo;
        return StringUtils.isNotBlank(qrInfo.rawPayload)
                || StringUtils.isNotBlank(qrInfo.version)
                || StringUtils.isNotBlank(qrInfo.invoiceNumber);
    }

    private boolean hasPaymentInfo(InvoiceDocument invoiceDocument) {
        if (StringUtils.isNotBlank(invoiceDocument.remarks.paymentChannel)
                || StringUtils.isNotBlank(invoiceDocument.remarks.transactionNumber)) {
            return true;
        }
        return invoiceDocument.additionalInfo.transactionRecords.stream()
                .anyMatch(record -> StringUtils.isNotBlank(record.paymentChannel)
                        || StringUtils.isNotBlank(record.transactionNumber));
    }

    private boolean hasHeaderInvoiceTypeInfo(InvoiceDocument invoiceDocument) {
        return hasAnyValue(
                invoiceDocument.documentInfo.eInvoiceTypeCode,
                invoiceDocument.documentInfo.eInvoiceTypeName,
                invoiceDocument.documentInfo.generalOrSpecialVatCode,
                invoiceDocument.documentInfo.generalOrSpecialVatName);
    }

    private boolean hasRedInvoiceConfirmationContext(GenerationComplianceContext.RedInvoiceContext redInvoiceContext) {
        if (redInvoiceContext == null) {
            return false;
        }
        return hasAnyValue(
                redInvoiceContext.originalBlueInvoiceNumber,
                redInvoiceContext.creditNoteNumber,
                redInvoiceContext.creditNoteUuid,
                redInvoiceContext.confirmationStatusCode,
                redInvoiceContext.confirmationUsedFlag,
                redInvoiceContext.confirmationValidFlag,
                redInvoiceContext.confirmationSummary);
    }

    private boolean hasRedInvoiceConfirmationSummary(GenerationComplianceContext.ConfirmationSummary summary) {
        if (summary == null) {
            return false;
        }
        return hasAnyValue(
                summary.invoiceTypeCode,
                summary.invoiceTypeName,
                summary.sellerName,
                summary.sellerTaxId,
                summary.buyerName,
                summary.buyerTaxId,
                summary.amountExcludingTax,
                summary.taxAmount,
                summary.amountIncludingTax,
                summary.lineItems);
    }

    private boolean shouldDisplayBankInfo(GenerationComplianceContext generationContext, String party) {
        if (generationContext == null) {
            return false;
        }
        String rawFlag = "buyer".equalsIgnoreCase(party)
                ? generationContext.flags.showBuyerBankInfoFlag
                : generationContext.flags.showSellerBankInfoFlag;
        return "Y".equalsIgnoreCase(StringUtils.trimToEmpty(rawFlag));
    }

    private List<String> splitRemarkLines(String remarkText) {
        List<String> lines = new ArrayList<>();
        for (String rawLine : remarkText.split("\\R")) {
            String normalized = TextNormalizationSupport.collapseWhitespace(rawLine);
            if (StringUtils.isNotBlank(normalized)) {
                lines.add(normalized);
            }
        }
        if (lines.isEmpty()) {
            String normalized = TextNormalizationSupport.collapseWhitespace(remarkText);
            if (StringUtils.isNotBlank(normalized)) {
                lines.add(normalized);
            }
        }
        return lines;
    }

    private int findRemarkLineIndex(List<String> lines, Predicate<String> predicate) {
        for (int index = 0; index < lines.size(); index++) {
            if (predicate.test(lines.get(index))) {
                return index;
            }
        }
        return -1;
    }

    private boolean containsBuyerBankMarker(String line) {
        return containsAny(line, "购方开户银行", "购买方开户银行", "购方银行", "Buyer Bank");
    }

    private boolean containsSellerBankMarker(String line) {
        return containsAny(line, "销方开户银行", "销售方开户银行", "销方银行", "Seller Bank");
    }

    private boolean containsPayeeReviewerMarker(String line) {
        return containsAny(line, "收款人", "Payee")
                && containsAny(line, "复核人", "Reviewer");
    }

    private boolean containsPaymentMarker(String line) {
        return containsAny(line, "支付渠道", "Payment Channel")
                && containsAny(line, "交易单号", "Transaction Number");
    }

    private void validateRemarkBankLine(ValidationResult result, String line, String party) {
        boolean containsCurrentParty = "buyer".equalsIgnoreCase(party)
                ? containsBuyerBankMarker(line)
                : containsSellerBankMarker(line);
        boolean containsOtherParty = "buyer".equalsIgnoreCase(party)
                ? containsSellerBankMarker(line)
                : containsBuyerBankMarker(line);
        if (containsCurrentParty && containsOtherParty) {
            addFinding(result, "WARN", "remark-layout-order-rule", "remarks.remark",
                    "购方和销方银行信息应分开单独成行展示");
        }
        if (containsAny(line, "收款人", "复核人", "支付渠道", "交易单号")) {
            addFinding(result, "WARN", "remark-layout-order-rule", "remarks.remark",
                    "银行信息应单独占一行展示");
        }
    }

    private boolean supportsPaymentInfo(InvoiceDocument invoiceDocument, SourceFormat sourceFormat) {
        boolean hasSpecificType = false;
        for (SpecAssetModels.InvoiceTypeDefinition invoiceType : specCatalog.getInvoiceTypes()) {
            if (!"specific".equalsIgnoreCase(invoiceType.category)) {
                continue;
            }
            if (!matchesSpecificInvoiceType(invoiceDocument, sourceFormat, invoiceType)) {
                continue;
            }
            hasSpecificType = true;
            if (invoiceType.supportsPaymentInfo) {
                return true;
            }
        }
        return !hasSpecificType;
    }

    private boolean matchesSpecificInvoiceType(InvoiceDocument invoiceDocument, SourceFormat sourceFormat,
            SpecAssetModels.InvoiceTypeDefinition invoiceType) {
        if (!"specific".equalsIgnoreCase(invoiceType.category)) {
            return false;
        }
        boolean profileIndicatesType = sourceFormat == SourceFormat.PDF
                && specCatalog.pdfProfileMatchesInvoiceType(invoiceDocument.parseMetadata.matchedTemplateId, invoiceType.code);
        return hasSpecificTypeData(invoiceDocument, invoiceType)
                || hasSpecificTypePresentation(buildSpecificElementReferenceText(invoiceDocument), invoiceType)
                || profileIndicatesType;
    }

    private boolean isSpecialTaxDisplay(String rawValue) {
        return containsAny(rawValue, "免税", "不征税", "***") || isZeroRateDisplay(rawValue);
    }

    private boolean violatesSpecialTaxDisplay(InvoiceDocument.LineItem lineItem, boolean differentialTaxation) {
        if (!isSpecialTaxDisplay(lineItem.taxRateDisplay)) {
            return false;
        }
        if (containsAny(lineItem.taxRateDisplay, "不征税", "免税") || isZeroRateDisplay(lineItem.taxRateDisplay)) {
            return true;
        }
        return !differentialTaxation && containsAny(lineItem.taxRateDisplay, "***");
    }

    private boolean isZeroRateDisplay(String rawValue) {
        String normalized = StringUtils.trimToEmpty(rawValue);
        return "0%".equals(normalized) || "0％".equals(normalized) || "0税率".equals(normalized);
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

    private void validatePaymentInfoPair(String paymentChannel, String transactionNumber, String fieldPrefix,
            ValidationResult result) {
        boolean hasPaymentChannel = StringUtils.isNotBlank(paymentChannel);
        boolean hasTransactionNumber = StringUtils.isNotBlank(transactionNumber);
        if (!hasPaymentChannel && !hasTransactionNumber) {
            return;
        }
        if (!hasPaymentChannel) {
            addFinding(result, "WARN", "payment-info-remark-rule", fieldPrefix + ".paymentChannel",
                    "展示交易单号时，应同时提供支付渠道");
        }
        if (!hasTransactionNumber) {
            addFinding(result, "WARN", "payment-info-remark-rule", fieldPrefix + ".transactionNumber",
                    "展示支付渠道时，应同时提供交易单号");
        }
    }

    private void validateRequiredBankInfoForFlag(InvoiceDocument invoiceDocument, String rawFlag, String party,
            ValidationResult result) {
        if (!"Y".equalsIgnoreCase(StringUtils.trimToEmpty(rawFlag))) {
            return;
        }

        InvoiceDocument.BankInfo bankInfo = findBankInfoByParty(invoiceDocument, party);
        if (bankInfo == null) {
            addFinding(result, "ERROR", "bank-info-remark-rule", "remarks.bankInfos",
                    resolvePartyName(party) + "银行信息展示标志为 Y 时，备注栏中必须存在对应银行信息");
            return;
        }
        if (StringUtils.isBlank(bankInfo.bankName) || StringUtils.isBlank(bankInfo.bankAccount)) {
            addFinding(result, "ERROR", "bank-info-remark-rule", "remarks.bankInfos",
                    resolvePartyName(party) + "银行信息展示标志为 Y 时，备注栏中的银行信息必须同时包含开户银行和账号");
        }
    }

    private String resolvePartyName(String party) {
        if ("buyer".equalsIgnoreCase(StringUtils.trimToEmpty(party))) {
            return "购方";
        }
        if ("seller".equalsIgnoreCase(StringUtils.trimToEmpty(party))) {
            return "销方";
        }
        return StringUtils.defaultIfBlank(party, "对应方");
    }

    private void compareRequiredText(ValidationResult result, String ruleId, String fieldKey, String actualValue,
            String expectedValue, String label) {
        if (StringUtils.isBlank(actualValue) || StringUtils.isBlank(expectedValue)
                || !normalizedTextEquals(actualValue, expectedValue)) {
            addFinding(result, "ERROR", ruleId, fieldKey, label + "与红字确认单不一致");
        }
    }

    private void compareOptionalText(ValidationResult result, String ruleId, String fieldKey, String actualValue,
            String expectedValue, String label) {
        if (StringUtils.isBlank(expectedValue)) {
            return;
        }
        if (StringUtils.isBlank(actualValue) || !normalizedTextEquals(actualValue, expectedValue)) {
            addFinding(result, "ERROR", ruleId, fieldKey, label + "与红字确认单不一致");
        }
    }

    private boolean normalizedTextEquals(String actualValue, String expectedValue) {
        String actual = TextNormalizationSupport.removeWhitespace(actualValue);
        String expected = TextNormalizationSupport.removeWhitespace(expectedValue);
        return StringUtils.equals(actual, expected);
    }

    private void compareOptionalDecimal(ValidationResult result, String ruleId, String fieldKey, BigDecimal actualValue,
            BigDecimal expectedValue, String label) {
        if (expectedValue == null) {
            return;
        }
        if (actualValue == null || actualValue.compareTo(expectedValue) != 0) {
            addFinding(result, "ERROR", ruleId, fieldKey, label + "与红字确认单不一致");
        }
    }

    private void compareOptionalAbsDecimal(ValidationResult result, String ruleId, String fieldKey, BigDecimal actualValue,
            BigDecimal expectedValue, String label) {
        if (expectedValue == null) {
            return;
        }
        if (actualValue == null || actualValue.abs().compareTo(expectedValue.abs()) != 0) {
            addFinding(result, "ERROR", ruleId, fieldKey, label + "与红字确认单不一致");
        }
    }

    private void validateRedInvoiceConfirmationState(ValidationResult result,
            GenerationComplianceContext.RedInvoiceContext redInvoiceContext) {
        String statusCode = StringUtils.trimToEmpty(redInvoiceContext.confirmationStatusCode);
        if (StringUtils.isNotBlank(statusCode) && !"01".equals(statusCode) && !"04".equals(statusCode)) {
            addFinding(result, "ERROR", "red-invoice-confirmation-match",
                    "generationContext.redInvoiceContext.confirmationStatusCode",
                    "红字确认单状态非 01 或 04，不允许开具红字发票");
        }

        if (isNegativeFlag(redInvoiceContext.confirmationValidFlag)) {
            addFinding(result, "ERROR", "red-invoice-confirmation-match",
                    "generationContext.redInvoiceContext.confirmationValidFlag",
                    "红字确认单无效，不允许开具红字发票");
        }

        if (isPositiveFlag(redInvoiceContext.confirmationUsedFlag)) {
            addFinding(result, "ERROR", "red-invoice-confirmation-match",
                    "generationContext.redInvoiceContext.confirmationUsedFlag",
                    "红字确认单已使用，不允许开具红字发票");
        }
    }

    private boolean isPositiveFlag(String rawValue) {
        String normalized = StringUtils.trimToEmpty(rawValue);
        return "Y".equalsIgnoreCase(normalized)
                || "1".equals(normalized)
                || "true".equalsIgnoreCase(normalized)
                || "yes".equalsIgnoreCase(normalized);
    }

    private boolean isNegativeFlag(String rawValue) {
        String normalized = StringUtils.trimToEmpty(rawValue);
        return "N".equalsIgnoreCase(normalized)
                || "0".equals(normalized)
                || "false".equalsIgnoreCase(normalized)
                || "no".equalsIgnoreCase(normalized);
    }

    private InvoiceDocument.BankInfo findBankInfoByParty(InvoiceDocument invoiceDocument, String party) {
        return invoiceDocument.remarks.bankInfos.stream()
                .filter(bankInfo -> party.equalsIgnoreCase(StringUtils.trimToEmpty(bankInfo.party)))
                .findFirst()
                .orElse(null);
    }

    private String buildSpecificElementReferenceText(InvoiceDocument invoiceDocument) {
        StringBuilder builder = new StringBuilder();
        appendReference(builder, invoiceDocument.documentInfo.title);
        appendReference(builder, invoiceDocument.documentInfo.invoiceTypeName);
        appendReference(builder, invoiceDocument.documentInfo.label);
        appendReference(builder, invoiceDocument.remarks.remark);
        appendReference(builder, invoiceDocument.additionalInfo.remark);
        return builder.toString();
    }

    private void appendReference(StringBuilder builder, String value) {
        if (StringUtils.isNotBlank(value)) {
            builder.append(value).append(' ');
        }
    }

    private boolean supportsSpecificTypeDataDetection(SpecAssetModels.InvoiceTypeDefinition invoiceType) {
        return StringUtils.isNotBlank(invoiceType.xmlNodeName)
                || switch (invoiceType.code) {
                case "differential_taxation",
                        "construction_service",
                        "civil_aviation",
                        "real_estate_sale",
                        "medical_inpatient",
                        "medical_outpatient",
                        "railway",
                        "tractor_harvester",
                        "real_estate_lease",
                        "freight_transport",
                        "passenger_transport",
                        "toll",
                        "vehicle_vessel_tax_collection" -> true;
                default -> false;
                };
    }

    private boolean requiresVisibleLabel(InvoiceDocument invoiceDocument, SpecAssetModels.InvoiceTypeDefinition invoiceType) {
        if (!invoiceType.tagVisible) {
            return false;
        }
        return !"toll".equals(invoiceType.code) || !isNonTaxTollInvoice(invoiceDocument);
    }

    private boolean isNonTaxTollInvoice(InvoiceDocument invoiceDocument) {
        if ("不征税".equals(StringUtils.trimToEmpty(invoiceDocument.totals.specialTaxRateDescription))) {
            return true;
        }

        boolean hasTollLineItem = false;
        for (InvoiceDocument.LineItem lineItem : invoiceDocument.lineItems) {
            if (!hasAnyValue(lineItem.plateNumber, lineItem.vehicleType, lineItem.travelDateStart, lineItem.travelDateEnd)) {
                continue;
            }
            hasTollLineItem = true;
            if (!"不征税".equals(StringUtils.trimToEmpty(lineItem.taxRateDisplay))) {
                return false;
            }
        }
        return hasTollLineItem;
    }

    private boolean requiresSpecificTypePresentation(SpecAssetModels.InvoiceTypeDefinition invoiceType) {
        return !invoiceType.hiddenLabel;
    }

    private boolean hasSpecificTypePresentation(String referenceText, SpecAssetModels.InvoiceTypeDefinition invoiceType) {
        if (StringUtils.isBlank(referenceText)) {
            return false;
        }
        if (StringUtils.isNotBlank(invoiceType.tagText) && referenceText.contains(invoiceType.tagText)) {
            return true;
        }
        if (StringUtils.isNotBlank(invoiceType.name) && referenceText.contains(invoiceType.name)) {
            return true;
        }
        for (String keyword : invoiceType.titleKeywords) {
            if (referenceText.contains(keyword)) {
                return true;
            }
        }
        for (String keyword : invoiceType.pdfKeywords) {
            if (referenceText.contains(keyword)) {
                return true;
            }
        }
        return false;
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
        case "real_estate_lease" -> hasAnyValue(
                invoiceDocument.specificInfo.realEstateLease.realEstateWarrantNumber,
                invoiceDocument.specificInfo.realEstateLease.realEstateAddress,
                invoiceDocument.specificInfo.realEstateLease.leaseTermBeginsAndEnds,
                invoiceDocument.specificInfo.realEstateLease.crossRegionIdentifier,
                invoiceDocument.specificInfo.realEstateLease.plateNumber);
        case "freight_transport" -> hasAnyValue(invoiceDocument.specificInfo.freightServices);
        case "passenger_transport" -> hasAnyValue(invoiceDocument.specificInfo.passengerTransportations);
        case "toll" -> hasTollLineItemData(invoiceDocument);
        case "vehicle_vessel_tax_collection" -> hasVehicleAndVesselTax(invoiceDocument);
        default -> false;
        };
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

    private BigDecimal calculateDifferentialExpectedTaxAmount(BigDecimal salesIncludingTax, BigDecimal deduction,
            BigDecimal taxRate) {
        return salesIncludingTax.subtract(deduction)
                .divide(BigDecimal.ONE.add(taxRate), 8, RoundingMode.HALF_UP)
                .multiply(taxRate);
    }

    private boolean hasTollLineItemData(InvoiceDocument invoiceDocument) {
        return invoiceDocument.lineItems.stream()
                .anyMatch(lineItem -> hasAnyValue(
                        lineItem.plateNumber,
                        lineItem.vehicleType,
                        lineItem.travelDateStart,
                        lineItem.travelDateEnd));
    }

    private boolean hasSpecificRawNode(InvoiceDocument invoiceDocument, String xmlNodeName) {
        return StringUtils.isNotBlank(xmlNodeName) && invoiceDocument.specificInfo.raw.containsKey(xmlNodeName);
    }

    private boolean hasConstructionServices(InvoiceDocument invoiceDocument) {
        return hasAnyValue(
                invoiceDocument.specificInfo.constructionServices.occurredSite,
                invoiceDocument.specificInfo.constructionServices.itemName,
                invoiceDocument.specificInfo.constructionServices.landValueAddedTaxProjectNumber,
                invoiceDocument.specificInfo.constructionServices.crossRegionIdentifier,
                invoiceDocument.specificInfo.constructionServices.details);
    }

    private boolean hasAnyValue(Object... values) {
        for (Object value : values) {
            if (FieldPathAccessor.hasValue(value)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasVisibleQrInfo(InvoiceDocument invoiceDocument, SourceFormat sourceFormat) {
        return isQrFieldVisible(invoiceDocument, "documentInfo.qrInfo.rawPayload", sourceFormat)
                || isQrFieldVisible(invoiceDocument, "documentInfo.qrInfo.version", sourceFormat)
                || isQrFieldVisible(invoiceDocument, "documentInfo.qrInfo.invoiceTypeCode", sourceFormat)
                || isQrFieldVisible(invoiceDocument, "documentInfo.qrInfo.invoiceNumber", sourceFormat)
                || isQrFieldVisible(invoiceDocument, "documentInfo.qrInfo.amountIncludingTax", sourceFormat)
                || isQrFieldVisible(invoiceDocument, "documentInfo.qrInfo.issueDate", sourceFormat)
                || isQrFieldVisible(invoiceDocument, "documentInfo.qrInfo.crc", sourceFormat);
    }

    private boolean isStructuredXmlVersionApplicable(InvoiceDocument invoiceDocument, SourceFormat sourceFormat) {
        if (StringUtils.isBlank(invoiceDocument.parseMetadata.parserVersion)) {
            return false;
        }
        if (sourceFormat == SourceFormat.XML) {
            return true;
        }
        return sourceFormat == SourceFormat.OFD
                && "embedded-xml".equalsIgnoreCase(invoiceDocument.parseMetadata.ofdParseStrategy);
    }

    private boolean isStructuredXmlVersionCompliant(String rawVersion) {
        if (StringUtils.isBlank(rawVersion)) {
            return false;
        }
        return "0.35".equals(rawVersion.replaceAll("\\s+", ""));
    }

    private boolean isVisibleQrFieldMissing(InvoiceDocument invoiceDocument, String fieldKey, SourceFormat sourceFormat,
            Object value) {
        return isQrFieldVisible(invoiceDocument, fieldKey, sourceFormat) && !FieldPathAccessor.hasValue(value);
    }

    private boolean isQrFieldVisible(InvoiceDocument invoiceDocument, String fieldKey, SourceFormat sourceFormat) {
        return QrSupport.isQrFieldVisibleOnCurrentPath(invoiceDocument, fieldKey, sourceFormat);
    }

    private boolean hasAncestorSource(InvoiceDocument invoiceDocument, String fieldKey) {
        int cursor = fieldKey.lastIndexOf('.');
        while (cursor > 0) {
            String ancestor = fieldKey.substring(0, cursor);
            if (invoiceDocument.parseMetadata.fieldSources.containsKey(ancestor)) {
                return true;
            }
            cursor = fieldKey.lastIndexOf('.', cursor - 1);
        }
        return false;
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

    private Integer parseInteger(String rawValue) {
        try {
            return Integer.valueOf(StringUtils.trimToEmpty(rawValue));
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private Set<Integer> collectMedicalInpatientInvoiceDetailSerialNumbers(InvoiceDocument invoiceDocument) {
        Set<Integer> serialNumbers = new HashSet<>();

        for (InvoiceDocument.LineItem lineItem : invoiceDocument.lineItems) {
            Integer serialNumber = parseInteger(lineItem.serialNumber);
            if (serialNumber != null && serialNumber > 0) {
                serialNumbers.add(serialNumber);
            }
        }
        for (InvoiceDocument.InpatientInvoiceDetail detail : invoiceDocument.specificInfo.medicalServicesInpatient.invoiceDetails) {
            Integer serialNumber = parseInteger(detail.serialNumber);
            if (serialNumber != null && serialNumber > 0) {
                serialNumbers.add(serialNumber);
            }
        }
        return serialNumbers;
    }

    private void validateMedicalInvoiceDetailAmountTotal(InvoiceDocument invoiceDocument, ValidationResult result,
            BigDecimal amountSum) {
        if (invoiceDocument.totals.amountExcludingTax != null
                && amountSum.subtract(invoiceDocument.totals.amountExcludingTax).abs().compareTo(CENT_TOLERANCE) > 0) {
            addFinding(result, "ERROR", "medical-invoice-detail-amount-sum-match", "totals.amountExcludingTax",
                    "医疗票主票发票明细金额汇总应与合计金额一致");
        }
    }

    private void validateMedicalInvoiceDetailTaxTotal(InvoiceDocument invoiceDocument, ValidationResult result,
            BigDecimal taxSum) {
        if (invoiceDocument.totals.taxAmount != null
                && taxSum.subtract(invoiceDocument.totals.taxAmount).abs().compareTo(LINE_TAX_TOLERANCE) > 0) {
            addFinding(result, "WARN", "medical-invoice-detail-tax-sum-match", "totals.taxAmount",
                    "医疗票主票发票明细税额汇总与票面税额合计差异超过 1.27");
        }
    }

    private void collectMedicalInpatientMainDetailValues(InvoiceDocument invoiceDocument, Map<Integer, String> fieldPrefixes,
            Map<Integer, BigDecimal> amounts, Map<Integer, BigDecimal> taxAmounts) {
        if (!invoiceDocument.specificInfo.medicalServicesInpatient.invoiceDetails.isEmpty()) {
            for (int index = 0; index < invoiceDocument.specificInfo.medicalServicesInpatient.invoiceDetails.size(); index++) {
                InvoiceDocument.InpatientInvoiceDetail detail = invoiceDocument.specificInfo.medicalServicesInpatient.invoiceDetails
                        .get(index);
                Integer serialNumber = parseInteger(detail.serialNumber);
                if (serialNumber == null || serialNumber <= 0) {
                    continue;
                }
                fieldPrefixes.putIfAbsent(serialNumber, "specificInfo.medicalServicesInpatient.invoiceDetails[" + index + "]");
                amounts.putIfAbsent(serialNumber, detail.amount);
                taxAmounts.putIfAbsent(serialNumber, detail.taxAmount);
            }
            return;
        }

        for (int index = 0; index < invoiceDocument.lineItems.size(); index++) {
            InvoiceDocument.LineItem lineItem = invoiceDocument.lineItems.get(index);
            Integer serialNumber = parseInteger(lineItem.serialNumber);
            if (serialNumber == null || serialNumber <= 0) {
                continue;
            }
            fieldPrefixes.putIfAbsent(serialNumber, "lineItems[" + index + "]");
            amounts.putIfAbsent(serialNumber, lineItem.amount);
            taxAmounts.putIfAbsent(serialNumber, lineItem.taxAmount);
        }
    }

    private <T> void validateSequentialPositiveIntegerSerials(ValidationResult result, String listFieldKey, List<T> items,
            Function<T, String> serialExtractor, String fieldName, String label) {
        int expectedSerialNumber = 1;
        for (int index = 0; index < items.size(); index++) {
            String rawSerialNumber = StringUtils.trimToEmpty(serialExtractor.apply(items.get(index)));
            if (StringUtils.isBlank(rawSerialNumber)) {
                continue;
            }

            String fieldKey = listFieldKey + "[" + index + "]." + fieldName;
            Integer serialNumber = parseInteger(rawSerialNumber);
            if (serialNumber == null || serialNumber <= 0) {
                addFinding(result, "ERROR", "medical-list-serial-number-check", fieldKey,
                        label + "序号必须为正整数");
                continue;
            }
            if (serialNumber != expectedSerialNumber) {
                addFinding(result, "ERROR", "medical-list-serial-number-check", fieldKey,
                        label + "序号应从 1 开始按 1 递增");
                expectedSerialNumber = serialNumber + 1;
                continue;
            }
            expectedSerialNumber++;
        }
    }

    private <T> void validatePositiveIntegerSerials(ValidationResult result, String listFieldKey, List<T> items,
            Function<T, String> serialExtractor, String fieldName, String label) {
        for (int index = 0; index < items.size(); index++) {
            String rawSerialNumber = StringUtils.trimToEmpty(serialExtractor.apply(items.get(index)));
            if (StringUtils.isBlank(rawSerialNumber)) {
                continue;
            }

            Integer serialNumber = parseInteger(rawSerialNumber);
            if (serialNumber == null || serialNumber <= 0) {
                addFinding(result, "ERROR", "medical-list-serial-number-check",
                        listFieldKey + "[" + index + "]." + fieldName,
                        label + "必须为正整数");
            }
        }
    }

    private void validateProvinceCustomElementCount(ValidationResult result, String fieldKey, BigDecimal expectedCount,
            List<?> actualItems, String label) {
        if (expectedCount == null) {
            return;
        }

        BigDecimal normalizedCount = expectedCount.stripTrailingZeros();
        if (normalizedCount.compareTo(BigDecimal.ZERO) < 0
                || normalizedCount.scale() > 0
                || normalizedCount.compareTo(new BigDecimal("99")) > 0) {
            addFinding(result, "ERROR", "medical-province-custom-element-count-match", fieldKey,
                    label + "省市自定义要素数量必须为 0 到 99 的整数");
            return;
        }

        try {
            int expectedSize = normalizedCount.intValueExact();
            int actualSize = actualItems == null ? 0 : actualItems.size();
            if (expectedSize != actualSize) {
                addFinding(result, "ERROR", "medical-province-custom-element-count-match", fieldKey,
                        label + "省市自定义要素数量与列表条数不一致");
            }
        } catch (ArithmeticException ignored) {
            addFinding(result, "ERROR", "medical-province-custom-element-count-match", fieldKey,
                    label + "省市自定义要素数量必须为 0 到 99 的整数");
        }
    }

    private void validateProvinceCustomElementPairs(ValidationResult result, String listFieldKey,
            List<InvoiceDocument.ProvinceCustomElement> items, String label) {
        for (int index = 0; index < items.size(); index++) {
            InvoiceDocument.ProvinceCustomElement item = items.get(index);
            if (item == null) {
                continue;
            }

            String name = StringUtils.trimToEmpty(item.name);
            String content = StringUtils.trimToEmpty(item.content);
            if (StringUtils.isBlank(name) && StringUtils.isBlank(content)) {
                continue;
            }

            if (StringUtils.isBlank(name)) {
                addFinding(result, "ERROR", "medical-province-custom-element-name-content-pair",
                        listFieldKey + "[" + index + "].name",
                        label + "省市自定义要素内容不为空时，名称不能为空");
            }
            if (StringUtils.isBlank(content)) {
                addFinding(result, "ERROR", "medical-province-custom-element-name-content-pair",
                        listFieldKey + "[" + index + "].content",
                        label + "省市自定义要素名称不为空时，内容不能为空");
            }
        }
    }

    private void validateMutuallyExclusiveTextPair(ValidationResult result, String ruleId, String fieldKey,
            String firstValue, String secondValue, String message) {
        if (StringUtils.isNotBlank(firstValue) && StringUtils.isNotBlank(secondValue)) {
            addFinding(result, "ERROR", ruleId, fieldKey, message);
        }
    }

    private void validateValueInSet(ValidationResult result, String ruleId, String fieldKey, String rawValue,
            Set<String> allowedValues, String message) {
        String normalized = StringUtils.trimToEmpty(rawValue);
        if (StringUtils.isBlank(normalized)) {
            return;
        }
        if (!allowedValues.contains(normalized)) {
            addFinding(result, "ERROR", ruleId, fieldKey, message);
        }
    }

    private void validateDateTimeFormat(ValidationResult result, String ruleId, String fieldKey, String rawValue,
            DateTimeFormatter formatter, String message) {
        String normalized = StringUtils.trimToEmpty(rawValue);
        if (StringUtils.isBlank(normalized)) {
            return;
        }
        if (!isValidDateTime(normalized, formatter)) {
            addFinding(result, "ERROR", ruleId, fieldKey, message);
        }
    }

    private void validateDateFormat(ValidationResult result, String ruleId, String fieldKey, String rawValue,
            DateTimeFormatter formatter, String message) {
        String normalized = StringUtils.trimToEmpty(rawValue);
        if (StringUtils.isBlank(normalized)) {
            return;
        }
        if (!isValidDate(normalized, formatter, 8)) {
            addFinding(result, "ERROR", ruleId, fieldKey, message);
        }
    }

    private void validateRealEstateLeaseTermFormat(ValidationResult result, String fieldKey, String rawValue) {
        String normalized = StringUtils.trimToEmpty(rawValue);
        if (StringUtils.isBlank(normalized)) {
            return;
        }

        Matcher matcher = REAL_ESTATE_LEASE_TERM_PATTERN.matcher(normalized);
        if (!matcher.matches()) {
            addFinding(result, "ERROR", "real-estate-lease-field-format", fieldKey,
                    "不动产租赁租赁期起止必须符合 yyyy-MM-dd 空格 yyyy-MM-dd，或兼容 PDF 票面展示的 yyyy-MM-dd至yyyy-MM-dd");
            return;
        }

        if (!isValidDate(matcher.group("start"), REAL_ESTATE_LEASE_DATE_FORMATTER, 10)
                || !isValidDate(matcher.group("end"), REAL_ESTATE_LEASE_DATE_FORMATTER, 10)) {
            addFinding(result, "ERROR", "real-estate-lease-field-format", fieldKey,
                    "不动产租赁租赁期起止中的起止日期必须符合 yyyy-MM-dd");
        }
    }

    private void validateTextMaxLength(ValidationResult result, String ruleId, String fieldKey, String rawValue,
            int maxLength, String message) {
        String normalized = StringUtils.trimToEmpty(rawValue);
        if (StringUtils.isBlank(normalized)) {
            return;
        }
        if (normalized.length() > maxLength) {
            addFinding(result, "ERROR", ruleId, fieldKey, message);
        }
    }

    private void validateDecimalMaxPrecisionScale(ValidationResult result, String ruleId, String fieldKey,
            BigDecimal rawValue, int maxPrecision, int maxScale, String message) {
        if (rawValue == null) {
            return;
        }

        BigDecimal normalized = rawValue.abs();
        int precision = normalized.precision();
        int scale = Math.max(0, normalized.scale());
        if (precision > maxPrecision || scale > maxScale) {
            addFinding(result, "ERROR", ruleId, fieldKey, message);
        }
    }

    private void validateNormalizedDecimalMaxPrecisionScale(ValidationResult result, String ruleId, String fieldKey,
            BigDecimal rawValue, int maxPrecision, int maxScale, String message) {
        if (rawValue == null) {
            return;
        }

        BigDecimal normalized = rawValue.abs().stripTrailingZeros();
        int precision = normalized.precision();
        int scale = Math.max(0, normalized.scale());
        if (precision > maxPrecision || scale > maxScale) {
            addFinding(result, "ERROR", ruleId, fieldKey, message);
        }
    }

    private void addFinding(ValidationResult result, String severity, String ruleId, String fieldKey, String message) {
        Finding finding = new Finding();
        finding.severity = severity;
        finding.ruleId = ruleId;
        finding.fieldKey = fieldKey;
        finding.message = message;
        result.findings.add(finding);
    }
}

