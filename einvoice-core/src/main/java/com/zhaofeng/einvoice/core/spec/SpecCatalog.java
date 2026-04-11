package com.zhaofeng.einvoice.core.spec;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.apache.commons.lang3.StringUtils;

import com.zhaofeng.einvoice.core.model.InvoiceParseException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 规范资产目录。
 * 统一负责加载字段目录、票种注册表、XML 映射、校验规则、二维码规则、规范矩阵和 PDF 版式 profile，
 * 并向解析器、校验器和测试提供同一份只读真值。
 */
public class SpecCatalog {

    private static final String SPEC_ROOT = "spec/";
    private static final String PDF_PROFILE_ROOT = SPEC_ROOT + "pdf-layout-profiles/";

    private final ObjectMapper objectMapper = new ObjectMapper()
            .findAndRegisterModules()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private final List<SpecAssetModels.FieldCatalogEntry> fieldCatalog;
    private final List<SpecAssetModels.InvoiceTypeDefinition> invoiceTypeRegistry;
    private final List<SpecAssetModels.XmlFieldMappingDefinition> xmlMappingRegistry;
    private final List<SpecAssetModels.PdfLayoutProfileDefinition> pdfLayoutProfiles;
    private final List<SpecAssetModels.ValidationRuleDefinition> validationRules;
    private final List<SpecAssetModels.QrRuleDefinition> qrRules;
    private final List<SpecAssetModels.QrCrcEvidenceEntry> qrCrcEvidenceCatalog;
    private final List<SpecAssetModels.NormativeMatrixEntry> normativeMatrix;

    private final Map<String, SpecAssetModels.FieldCatalogEntry> fieldCatalogByKey;
    private final Map<String, SpecAssetModels.InvoiceTypeDefinition> invoiceTypeByCode;
    private final Map<String, SpecAssetModels.PdfLayoutProfileDefinition> pdfProfileById;
    private final Map<String, SpecAssetModels.NormativeMatrixEntry> normativeMatrixByKey;
    private final Map<String, SpecAssetModels.ValidationRuleDefinition> validationRuleById;
    private final Map<String, PdfProfileDetectionSpec> pdfProfileDetectionSpecById;
    private final Map<String, List<SpecAssetModels.NormativeMatrixEntry>> nonNormativeMatrixEntriesByInvoiceType;
    private final Map<String, List<SpecAssetModels.QrCrcEvidenceEntry>> qrCrcEvidenceByRawPayload;
    private final Map<String, List<SpecAssetModels.QrCrcEvidenceEntry>> qrCrcEvidenceBySampleName;
    private final Map<String, List<SpecAssetModels.QrCrcEvidenceEntry>> qrCrcEvidenceByInvoiceTypeCode;
    private final Set<String> xmlMappedFieldKeys;
    private final Map<String, Set<String>> pdfProfileRuleFieldKeysById;
    private final Map<String, Set<String>> pdfProfileSupportedFieldKeysById;
    private final Map<String, List<String>> pdfProfileUnsupportedFieldPatternsById;

