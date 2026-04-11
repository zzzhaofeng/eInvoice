package com.zhaofeng.einvoice.core.spec;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.zhaofeng.einvoice.core.model.CompletenessReport;
import com.zhaofeng.einvoice.core.model.FieldCoverage;
import com.zhaofeng.einvoice.core.model.InvoiceDocument;
import com.zhaofeng.einvoice.core.model.SourceFormat;
import com.zhaofeng.einvoice.core.model.ValidationResult;
import com.zhaofeng.einvoice.core.model.ValidationScope;
import com.zhaofeng.einvoice.core.service.CompletenessAnalyzer;
import com.zhaofeng.einvoice.core.service.ValidationEngine;
import com.zhaofeng.einvoice.core.support.FieldPathAccessor;
import com.zhaofeng.einvoice.core.support.QrSupport;
import com.zhaofeng.einvoice.core.spec.SpecAssetModels;

class QrClosureReportTest {

    private static final Path REPORT_DIR = Paths.get("target", "reports");
    private static final String REPORT_BASENAME = "qr-closure-report";
    private static final List<String> AUDITED_FIELDS = List.of(
            "documentInfo.qrInfo.version",
            "documentInfo.qrInfo.invoiceTypeCode",
            "documentInfo.qrInfo.invoiceCode",
            "documentInfo.qrInfo.invoiceNumber",
            "documentInfo.qrInfo.amountIncludingTax",
            "documentInfo.qrInfo.issueDate",
            "documentInfo.qrInfo.crc");

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper()
            .findAndRegisterModules()
            .enable(SerializationFeature.INDENT_OUTPUT);

    @Test
    void shouldGenerateQrClosureReport() throws IOException {
        SpecCatalog specCatalog = new SpecCatalog();
        CompletenessAnalyzer completenessAnalyzer = new CompletenessAnalyzer(specCatalog);
        ValidationEngine validationEngine = new ValidationEngine(specCatalog);

        List<QrClosureDefinition> definitions = List.of(
                definition("PDF", buildPdfQrDocument()),
                definition("XML", buildXmlQrDocument()),
                definition("OFD embedded-xml", buildOfdEmbeddedXmlQrDocument()),
                definition("OFD layout", buildOfdLayoutQrDocument()),
                definition("OFD text-fallback", buildOfdTextFallbackDocument()));

        List<QrClosureRow> rows = definitions.stream()
                .sorted(Comparator.comparing(definition -> definition.sourcePath))
                .map(definition -> buildRow(completenessAnalyzer, validationEngine, definition))
                .toList();

        QrClosureSummary summary = buildSummary(specCatalog, rows);
        QrClosureReport report = new QrClosureReport();
        report.generatedOn = LocalDate.now().toString();
        report.summary = summary;
        report.rows = rows;

        Files.createDirectories(REPORT_DIR);
        OBJECT_MAPPER.writeValue(REPORT_DIR.resolve(REPORT_BASENAME + ".json").toFile(), report);
        Files.writeString(REPORT_DIR.resolve(REPORT_BASENAME + ".md"), renderMarkdown(report), StandardCharsets.UTF_8);

        assertThat(summary.totalPaths).isEqualTo(5);
        assertThat(summary.qrCodeMainPathCount).isEqualTo(2);
        assertThat(summary.xmlDerivedSubsetCount).isEqualTo(2);
        assertThat(summary.noVisibleQrCount).isEqualTo(1);
        assertThat(summary.visibleCoreRulePaths).isEqualTo(4);
        assertThat(summary.visibleCrcPaths).isEqualTo(2);
        assertThat(summary.pendingEvidenceSamples).isEqualTo(1);
        assertThat(summary.implementationConfirmedSamples).isEqualTo(2);
        assertThat(summary.crcGateDecision).isEqualTo("pending-warn");
        assertThat(summary.pendingEvidenceSampleIds).containsExactly("base-digital-special-gold-baseline-pdf");
        assertThat(summary.crcPromotionConditions).containsExactly(
                "official-example-or-spec-evidence",
                "two-independent-real-samples-across-two-type-codes");

        Map<String, QrClosureRow> rowsBySourcePath = rows.stream()
                .collect(Collectors.toMap(row -> row.sourcePath, row -> row, (left, right) -> left, LinkedHashMap::new));

        assertThat(rowsBySourcePath.get("PDF").primaryStrategy).isEqualTo("qr-code");
        assertThat(rowsBySourcePath.get("PDF").fieldStatuses.get("documentInfo.qrInfo.crc")).isEqualTo("PRESENT");
        assertThat(rowsBySourcePath.get("PDF").qrFindings).isEmpty();

        assertThat(rowsBySourcePath.get("XML").primaryStrategy).isEqualTo("xml-derived");
        assertThat(rowsBySourcePath.get("XML").fieldStatuses.get("documentInfo.qrInfo.invoiceCode")).isEqualTo("NOT_VISIBLE");
        assertThat(rowsBySourcePath.get("XML").fieldStatuses.get("documentInfo.qrInfo.crc")).isEqualTo("NOT_VISIBLE");
        assertThat(rowsBySourcePath.get("XML").qrFindings).isEmpty();

        assertThat(rowsBySourcePath.get("OFD embedded-xml").primaryStrategy).isEqualTo("xml-derived");
        assertThat(rowsBySourcePath.get("OFD embedded-xml").fieldStatuses.get("documentInfo.qrInfo.crc"))
                .isEqualTo("NOT_VISIBLE");
        assertThat(rowsBySourcePath.get("OFD embedded-xml").qrFindings).isEmpty();

        assertThat(rowsBySourcePath.get("OFD layout").primaryStrategy).isEqualTo("qr-code");
        assertThat(rowsBySourcePath.get("OFD layout").fieldStatuses.get("documentInfo.qrInfo.crc")).isEqualTo("PRESENT");
        assertThat(rowsBySourcePath.get("OFD layout").qrFindings).isEmpty();

        assertThat(rowsBySourcePath.get("OFD text-fallback").primaryStrategy).isEqualTo("not-visible");
        assertThat(rowsBySourcePath.get("OFD text-fallback").fieldStatuses.values())
                .allMatch("NOT_VISIBLE"::equals);
        assertThat(rowsBySourcePath.get("OFD text-fallback").qrFindings).isEmpty();
    }

