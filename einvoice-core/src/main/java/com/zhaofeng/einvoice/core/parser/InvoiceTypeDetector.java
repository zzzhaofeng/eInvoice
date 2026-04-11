package com.zhaofeng.einvoice.core.parser;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;

import com.zhaofeng.einvoice.core.model.InvoiceDocument;
import com.zhaofeng.einvoice.core.model.SourceFormat;
import com.zhaofeng.einvoice.core.spec.SpecAssetModels;
import com.zhaofeng.einvoice.core.spec.SpecCatalog;
import com.zhaofeng.einvoice.core.support.FieldPathAccessor;

/**
 * 票种识别器。
 * 这里只负责综合标题、标签、XML marker 与已命中的 PDF profile 判断票种，
 * 不直接承担字段抽取。
 */
public class InvoiceTypeDetector {

    private static final Map<String, Pattern> MARKER_BOUNDARY_PATTERNS = new ConcurrentHashMap<>();

    private static final String NORMAL_INVOICE_KEYWORD = "普通发票";
    private static final String SPECIAL_INVOICE_KEYWORD = "专用发票";
    private static final String VAT_SPECIAL_INVOICE_KEYWORD = "增值税专用发票";
    private static final String DIFFERENTIAL_TAXATION_LABEL = "差额征税";

    private final SpecCatalog specCatalog;

    public InvoiceTypeDetector(SpecCatalog specCatalog) {
        this.specCatalog = specCatalog;
    }

    // 主入口：先做注册表打分，再走头部编码兜底，最后决定是否覆盖 invoiceTypeName。
    public void detect(InvoiceDocument document, String referenceText) {
        String combinedText = buildReferenceText(document, referenceText);
        SpecAssetModels.InvoiceTypeDefinition bestMatch = null;
        SpecAssetModels.InvoiceTypeDefinition bestPrimaryMatch = null;
        int bestScore = -1;
        int bestPrimaryScore = -1;
        for (SpecAssetModels.InvoiceTypeDefinition invoiceType : specCatalog.getInvoiceTypes()) {
            int score = calculateScore(document, combinedText, invoiceType);
            if (score > bestScore) {
                bestScore = score;
                bestMatch = invoiceType;
            }
            if (!isOverlay(invoiceType) && score > bestPrimaryScore) {
                bestPrimaryScore = score;
                bestPrimaryMatch = invoiceType;
            }
        }

        SpecAssetModels.InvoiceTypeDefinition fallbackMatch = fallbackInvoiceType(document, combinedText);
        SpecAssetModels.InvoiceTypeDefinition effectiveMatch = chooseEffectiveMatch(bestPrimaryMatch, bestPrimaryScore,
                fallbackMatch);

        if (effectiveMatch != null
                && shouldOverrideInvoiceTypeName(document.documentInfo.invoiceTypeName, effectiveMatch)) {
            document.documentInfo.invoiceTypeName = effectiveMatch.name;
            FieldPathAccessor.recordSource(document, "documentInfo.invoiceTypeName", resolveSourceFormat(document),
                    "invoice-type-detection", "由票种注册表、标签和模板综合识别得到");
        }
        if (bestMatch != null || effectiveMatch != null) {
            document.parseMetadata.invoiceTypeDetectedFrom = "registry";
        }
    }

    // 分数越高，说明当前票种与标题关键字、标签、XML 节点和已命中的 profile 越一致。
    private int calculateScore(InvoiceDocument document, String combinedText,
            SpecAssetModels.InvoiceTypeDefinition invoiceType) {
        int score = 0;
        boolean allowKeywordScore = shouldUseKeywordScore(document, combinedText, invoiceType);
        if (allowKeywordScore) {
            for (String keyword : invoiceType.titleKeywords) {
                if (shouldIgnoreKeywordScore(invoiceType, keyword)) {
                    continue;
                }
                if (combinedText.contains(keyword)) {
                    score += 2;
                }
            }
            for (String keyword : invoiceType.pdfKeywords) {
                if (shouldIgnoreKeywordScore(invoiceType, keyword)) {
                    continue;
                }
                if (combinedText.contains(keyword)) {
                    score += 1;
                }
            }
        }
        for (String marker : invoiceType.xmlMarkers) {
            if (markerMatches(combinedText, marker)) {
                score += 5;
            }
        }
        if (!invoiceType.hiddenLabel && labelMatches(document.documentInfo.label, invoiceType)) {
            score += 4;
        }
        if (StringUtils.isNotBlank(document.parseMetadata.matchedTemplateId)
                && specCatalog.pdfProfileMatchesInvoiceType(document.parseMetadata.matchedTemplateId,
                        invoiceType.code)) {
            score += 6;
        }
        return score;
    }

