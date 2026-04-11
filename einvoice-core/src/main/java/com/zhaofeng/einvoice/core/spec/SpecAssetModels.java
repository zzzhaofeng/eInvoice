package com.zhaofeng.einvoice.core.spec;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * 规范资产的数据模型集合。
 * 这些类型本身不承载业务逻辑，只负责把 JSON 规范资产稳定映射成内存对象。
 */
public final class SpecAssetModels {

    private SpecAssetModels() {
    }

    // 公共字段目录条目。
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class FieldCatalogEntry {
        public String key;
        public String name;
        public String standardPath;
        public String type;
        public String description;
        public boolean required;
        public boolean normativeRequired;
        public List<String> visibleSources = new ArrayList<>();
        public List<String> invoiceTypes = new ArrayList<>();
        public List<String> rules = new ArrayList<>();
        public Map<String, Object> attributes = new LinkedHashMap<>();
    }

    // 票种注册表条目。
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class InvoiceTypeDefinition {
        public String code;
        public String name;
        public String category;
        public String xmlNodeName;
        public String tagText;
        public boolean tagVisible;
        public boolean hiddenLabel;
        public boolean supportsPaymentInfo;
        public List<String> titleKeywords = new ArrayList<>();
        public List<String> pdfKeywords = new ArrayList<>();
        public List<String> xmlMarkers = new ArrayList<>();
        public List<String> notes = new ArrayList<>();
        public Map<String, Object> attributes = new LinkedHashMap<>();
    }

    // XML 字段映射条目。
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class XmlFieldMappingDefinition {
        public String fieldKey;
        public String mode;
        public String valueType;
        public String transform;
        public List<String> paths = new ArrayList<>();
        public List<String> invoiceTypes = new ArrayList<>();
        public Map<String, Object> attributes = new LinkedHashMap<>();
    }

    // PDF 版式 profile 定义。
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class PdfLayoutProfileDefinition {
        public String id;
        public String name;
        public String description;
        public String templateVersion;
        public List<String> invoiceTypes = new ArrayList<>();
        public List<String> detectionKeywords = new ArrayList<>();
        public List<AnchorDefinition> anchors = new ArrayList<>();
        public List<RegionDefinition> regions = new ArrayList<>();
        public List<PdfFieldRuleDefinition> fieldRules = new ArrayList<>();
        public List<String> lineItemStartKeywords = new ArrayList<>();
        public List<String> lineItemEndKeywords = new ArrayList<>();
        public List<String> unsupportedFields = new ArrayList<>();
        public Map<String, Object> attributes = new LinkedHashMap<>();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class AnchorDefinition {
        public String id;
        public String type;
        public String text;
        public Integer page;
        public Map<String, Object> attributes = new LinkedHashMap<>();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class RegionDefinition {
        public String id;
        public String mode;
        public Integer page;
        public List<String> pageAnchorIds = new ArrayList<>();
        public List<String> startAnchorIds = new ArrayList<>();
        public List<String> endAnchorIds = new ArrayList<>();
        public List<RegionColumnDefinition> columns = new ArrayList<>();
        public Map<String, Object> attributes = new LinkedHashMap<>();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class RegionColumnDefinition {
        public String id;
        public List<String> keywords = new ArrayList<>();
        public Map<String, Object> attributes = new LinkedHashMap<>();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class PdfFieldRuleDefinition {
        public String fieldKey;
        public String scope;
        public String selector;
        public String pattern;
        public Integer page;
        public Map<String, Object> attributes = new LinkedHashMap<>();

        @JsonIgnore
        private transient Pattern compiledPattern;

        public Pattern compiledPattern() {
            if (pattern == null || pattern.isBlank()) {
                return null;
            }
            if (compiledPattern == null) {
                compiledPattern = Pattern.compile(pattern, Pattern.MULTILINE);
            }
            return compiledPattern;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ValidationRuleDefinition {
        public String id;
        public String description;
        public String severity;
        public String category;
        public boolean implemented;
        public String scope;
        public String source;
        public List<String> appliesTo = new ArrayList<>();
        public List<String> invoiceTypes = new ArrayList<>();
        public List<String> dependsOnFields = new ArrayList<>();
        public Map<String, Object> attributes = new LinkedHashMap<>();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class QrRuleDefinition {
        public String id;
        public String description;
        public String algorithm;
        public List<String> payloadFields = new ArrayList<>();
        public List<String> examples = new ArrayList<>();
        public Map<String, Object> attributes = new LinkedHashMap<>();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class QrCrcEvidenceEntry {
        public String sampleId;
        public String sampleName;
        public String source;
        public String rawPayload;
        public String observedCrc;
        public String invoiceTypeCode;
        public String evidenceStatus;
        public String note;
        public Map<String, Object> attributes = new LinkedHashMap<>();
    }

    // 规范矩阵条目，用来描述“已支持 / blocked / evidence-insufficient”等状态。
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class NormativeMatrixEntry {
        public String key;
        public String entityType;
        public String name;
        public String evidenceStatus;
        public boolean blocked;
        public List<String> invoiceTypes = new ArrayList<>();
        public List<String> appliesTo = new ArrayList<>();
        public List<String> notes = new ArrayList<>();
        public Map<String, Object> attributes = new LinkedHashMap<>();
    }
}