    private static QrClosureRow buildRow(CompletenessAnalyzer completenessAnalyzer,
            ValidationEngine validationEngine,
            QrClosureDefinition definition) {
        CompletenessReport completeness = completenessAnalyzer.analyze(definition.document);
        ValidationResult validation = validationEngine.validate(definition.document, null, ValidationScope.DOCUMENT_ONLY);

        QrClosureRow row = new QrClosureRow();
        row.sourcePath = definition.sourcePath;
        row.sourceFormat = definition.document.parseMetadata.detectedSourceFormat.name();
        row.extractionMode = definition.document.parseMetadata.extractionMode;
        row.ofdParseStrategy = definition.document.parseMetadata.ofdParseStrategy;
        row.primaryStrategy = resolvePrimaryStrategy(definition.document);
        row.fieldStatuses = AUDITED_FIELDS.stream()
                .collect(Collectors.toMap(
                        fieldKey -> fieldKey,
                        fieldKey -> status(completeness, fieldKey),
                        (left, right) -> left,
                        LinkedHashMap::new));
        row.visibleFieldKeys = row.fieldStatuses.entrySet().stream()
                .filter(entry -> !"NOT_VISIBLE".equals(entry.getValue()) && !"NOT_COVERED".equals(entry.getValue()))
                .map(Map.Entry::getKey)
                .toList();
        row.qrFindings = validation.findings.stream()
                .filter(finding -> "qr-core-fields".equals(finding.ruleId) || "qr-crc-format".equals(finding.ruleId))
                .map(finding -> finding.ruleId + ":" + finding.fieldKey)
                .toList();
        row.coreRuleVisible = row.fieldStatuses.entrySet().stream()
                .filter(entry -> !"documentInfo.qrInfo.crc".equals(entry.getKey()))
                .anyMatch(entry -> !"NOT_VISIBLE".equals(entry.getValue()) && !"NOT_COVERED".equals(entry.getValue()));
        row.crcRuleVisible = !"NOT_VISIBLE".equals(row.fieldStatuses.get("documentInfo.qrInfo.crc"))
                && !"NOT_COVERED".equals(row.fieldStatuses.get("documentInfo.qrInfo.crc"));
        row.notes = new ArrayList<>(definition.notes);
        return row;
    }