    // 启动时一次性装载所有规范资产，并建立按 key / code / profileId 的索引。
    public SpecCatalog() {
        this.fieldCatalog = immutable(loadList("field-catalog.json",
                new TypeReference<List<SpecAssetModels.FieldCatalogEntry>>() {
                }));
        this.invoiceTypeRegistry = immutable(loadList("invoice-type-registry.json",
                new TypeReference<List<SpecAssetModels.InvoiceTypeDefinition>>() {
                }));
        this.xmlMappingRegistry = immutable(loadList("xml-mapping-registry.json",
                new TypeReference<List<SpecAssetModels.XmlFieldMappingDefinition>>() {
                }));
        this.validationRules = immutable(loadList("validation-rule-catalog.json",
                new TypeReference<List<SpecAssetModels.ValidationRuleDefinition>>() {
                }));
        this.qrRules = immutable(loadList("qr-rule-catalog.json",
                new TypeReference<List<SpecAssetModels.QrRuleDefinition>>() {
                }));
        this.qrCrcEvidenceCatalog = immutable(loadList("qr-crc-evidence-catalog.json",
                new TypeReference<List<SpecAssetModels.QrCrcEvidenceEntry>>() {
                }));
        this.normativeMatrix = immutable(loadList("normative-matrix.json",
                new TypeReference<List<SpecAssetModels.NormativeMatrixEntry>>() {
                }));
        this.pdfLayoutProfiles = immutable(loadPdfLayoutProfiles());

        this.fieldCatalogByKey = immutableMap(indexBy(fieldCatalog, item -> item.key));
        this.invoiceTypeByCode = immutableMap(indexBy(invoiceTypeRegistry, item -> item.code));
        this.pdfProfileById = immutableMap(indexBy(pdfLayoutProfiles, item -> item.id));
        this.normativeMatrixByKey = immutableMap(indexBy(normativeMatrix, item -> item.key));
        this.validationRuleById = immutableMap(indexBy(validationRules, item -> item.id));
        this.pdfProfileDetectionSpecById = immutableMap(indexPdfProfileDetectionSpecs(pdfLayoutProfiles));
        this.nonNormativeMatrixEntriesByInvoiceType = immutableMap(indexNonNormativeMatrixEntriesByInvoiceType(normativeMatrix));
        this.qrCrcEvidenceByRawPayload = immutableMap(indexQrCrcEvidenceByRawPayload(qrCrcEvidenceCatalog));
        this.qrCrcEvidenceBySampleName = immutableMap(indexQrCrcEvidenceBySampleName(qrCrcEvidenceCatalog));
        this.qrCrcEvidenceByInvoiceTypeCode = immutableMap(indexQrCrcEvidenceByInvoiceTypeCode(qrCrcEvidenceCatalog));
        this.xmlMappedFieldKeys = Set.copyOf(xmlMappingRegistry.stream()
                .map(item -> item.fieldKey)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet()));
        this.pdfProfileRuleFieldKeysById = immutableMap(indexPdfProfileRuleFieldKeys(pdfLayoutProfiles));
        this.pdfProfileSupportedFieldKeysById = immutableMap(indexPdfProfileSupportedFieldKeys(pdfLayoutProfiles));
        this.pdfProfileUnsupportedFieldPatternsById = immutableMap(indexPdfProfileUnsupportedFieldPatterns(pdfLayoutProfiles));
    }

    public List<SpecAssetModels.FieldCatalogEntry> getFieldCatalog() {
        return fieldCatalog;
    }

    public List<SpecAssetModels.InvoiceTypeDefinition> getInvoiceTypes() {
        return invoiceTypeRegistry;
    }

    public List<SpecAssetModels.XmlFieldMappingDefinition> getXmlMappings() {
        return xmlMappingRegistry;
    }

    public List<SpecAssetModels.InvoiceTypeDefinition> getInvoiceTypeRegistry() {
        return invoiceTypeRegistry;
    }

    public List<SpecAssetModels.XmlFieldMappingDefinition> getXmlMappingRegistry() {
        return xmlMappingRegistry;
    }

    public List<SpecAssetModels.PdfLayoutProfileDefinition> getPdfLayoutProfiles() {
        return pdfLayoutProfiles;
    }

    public List<SpecAssetModels.ValidationRuleDefinition> getValidationRules() {
        return validationRules;
    }

    public List<SpecAssetModels.QrRuleDefinition> getQrRules() {
        return qrRules;
    }

    public List<SpecAssetModels.QrCrcEvidenceEntry> getQrCrcEvidenceCatalog() {
        return qrCrcEvidenceCatalog;
    }

    public List<SpecAssetModels.NormativeMatrixEntry> getNormativeMatrix() {
        return normativeMatrix;
    }

    public Optional<SpecAssetModels.FieldCatalogEntry> findField(String key) {
        return Optional.ofNullable(fieldCatalogByKey.get(key));
    }

    public Optional<SpecAssetModels.InvoiceTypeDefinition> findInvoiceType(String code) {
        return Optional.ofNullable(invoiceTypeByCode.get(code));
    }

    public Optional<SpecAssetModels.InvoiceTypeDefinition> findInvoiceTypeByCode(String code) {
        return findInvoiceType(code);
    }

    public Optional<SpecAssetModels.PdfLayoutProfileDefinition> findPdfLayoutProfile(String id) {
        return Optional.ofNullable(pdfProfileById.get(id));
    }

    public Optional<SpecAssetModels.NormativeMatrixEntry> findNormativeMatrixEntry(String key) {
        return Optional.ofNullable(normativeMatrixByKey.get(key));
    }

    public Optional<SpecAssetModels.QrCrcEvidenceEntry> findQrCrcEvidence(String sampleName, String rawPayload,
            String observedCrc, String invoiceTypeCode) {
        LinkedHashSet<SpecAssetModels.QrCrcEvidenceEntry> candidates = new LinkedHashSet<>();
        appendQrCrcEvidenceCandidates(candidates, qrCrcEvidenceByRawPayload, normalizeLookupKey(rawPayload));
        appendQrCrcEvidenceCandidates(candidates, qrCrcEvidenceBySampleName, normalizeSampleName(sampleName));
        appendQrCrcEvidenceCandidates(candidates, qrCrcEvidenceByInvoiceTypeCode, normalizeLookupKey(invoiceTypeCode));
        if (candidates.isEmpty()) {
            candidates.addAll(qrCrcEvidenceCatalog);
        }
        return candidates.stream()
                .filter(entry -> matchesQrCrcEvidence(entry, sampleName, rawPayload, observedCrc, invoiceTypeCode))
                .findFirst();
    }

    // PDF profile 选择遵循“显式 templateId 优先，否则按关键字命中度自动挑选”的固定策略。
    public SpecAssetModels.PdfLayoutProfileDefinition resolvePdfLayoutProfile(String templateId, String text) {
        if (templateId != null && !templateId.isBlank() && !"AUTO".equalsIgnoreCase(templateId)) {
            return findPdfLayoutProfile(templateId)
                    .orElseThrow(() -> new InvoiceParseException("Unknown PDF template id: " + templateId));
        }

        ProfileResolutionContext context = new ProfileResolutionContext(text);
        SpecAssetModels.PdfLayoutProfileDefinition selectedProfile = null;
        ProfileResolutionScore selectedScore = null;
        for (SpecAssetModels.PdfLayoutProfileDefinition profile : pdfLayoutProfiles) {
            if (!requiredKeywordsSatisfied(profile, context)) {
                continue;
            }
            ProfileResolutionScore score = profileResolutionScore(profile, context);
            if (selectedScore == null || score.compareTo(selectedScore) > 0) {
                selectedProfile = profile;
                selectedScore = score;
            }
        }
        if (selectedProfile == null) {
            throw new InvoiceParseException("No PDF layout profile is configured");
        }
        return selectedProfile;
    }

    public boolean pdfProfileSupportsField(String profileId, String fieldKey) {
        if (!pdfProfileById.containsKey(profileId)) {
            return false;
        }

        boolean unsupported = pdfProfileUnsupportedFieldPatternsById.getOrDefault(profileId, List.of()).stream()
                .anyMatch(pattern -> wildcardMatch(pattern, fieldKey));
        if (unsupported) {
            return false;
        }

        return pdfProfileRuleFieldKeysById.getOrDefault(profileId, Set.of()).contains(fieldKey)
                || pdfProfileSupportedFieldKeysById.getOrDefault(profileId, Set.of()).contains(fieldKey)
                || "lineItems".equals(fieldKey)
                || fieldKey.startsWith("lineItems.")
                || fieldKey.startsWith("documentInfo.qrInfo.");
    }

    public boolean pdfProfileMatchesInvoiceType(String profileId, String invoiceTypeCode) {
        return findPdfLayoutProfile(profileId)
                .map(profile -> profile.invoiceTypes.contains(invoiceTypeCode))
                .orElse(false);
    }

    public boolean hasXmlMapping(String fieldKey) {
        return xmlMappedFieldKeys.contains(fieldKey);
    }

    public Optional<SpecAssetModels.ValidationRuleDefinition> findValidationRule(String ruleId) {
        return Optional.ofNullable(validationRuleById.get(ruleId));
    }

    // 把规范矩阵中的非 normative 条目标记回 parseMetadata，便于后续审计降级和证据门禁。
    public List<String> resolveEvidenceFlags(List<String> invoiceTypes, com.zhaofeng.einvoice.core.model.SourceFormat sourceFormat) {
        if (invoiceTypes == null || invoiceTypes.isEmpty() || sourceFormat == null) {
            return List.of();
        }
        LinkedHashSet<String> flags = new LinkedHashSet<>();
        for (String invoiceType : invoiceTypes) {
            for (SpecAssetModels.NormativeMatrixEntry entry :
                    nonNormativeMatrixEntriesByInvoiceType.getOrDefault(invoiceType, List.of())) {
                if (entry.appliesTo.isEmpty() || entry.appliesTo.contains(sourceFormat.name())) {
                    flags.add(entry.evidenceStatus + ":" + entry.key);
                }
            }
        }
        return List.copyOf(flags);
    }

    private int keywordMatchCount(SpecAssetModels.PdfLayoutProfileDefinition profile, ProfileResolutionContext context) {
        PdfProfileDetectionSpec detectionSpec = detectionSpec(profile);
        int score = 0;
        for (String keyword : detectionSpec.detectionKeywords()) {
            if (context.containsKeyword(keyword)) {
                score++;
            }
        }
        return score;
    }

    private double keywordCoverageRatio(SpecAssetModels.PdfLayoutProfileDefinition profile,
            ProfileResolutionContext context) {
        PdfProfileDetectionSpec detectionSpec = detectionSpec(profile);
        if (detectionSpec.detectionKeywords().isEmpty()) {
            return 0.0d;
        }
        return (double) keywordMatchCount(profile, context) / detectionSpec.detectionKeywords().size();
    }

    // requiredKeywords / requiredAnyKeywords 是 profile 自动识别的硬门槛，不满足就不能进入该版式主链。
    private boolean requiredKeywordsSatisfied(SpecAssetModels.PdfLayoutProfileDefinition profile, String text) {
        String referenceText = text == null ? "" : text;
        Object requiredKeywords = profile.attributes.get("requiredKeywords");
        if (requiredKeywords instanceof List<?> keywords && keywords.stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .anyMatch(keyword -> !referenceText.contains(keyword))) {
            return false;
        }
        Object requiredAnyKeywords = profile.attributes.get("requiredAnyKeywords");
        if (!(requiredAnyKeywords instanceof List<?> anyKeywords)) {
            return true;
        }
        List<String> keywordValues = anyKeywords.stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .toList();
        if (keywordValues.isEmpty()) {
            return true;
        }
        Object keywordScope = profile.attributes.get("requiredAnyKeywordScope");
        if ("line-item-lines".equals(keywordScope)) {
            return matchesRequiredAnyKeywordInLineItemContext(keywordValues, referenceText);
        }
        return keywordValues.stream().anyMatch(referenceText::contains);
    }

    private int requiredKeywordCount(SpecAssetModels.PdfLayoutProfileDefinition profile) {
        Object requiredKeywords = profile.attributes.get("requiredKeywords");
        if (!(requiredKeywords instanceof List<?> keywords)) {
            return 0;
        }
        return (int) keywords.stream()
                .filter(String.class::isInstance)
                .count();
    }

    private int requiredAnyKeywordCount(SpecAssetModels.PdfLayoutProfileDefinition profile) {
        Object requiredAnyKeywords = profile.attributes.get("requiredAnyKeywords");
        if (!(requiredAnyKeywords instanceof List<?> keywords)) {
            return 0;
        }
        return (int) keywords.stream()
                .filter(String.class::isInstance)
                .count();
    }

    private boolean matchesRequiredAnyKeywordInLineItemContext(List<String> keywords, String referenceText) {
        boolean inLineItemSection = false;
        for (String line : referenceText.lines()
                .map(String::trim)
                .filter(StringUtils::isNotBlank)
                .toList()) {
            if (line.contains("项目名称")) {
                inLineItemSection = true;
                if (keywords.stream().anyMatch(line::contains)) {
                    return true;
                }
                continue;
            }
            if (inLineItemSection && isLineItemBoundary(line)) {
                inLineItemSection = false;
            }
            if (inLineItemSection && keywords.stream().anyMatch(line::contains)) {
                return true;
            }
            if (line.startsWith("*") && keywords.stream().anyMatch(line::contains)) {
                return true;
            }
        }
        return false;
    }

    private boolean requiredKeywordsSatisfied(SpecAssetModels.PdfLayoutProfileDefinition profile,
            ProfileResolutionContext context) {
        PdfProfileDetectionSpec detectionSpec = detectionSpec(profile);
        if (detectionSpec.requiredKeywords().stream().anyMatch(keyword -> !context.containsKeyword(keyword))) {
            return false;
        }
        if (detectionSpec.requiredAnyKeywords().isEmpty()) {
            return true;
        }
        if ("line-item-lines".equals(detectionSpec.requiredAnyKeywordScope())) {
            return context.matchesRequiredAnyKeywordInLineItemContext(detectionSpec.requiredAnyKeywords());
        }
        return context.matchesAnyKeyword(detectionSpec.requiredAnyKeywords());
    }

    private ProfileResolutionScore profileResolutionScore(SpecAssetModels.PdfLayoutProfileDefinition profile,
            ProfileResolutionContext context) {
        PdfProfileDetectionSpec detectionSpec = detectionSpec(profile);
        return new ProfileResolutionScore(
                keywordMatchCount(profile, context),
                detectionSpec.requiredKeywords().size(),
                detectionSpec.requiredAnyKeywords().size(),
                keywordCoverageRatio(profile, context));
    }

    private PdfProfileDetectionSpec detectionSpec(SpecAssetModels.PdfLayoutProfileDefinition profile) {
        PdfProfileDetectionSpec detectionSpec = pdfProfileDetectionSpecById.get(profile.id);
        return detectionSpec == null ? PdfProfileDetectionSpec.from(profile) : detectionSpec;
    }

    private void appendQrCrcEvidenceCandidates(LinkedHashSet<SpecAssetModels.QrCrcEvidenceEntry> candidates,
            Map<String, List<SpecAssetModels.QrCrcEvidenceEntry>> index,
            String key) {
        if (StringUtils.isBlank(key)) {
            return;
        }
        candidates.addAll(index.getOrDefault(key, List.of()));
    }

    private String normalizeLookupKey(String value) {
        return StringUtils.trimToNull(value);
    }

    private String normalizeSampleName(String value) {
        String normalized = normalizeLookupKey(value);
        return normalized == null ? null : StringUtils.lowerCase(normalized);
    }

    private boolean isLineItemBoundary(String line) {
        return line.startsWith("合计")
                || line.startsWith("税额")
                || line.startsWith("价税合计")
                || line.startsWith("备注")
                || line.startsWith("收款人")
                || line.startsWith("复核人")
                || line.startsWith("开票人")
                || line.startsWith("销售方")
                || line.startsWith("购买方");
    }

    private boolean wildcardMatch(String pattern, String fieldKey) {
        if (pattern.endsWith(".*")) {
            return fieldKey.startsWith(pattern.substring(0, pattern.length() - 1));
        }
        return pattern.equals(fieldKey);
    }

    private boolean matchesQrCrcEvidence(SpecAssetModels.QrCrcEvidenceEntry entry, String sampleName, String rawPayload,
            String observedCrc, String invoiceTypeCode) {
        if (entry == null) {
            return false;
        }
        if (StringUtils.isNotBlank(entry.rawPayload)
                && !StringUtils.equals(entry.rawPayload, StringUtils.trimToEmpty(rawPayload))) {
            return false;
        }
        if (StringUtils.isNotBlank(entry.sampleName)
                && !StringUtils.equalsIgnoreCase(entry.sampleName, StringUtils.trimToEmpty(sampleName))) {
            return false;
        }
        if (StringUtils.isNotBlank(entry.observedCrc)
                && !StringUtils.equalsIgnoreCase(entry.observedCrc, StringUtils.trimToEmpty(observedCrc))) {
            return false;
        }
        if (StringUtils.isNotBlank(entry.invoiceTypeCode)
                && !StringUtils.equals(entry.invoiceTypeCode, StringUtils.trimToEmpty(invoiceTypeCode))) {
            return false;
        }
        return StringUtils.isNotBlank(entry.rawPayload) || StringUtils.isNotBlank(entry.sampleName);
    }

    private List<String> supportedFields(SpecAssetModels.PdfLayoutProfileDefinition profile) {
        Object supportedFields = profile.attributes.get("supportedFields");
        if (!(supportedFields instanceof List<?> values)) {
            return List.of();
        }
        return values.stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .toList();
    }

    private Map<String, Set<String>> indexPdfProfileRuleFieldKeys(
            List<SpecAssetModels.PdfLayoutProfileDefinition> profiles) {
        Map<String, Set<String>> index = new LinkedHashMap<>();
        for (SpecAssetModels.PdfLayoutProfileDefinition profile : profiles) {
            Set<String> fieldKeys = profile.fieldRules.stream()
                    .map(rule -> rule.fieldKey)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
            index.put(profile.id, Set.copyOf(fieldKeys));
        }
        return index;
    }

    private Map<String, Set<String>> indexPdfProfileSupportedFieldKeys(
            List<SpecAssetModels.PdfLayoutProfileDefinition> profiles) {
        Map<String, Set<String>> index = new LinkedHashMap<>();
        for (SpecAssetModels.PdfLayoutProfileDefinition profile : profiles) {
            index.put(profile.id, Set.copyOf(supportedFields(profile)));
        }
        return index;
    }

    private Map<String, List<String>> indexPdfProfileUnsupportedFieldPatterns(
            List<SpecAssetModels.PdfLayoutProfileDefinition> profiles) {
        Map<String, List<String>> index = new LinkedHashMap<>();
        for (SpecAssetModels.PdfLayoutProfileDefinition profile : profiles) {
            index.put(profile.id, List.copyOf(profile.unsupportedFields));
        }
        return index;
    }

    private Map<String, PdfProfileDetectionSpec> indexPdfProfileDetectionSpecs(
            List<SpecAssetModels.PdfLayoutProfileDefinition> profiles) {
        Map<String, PdfProfileDetectionSpec> index = new LinkedHashMap<>();
        for (SpecAssetModels.PdfLayoutProfileDefinition profile : profiles) {
            index.put(profile.id, PdfProfileDetectionSpec.from(profile));
        }
        return index;
    }

    private Map<String, List<SpecAssetModels.NormativeMatrixEntry>> indexNonNormativeMatrixEntriesByInvoiceType(
            List<SpecAssetModels.NormativeMatrixEntry> entries) {
        Map<String, List<SpecAssetModels.NormativeMatrixEntry>> index = new LinkedHashMap<>();
        for (SpecAssetModels.NormativeMatrixEntry entry : entries) {
            if (Objects.equals(entry.evidenceStatus, "normative")) {
                continue;
            }
            for (String invoiceType : entry.invoiceTypes) {
                if (StringUtils.isBlank(invoiceType)) {
                    continue;
                }
                index.computeIfAbsent(invoiceType, unused -> new ArrayList<>()).add(entry);
            }
        }
        return freezeMultiValueMap(index);
    }

    private Map<String, List<SpecAssetModels.QrCrcEvidenceEntry>> indexQrCrcEvidenceByRawPayload(
            List<SpecAssetModels.QrCrcEvidenceEntry> entries) {
        return indexQrCrcEvidence(entries, entry -> normalizeLookupKey(entry.rawPayload));
    }

    private Map<String, List<SpecAssetModels.QrCrcEvidenceEntry>> indexQrCrcEvidenceBySampleName(
            List<SpecAssetModels.QrCrcEvidenceEntry> entries) {
        return indexQrCrcEvidence(entries, entry -> normalizeSampleName(entry.sampleName));
    }

    private Map<String, List<SpecAssetModels.QrCrcEvidenceEntry>> indexQrCrcEvidenceByInvoiceTypeCode(
            List<SpecAssetModels.QrCrcEvidenceEntry> entries) {
        return indexQrCrcEvidence(entries, entry -> normalizeLookupKey(entry.invoiceTypeCode));
    }

    private Map<String, List<SpecAssetModels.QrCrcEvidenceEntry>> indexQrCrcEvidence(
            List<SpecAssetModels.QrCrcEvidenceEntry> entries,
            Function<SpecAssetModels.QrCrcEvidenceEntry, String> keyFunction) {
        Map<String, List<SpecAssetModels.QrCrcEvidenceEntry>> index = new LinkedHashMap<>();
        for (SpecAssetModels.QrCrcEvidenceEntry entry : entries) {
            String key = keyFunction.apply(entry);
            if (StringUtils.isBlank(key)) {
                continue;
            }
            index.computeIfAbsent(key, unused -> new ArrayList<>()).add(entry);
        }
        return freezeMultiValueMap(index);
    }

    private <V> Map<String, List<V>> freezeMultiValueMap(Map<String, List<V>> source) {
        Map<String, List<V>> frozen = new LinkedHashMap<>();
        source.forEach((key, values) -> frozen.put(key, List.copyOf(values)));
        return frozen;
    }

    private final class ProfileResolutionContext {
        private final String referenceText;
        private final List<String> trimmedNonBlankLines;
        private final Map<String, Boolean> keywordPresenceCache = new LinkedHashMap<>();
        private String lineItemContextText;

        private ProfileResolutionContext(String text) {
            this.referenceText = StringUtils.defaultString(text);
            this.trimmedNonBlankLines = this.referenceText.lines()
                    .map(String::trim)
                    .filter(StringUtils::isNotBlank)
                    .toList();
        }

        private boolean containsKeyword(String keyword) {
            if (StringUtils.isBlank(keyword)) {
                return false;
            }
            return keywordPresenceCache.computeIfAbsent(keyword, referenceText::contains);
        }

        private boolean matchesAnyKeyword(List<String> keywords) {
            return keywords.stream().anyMatch(this::containsKeyword);
        }

        private boolean matchesRequiredAnyKeywordInLineItemContext(List<String> keywords) {
            String contextText = lineItemContextText();
            return keywords.stream().anyMatch(contextText::contains);
        }

        private String lineItemContextText() {
            if (lineItemContextText == null) {
                StringBuilder builder = new StringBuilder();
                boolean inLineItemSection = false;
                for (String line : trimmedNonBlankLines) {
                    if (line.contains("项目名称")) {
                        inLineItemSection = true;
                        appendLine(builder, line);
                        continue;
                    }
                    if (inLineItemSection && isLineItemBoundary(line)) {
                        inLineItemSection = false;
                    }
                    if (inLineItemSection || line.startsWith("*")) {
                        appendLine(builder, line);
                    }
                }
                lineItemContextText = builder.toString();
            }
            return lineItemContextText;
        }

        private void appendLine(StringBuilder builder, String line) {
            if (StringUtils.isBlank(line)) {
                return;
            }
            if (builder.length() > 0) {
                builder.append('\n');
            }
            builder.append(line);
        }
    }

    private static final class ProfileResolutionScore implements Comparable<ProfileResolutionScore> {
        private final int keywordMatchCount;
        private final int requiredKeywordCount;
        private final int requiredAnyKeywordCount;
        private final double keywordCoverageRatio;

        private ProfileResolutionScore(int keywordMatchCount, int requiredKeywordCount,
                int requiredAnyKeywordCount, double keywordCoverageRatio) {
            this.keywordMatchCount = keywordMatchCount;
            this.requiredKeywordCount = requiredKeywordCount;
            this.requiredAnyKeywordCount = requiredAnyKeywordCount;
            this.keywordCoverageRatio = keywordCoverageRatio;
        }

        @Override
        public int compareTo(ProfileResolutionScore other) {
            if (other == null) {
                return 1;
            }
            int matchCountComparison = Integer.compare(keywordMatchCount, other.keywordMatchCount);
            if (matchCountComparison != 0) {
                return matchCountComparison;
            }
            int requiredKeywordComparison = Integer.compare(requiredKeywordCount, other.requiredKeywordCount);
            if (requiredKeywordComparison != 0) {
                return requiredKeywordComparison;
            }
            int requiredAnyKeywordComparison = Integer.compare(requiredAnyKeywordCount, other.requiredAnyKeywordCount);
            if (requiredAnyKeywordComparison != 0) {
                return requiredAnyKeywordComparison;
            }
            return Double.compare(keywordCoverageRatio, other.keywordCoverageRatio);
        }
    }

    private static final class PdfProfileDetectionSpec {
        private final List<String> detectionKeywords;
        private final List<String> requiredKeywords;
        private final List<String> requiredAnyKeywords;
        private final String requiredAnyKeywordScope;

        private PdfProfileDetectionSpec(List<String> detectionKeywords, List<String> requiredKeywords,
                List<String> requiredAnyKeywords, String requiredAnyKeywordScope) {
            this.detectionKeywords = detectionKeywords;
            this.requiredKeywords = requiredKeywords;
            this.requiredAnyKeywords = requiredAnyKeywords;
            this.requiredAnyKeywordScope = requiredAnyKeywordScope;
        }

        private List<String> detectionKeywords() {
            return detectionKeywords;
        }

        private List<String> requiredKeywords() {
            return requiredKeywords;
        }

        private List<String> requiredAnyKeywords() {
            return requiredAnyKeywords;
        }

        private String requiredAnyKeywordScope() {
            return requiredAnyKeywordScope;
        }

        private static PdfProfileDetectionSpec from(SpecAssetModels.PdfLayoutProfileDefinition profile) {
            return new PdfProfileDetectionSpec(
                    List.copyOf(profile.detectionKeywords == null ? List.of() : profile.detectionKeywords),
                    stringListAttribute(profile.attributes, "requiredKeywords"),
                    stringListAttribute(profile.attributes, "requiredAnyKeywords"),
                    stringAttribute(profile.attributes, "requiredAnyKeywordScope"));
        }

        private static List<String> stringListAttribute(Map<String, Object> attributes, String key) {
            if (attributes == null) {
                return List.of();
            }
            Object value = attributes.get(key);
            if (!(value instanceof List<?> values)) {
                return List.of();
            }
            return values.stream()
                    .filter(String.class::isInstance)
                    .map(String.class::cast)
                    .filter(StringUtils::isNotBlank)
                    .toList();
        }

        private static String stringAttribute(Map<String, Object> attributes, String key) {
            if (attributes == null) {
                return "";
            }
            Object value = attributes.get(key);
            if (!(value instanceof String stringValue)) {
                return "";
            }
            return StringUtils.trimToEmpty(stringValue);
        }
    }

    private List<SpecAssetModels.PdfLayoutProfileDefinition> loadPdfLayoutProfiles() {
        List<String> fileNames = loadPdfProfileIndex();
        return fileNames.stream()
                .map(this::loadPdfProfile)
                .toList();
    }

    private List<String> loadPdfProfileIndex() {
        try (InputStream inputStream = open(PDF_PROFILE_ROOT + "index.json")) {
            return objectMapper.readValue(inputStream, new TypeReference<List<String>>() {
            });
        } catch (IOException ex) {
            throw new SpecLoadingException("Failed to load PDF layout profile index", ex);
        }
    }

    private SpecAssetModels.PdfLayoutProfileDefinition loadPdfProfile(String fileName) {
        try (InputStream inputStream = open(PDF_PROFILE_ROOT + fileName)) {
            return objectMapper.readValue(inputStream, SpecAssetModels.PdfLayoutProfileDefinition.class);
        } catch (IOException ex) {
            throw new SpecLoadingException("Failed to load PDF layout profile: " + fileName, ex);
        }
    }

    // 通用 JSON 资源加载器，所有规范资产都从 classpath 下的 spec 目录读取。
    private <T> List<T> loadList(String resourceName, TypeReference<List<T>> typeReference) {
        try (InputStream inputStream = open(SPEC_ROOT + resourceName)) {
            return objectMapper.readValue(inputStream, typeReference);
        } catch (IOException ex) {
            throw new SpecLoadingException("Failed to load spec resource: " + resourceName, ex);
        }
    }

    private InputStream open(String resourcePath) {
        InputStream inputStream = Thread.currentThread().getContextClassLoader().getResourceAsStream(resourcePath);
        if (inputStream == null) {
            throw new SpecLoadingException("Missing spec resource: " + resourcePath);
        }
        return inputStream;
    }

    private <T> List<T> immutable(List<T> source) {
        return Collections.unmodifiableList(source);
    }

    private <K, V> Map<K, V> immutableMap(Map<K, V> source) {
        return Collections.unmodifiableMap(source);
    }

    private <K, V> Map<K, V> indexBy(List<V> values, Function<V, K> keyFunction) {
        return values.stream()
                .filter(Objects::nonNull)
                .filter(value -> keyFunction.apply(value) != null)
                .collect(Collectors.toMap(keyFunction, Function.identity(), (left, right) -> right, LinkedHashMap::new));
    }
}