    private boolean shouldIgnoreKeywordScore(SpecAssetModels.InvoiceTypeDefinition invoiceType, String keyword) {
        return "base".equalsIgnoreCase(invoiceType.category) && "电子发票".equals(keyword);
    }

    // 隐性标签票种不能靠卖方名称、备注等弱上下文中的关键词直接提级。
    // 只有当 XML/OFD 结构节点已出现，或 PDF profile 已经被显式/强信号识别后，才允许再使用这些关键词加分。
    private boolean shouldUseKeywordScore(InvoiceDocument document, String combinedText,
            SpecAssetModels.InvoiceTypeDefinition invoiceType) {
        if (!invoiceType.hiddenLabel) {
            return true;
        }
        return hasStructuredMarker(combinedText, invoiceType) || matchesRecognizedPdfProfile(document, invoiceType);
    }

    private boolean hasStructuredMarker(String combinedText, SpecAssetModels.InvoiceTypeDefinition invoiceType) {
        return invoiceType.xmlMarkers.stream()
                .filter(StringUtils::isNotBlank)
                .anyMatch(marker -> markerMatches(combinedText, marker));
    }

    private boolean matchesRecognizedPdfProfile(InvoiceDocument document,
            SpecAssetModels.InvoiceTypeDefinition invoiceType) {
        return StringUtils.isNotBlank(document.parseMetadata.matchedTemplateId)
                && specCatalog.pdfProfileMatchesInvoiceType(document.parseMetadata.matchedTemplateId,
                        invoiceType.code);
    }

    // 当注册表打分不够强时，退回到头部编码和基础标题关键字做保守兜底。
    private SpecAssetModels.InvoiceTypeDefinition fallbackInvoiceType(InvoiceDocument document, String combinedText) {
        if ("05".equals(StringUtils.trimToEmpty(document.documentInfo.generalOrSpecialVatCode))) {
            return specCatalog.findInvoiceTypeByCode("railway").orElse(null);
        }
        if ("06".equals(StringUtils.trimToEmpty(document.documentInfo.generalOrSpecialVatCode))) {
            return specCatalog.findInvoiceTypeByCode("civil_aviation").orElse(null);
        }
        if ("01".equals(StringUtils.trimToEmpty(document.documentInfo.generalOrSpecialVatCode))) {
            return specCatalog.findInvoiceTypeByCode("digital_special").orElse(null);
        }
        if ("02".equals(StringUtils.trimToEmpty(document.documentInfo.generalOrSpecialVatCode))) {
            return specCatalog.findInvoiceTypeByCode("digital_normal").orElse(null);
        }
        if ("01".equals(StringUtils.trimToEmpty(document.documentInfo.invoiceTypeCode))) {
            return specCatalog.findInvoiceTypeByCode("digital_special").orElse(null);
        }
        if ("02".equals(StringUtils.trimToEmpty(document.documentInfo.invoiceTypeCode))) {
            return specCatalog.findInvoiceTypeByCode("digital_normal").orElse(null);
        }
        if (containsAny(combinedText, VAT_SPECIAL_INVOICE_KEYWORD, SPECIAL_INVOICE_KEYWORD)) {
            return specCatalog.findInvoiceTypeByCode("digital_special").orElse(null);
        }
        return specCatalog.findInvoiceTypeByCode("digital_normal").orElse(null);
    }

    // 具体票种优先于 base 票种；如果主链分数不足，就使用更稳的 fallback 结果。
    private SpecAssetModels.InvoiceTypeDefinition chooseEffectiveMatch(
            SpecAssetModels.InvoiceTypeDefinition bestPrimaryMatch,
            int bestPrimaryScore,
            SpecAssetModels.InvoiceTypeDefinition fallbackMatch) {
        if (bestPrimaryScore <= 0) {
            return fallbackMatch;
        }
        if (fallbackMatch != null
                && isSpecific(fallbackMatch)
                && (bestPrimaryMatch == null || !isSpecific(bestPrimaryMatch))) {
            return fallbackMatch;
        }
        return bestPrimaryMatch;
    }