    private static QrClosureSummary buildSummary(SpecCatalog specCatalog, List<QrClosureRow> rows) {
        QrClosureSummary summary = new QrClosureSummary();
        summary.totalPaths = rows.size();
        summary.pendingEvidenceSamples = (int) specCatalog.getQrCrcEvidenceCatalog().stream()
                .filter(entry -> "pending".equals(entry.evidenceStatus))
                .count();
        summary.implementationConfirmedSamples = (int) specCatalog.getQrCrcEvidenceCatalog().stream()
                .filter(entry -> "implementation-confirmed".equals(entry.evidenceStatus))
                .count();
        summary.pendingEvidenceSampleIds = specCatalog.getQrCrcEvidenceCatalog().stream()
                .filter(entry -> "pending".equals(entry.evidenceStatus))
                .map(entry -> entry.sampleId)
                .sorted()
                .toList();
        SpecAssetModels.NormativeMatrixEntry crcGate = specCatalog
                .findNormativeMatrixEntry("evidence.qr-crc.base-digital-special.gold-baseline")
                .orElseThrow();
        summary.crcGateDecision = String.valueOf(crcGate.attributes.get("gateDecision"));
        summary.crcPromotionConditions = asStringList(crcGate.attributes.get("promotionConditions"));

        for (QrClosureRow row : rows) {
            if ("qr-code".equals(row.primaryStrategy)) {
                summary.qrCodeMainPathCount++;
            }
            if ("xml-derived".equals(row.primaryStrategy)) {
                summary.xmlDerivedSubsetCount++;
            }
            boolean allNotVisible = row.fieldStatuses.values().stream()
                    .allMatch(status -> "NOT_VISIBLE".equals(status));
            if (allNotVisible) {
                summary.noVisibleQrCount++;
            }
            if (row.coreRuleVisible) {
                summary.visibleCoreRulePaths++;
            }
            if (row.crcRuleVisible) {
                summary.visibleCrcPaths++;
            }
        }
        return summary;
    }

    private static String renderMarkdown(QrClosureReport report) {
        StringBuilder builder = new StringBuilder();
        builder.append("# QR Closure Report").append(System.lineSeparator()).append(System.lineSeparator());
        builder.append("- Generated on: `").append(report.generatedOn).append('`').append(System.lineSeparator());
        builder.append("- Audited source paths: `").append(report.summary.totalPaths).append('`')
                .append(System.lineSeparator());
        builder.append("- QR-code main-path rows: `").append(report.summary.qrCodeMainPathCount).append('`')
                .append(System.lineSeparator());
        builder.append("- XML-derived subset rows: `").append(report.summary.xmlDerivedSubsetCount).append('`')
                .append(System.lineSeparator());
        builder.append("- No-visible-QR rows: `").append(report.summary.noVisibleQrCount).append('`')
                .append(System.lineSeparator());
        builder.append("- Visible core-rule rows: `").append(report.summary.visibleCoreRulePaths).append('`')
                .append(System.lineSeparator());
        builder.append("- Visible CRC rows: `").append(report.summary.visibleCrcPaths).append('`')
                .append(System.lineSeparator());
        builder.append("- Pending CRC evidence samples: `").append(report.summary.pendingEvidenceSamples).append('`')
                .append(System.lineSeparator());
        builder.append("- Implementation-confirmed CRC samples: `")
                .append(report.summary.implementationConfirmedSamples).append('`')
                .append(System.lineSeparator());
        builder.append("- CRC gate decision: `").append(report.summary.crcGateDecision).append('`')
                .append(System.lineSeparator());
        builder.append("- Pending evidence sample ids: `")
                .append(String.join(", ", report.summary.pendingEvidenceSampleIds)).append('`')
                .append(System.lineSeparator());
        builder.append("- CRC promotion conditions: `")
                .append(String.join(", ", report.summary.crcPromotionConditions)).append('`')
                .append(System.lineSeparator()).append(System.lineSeparator());

        builder.append("## Paths").append(System.lineSeparator()).append(System.lineSeparator());
        builder.append("| sourcePath | strategy | extractionMode | coreRuleVisible | crcRuleVisible | qrFindings | version | invoiceTypeCode | invoiceCode | invoiceNumber | amountIncludingTax | issueDate | crc |")
                .append(System.lineSeparator());
        builder.append("| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |")
                .append(System.lineSeparator());
        for (QrClosureRow row : report.rows) {
            builder.append("| `").append(row.sourcePath).append("` | `").append(row.primaryStrategy).append("` | `")
                    .append(row.extractionMode).append("` | `")
                    .append(row.coreRuleVisible ? "yes" : "no").append("` | `")
                    .append(row.crcRuleVisible ? "yes" : "no").append("` | `")
                    .append(String.join(", ", row.qrFindings)).append("` | `")
                    .append(row.fieldStatuses.get("documentInfo.qrInfo.version")).append("` | `")
                    .append(row.fieldStatuses.get("documentInfo.qrInfo.invoiceTypeCode")).append("` | `")
                    .append(row.fieldStatuses.get("documentInfo.qrInfo.invoiceCode")).append("` | `")
                    .append(row.fieldStatuses.get("documentInfo.qrInfo.invoiceNumber")).append("` | `")
                    .append(row.fieldStatuses.get("documentInfo.qrInfo.amountIncludingTax")).append("` | `")
                    .append(row.fieldStatuses.get("documentInfo.qrInfo.issueDate")).append("` | `")
                    .append(row.fieldStatuses.get("documentInfo.qrInfo.crc")).append("` |")
                    .append(System.lineSeparator());
        }
        return builder.toString();
    }

    private static QrClosureDefinition definition(String sourcePath, InvoiceDocument document, String... notes) {
        QrClosureDefinition definition = new QrClosureDefinition();
        definition.sourcePath = sourcePath;
        definition.document = document;
        definition.notes = List.of(notes);
        return definition;
    }

    private static InvoiceDocument buildPdfQrDocument() {
        InvoiceDocument document = baseDocument(SourceFormat.PDF, "pdf-layout", null);
        String payloadPrefix = "01,32,,23442000000000130159,113.00,20240106,,";
        QrSupport.populateFromRawPayload(
                document,
                payloadPrefix + QrSupport.computePayloadPrefixCrc(payloadPrefix),
                SourceFormat.PDF,
                "qr-code");
        return document;
    }

    private static InvoiceDocument buildXmlQrDocument() {
        InvoiceDocument document = baseDocument(SourceFormat.XML, "xml-structured", null);
        setValue(document, "documentInfo.qrInfo.version", "01", SourceFormat.XML, "xml-derived");
        setValue(document, "documentInfo.qrInfo.invoiceTypeCode", "32", SourceFormat.XML, "xml-derived");
        setValue(document, "documentInfo.qrInfo.invoiceNumber", "23442000000000130159", SourceFormat.XML, "xml-derived");
        setValue(document, "documentInfo.qrInfo.amountIncludingTax", "113.00", SourceFormat.XML, "xml-derived");
        setValue(document, "documentInfo.qrInfo.issueDate", "20241126", SourceFormat.XML, "xml-derived");
        return document;
    }

    private static InvoiceDocument buildOfdEmbeddedXmlQrDocument() {
        InvoiceDocument document = baseDocument(SourceFormat.OFD, "ofd-embedded-xml", "embedded-xml");
        setValue(document, "documentInfo.qrInfo.version", "01", SourceFormat.OFD, "xml-derived");
        setValue(document, "documentInfo.qrInfo.invoiceTypeCode", "32", SourceFormat.OFD, "xml-derived");
        setValue(document, "documentInfo.qrInfo.invoiceNumber", "23442000000000130159", SourceFormat.OFD, "xml-derived");
        setValue(document, "documentInfo.qrInfo.amountIncludingTax", "113.00", SourceFormat.OFD, "xml-derived");
        setValue(document, "documentInfo.qrInfo.issueDate", "20241126", SourceFormat.OFD, "xml-derived");
        return document;
    }