    private boolean labelMatches(String label, SpecAssetModels.InvoiceTypeDefinition invoiceType) {
        if (StringUtils.isBlank(label)) {
            return false;
        }
        if (StringUtils.isNotBlank(invoiceType.tagText) && label.contains(invoiceType.tagText)) {
            return true;
        }
        return "differential_taxation".equals(invoiceType.code) && label.contains(DIFFERENTIAL_TAXATION_LABEL);
    }

    // 只在当前值为空、仍是基础票种名，或当前名称不在注册表内时，才允许 detector 回写名称。
    private boolean shouldOverrideInvoiceTypeName(String currentValue, SpecAssetModels.InvoiceTypeDefinition detectedType) {
        if (detectedType == null || isOverlay(detectedType)) {
            return false;
        }
        if (StringUtils.isBlank(currentValue)) {
            return true;
        }
        if (StringUtils.equals(currentValue, detectedType.name)) {
            return false;
        }
        if (isSpecific(detectedType)) {
            return isBaseInvoiceTypeName(currentValue) || !isKnownInvoiceTypeName(currentValue);
        }
        return false;
    }

    private boolean isKnownInvoiceTypeName(String currentValue) {
        return specCatalog.getInvoiceTypes().stream()
                .map(invoiceType -> invoiceType.name)
                .anyMatch(currentValue::equals);
    }

    private boolean isBaseInvoiceTypeName(String currentValue) {
        return matchesRegistryName(currentValue, "digital_normal")
                || matchesRegistryName(currentValue, "digital_special")
                || containsAny(currentValue, NORMAL_INVOICE_KEYWORD, SPECIAL_INVOICE_KEYWORD,
                        VAT_SPECIAL_INVOICE_KEYWORD);
    }

    private boolean matchesRegistryName(String currentValue, String invoiceTypeCode) {
        return specCatalog.findInvoiceTypeByCode(invoiceTypeCode)
                .map(invoiceType -> StringUtils.equals(currentValue, invoiceType.name))
                .orElse(false);
    }

    private boolean isSpecific(SpecAssetModels.InvoiceTypeDefinition invoiceType) {
        return "specific".equalsIgnoreCase(invoiceType.category);
    }

    private boolean isOverlay(SpecAssetModels.InvoiceTypeDefinition invoiceType) {
        return "overlay".equalsIgnoreCase(invoiceType.category);
    }

    private boolean containsAny(String value, String... keywords) {
        if (StringUtils.isBlank(value)) {
            return false;
        }
        for (String keyword : keywords) {
            if (value.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private boolean markerMatches(String combinedText, String marker) {
        if (StringUtils.isBlank(combinedText) || StringUtils.isBlank(marker)) {
            return false;
        }
        if (marker.indexOf('<') >= 0 || marker.indexOf('>') >= 0 || marker.indexOf('=') >= 0
                || marker.indexOf(' ') >= 0) {
            return combinedText.contains(marker);
        }
        return MARKER_BOUNDARY_PATTERNS
                .computeIfAbsent(marker,
                        key -> Pattern.compile("(?<![A-Za-z0-9_-])" + Pattern.quote(key) + "(?![A-Za-z0-9_-])"))
                .matcher(combinedText)
                .find();
    }

    // 把头部、备注、specificInfo 原始树和外部参考文本拼成一份识别语料，避免单一来源误判。
    private String buildReferenceText(InvoiceDocument document, String referenceText) {
        StringBuilder builder = new StringBuilder();
        append(builder, document.documentInfo.title);
        append(builder, document.documentInfo.invoiceTypeName);
        append(builder, document.documentInfo.invoiceTypeCode);
        append(builder, document.documentInfo.eInvoiceTypeCode);
        append(builder, document.documentInfo.eInvoiceTypeName);
        append(builder, document.documentInfo.generalOrSpecialVatCode);
        append(builder, document.documentInfo.generalOrSpecialVatName);
        append(builder, document.documentInfo.label);
        append(builder, document.remarks.remark);
        append(builder, document.specificInfo.raw.toString());
        append(builder, document.additionalInfo.raw.toString());
        append(builder, referenceText);
        return builder.toString();
    }

    private void append(StringBuilder builder, String value) {
        if (StringUtils.isNotBlank(value)) {
            builder.append(value).append(' ');
        }
    }

    private SourceFormat resolveSourceFormat(InvoiceDocument document) {
        if (document != null && StringUtils.isNotBlank(document.parseMetadata.sourceFormat)) {
            try {
                return SourceFormat.valueOf(document.parseMetadata.sourceFormat);
            } catch (IllegalArgumentException ignored) {
                return SourceFormat.AUTO;
            }
        }
        return SourceFormat.AUTO;
    }
}