    private static InvoiceDocument buildOfdLayoutQrDocument() {
        InvoiceDocument document = baseDocument(SourceFormat.OFD, "ofd-layout", "layout");
        String payloadPrefix = "01,32,,23442000000000130158,113.00,20240106,,";
        QrSupport.populateFromRawPayload(
                document,
                payloadPrefix + QrSupport.computePayloadPrefixCrc(payloadPrefix),
                SourceFormat.OFD,
                "qr-code");
        return document;
    }

    private static InvoiceDocument buildOfdTextFallbackDocument() {
        return baseDocument(SourceFormat.OFD, "ofd-layout-text", "text-fallback");
    }

    private static InvoiceDocument baseDocument(SourceFormat sourceFormat, String extractionMode, String ofdParseStrategy) {
        InvoiceDocument document = new InvoiceDocument();
        document.parseMetadata.detectedSourceFormat = sourceFormat;
        document.parseMetadata.sourceFormat = sourceFormat.name();
        document.parseMetadata.extractionMode = extractionMode;
        document.parseMetadata.ofdParseStrategy = ofdParseStrategy;
        if (sourceFormat == SourceFormat.PDF) {
            document.parseMetadata.layoutProfileId = "base-digital-special";
            document.parseMetadata.matchedTemplateId = "base-digital-special";
        }
        return document;
    }

    private static void setValue(InvoiceDocument document,
            String fieldKey,
            String value,
            SourceFormat sourceFormat,
            String strategy) {
        FieldPathAccessor.setValue(document, fieldKey, value, sourceFormat, strategy);
    }

    private static String resolvePrimaryStrategy(InvoiceDocument document) {
        for (String candidate : List.of(
                "documentInfo.qrInfo.rawPayload",
                "documentInfo.qrInfo.version",
                "documentInfo.qrInfo.invoiceTypeCode",
                "documentInfo.qrInfo.invoiceNumber",
                "documentInfo.qrInfo.amountIncludingTax",
                "documentInfo.qrInfo.issueDate",
                "documentInfo.qrInfo.crc")) {
            InvoiceDocument.FieldSource source = document.parseMetadata.fieldSources.get(candidate);
            if (source != null) {
                return source.strategy;
            }
        }
        return "not-visible";
    }

    private static String status(CompletenessReport report, String fieldKey) {
        return report.items.stream()
                .filter(item -> fieldKey.equals(item.fieldKey))
                .map(item -> item.status)
                .findFirst()
                .orElse("NOT_COVERED");
    }

    private static List<String> asStringList(Object value) {
        if (!(value instanceof List<?> values)) {
            return List.of();
        }
        return values.stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .toList();
    }

    private static final class QrClosureDefinition {
        public String sourcePath;
        public InvoiceDocument document;
        public List<String> notes = List.of();
    }

    private static final class QrClosureReport {
        public String generatedOn;
        public QrClosureSummary summary;
        public List<QrClosureRow> rows = new ArrayList<>();
    }

    private static final class QrClosureSummary {
        public int totalPaths;
        public int qrCodeMainPathCount;
        public int xmlDerivedSubsetCount;
        public int noVisibleQrCount;
        public int visibleCoreRulePaths;
        public int visibleCrcPaths;
        public int pendingEvidenceSamples;
        public int implementationConfirmedSamples;
        public String crcGateDecision;
        public List<String> pendingEvidenceSampleIds = new ArrayList<>();
        public List<String> crcPromotionConditions = new ArrayList<>();
    }

    private static final class QrClosureRow {
        public String sourcePath;
        public String sourceFormat;
        public String extractionMode;
        public String ofdParseStrategy;
        public String primaryStrategy;
        public boolean coreRuleVisible;
        public boolean crcRuleVisible;
        public Map<String, String> fieldStatuses = new LinkedHashMap<>();
        public List<String> visibleFieldKeys = new ArrayList<>();
        public List<String> qrFindings = new ArrayList<>();
        public List<String> notes = new ArrayList<>();
    }
}

