package com.zhaofeng.einvoice.core.spec;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

class SpecificInfoClosureReportTest {

    private static final Path REPORT_DIR = Paths.get("target", "reports");
    private static final String REPORT_BASENAME = "specific-info-closure-report";

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper()
            .findAndRegisterModules()
            .enable(SerializationFeature.INDENT_OUTPUT);

    private static final List<SpecificInfoRootDefinition> ROOT_DEFINITIONS = buildRootDefinitions();

    @Test
    void shouldGenerateSpecificInfoClosureReport() throws IOException {
        SpecCatalog specCatalog = new SpecCatalog();

        List<SpecificInfoClosureRow> rows = ROOT_DEFINITIONS.stream()
                .sorted(Comparator.comparing(definition -> definition.fieldKey))
                .map(definition -> buildRow(specCatalog, definition))
                .toList();

        SpecificInfoClosureSummary summary = buildSummary(rows);
        SpecificInfoClosureReport report = new SpecificInfoClosureReport();
        report.generatedOn = LocalDate.now().toString();
        report.summary = summary;
        report.rows = rows;

        Files.createDirectories(REPORT_DIR);
        OBJECT_MAPPER.writeValue(REPORT_DIR.resolve(REPORT_BASENAME + ".json").toFile(), report);
        Files.writeString(REPORT_DIR.resolve(REPORT_BASENAME + ".md"), renderMarkdown(report), StandardCharsets.UTF_8);

        assertThat(summary.totalRoots).isEqualTo(18);
        assertThat(summary.typedRoots).isEqualTo(11);
        assertThat(summary.typedObjectRoots).isEqualTo(9);
        assertThat(summary.typedListRoots).isEqualTo(2);
        assertThat(summary.containerOnlyRoots).isEqualTo(7);
        assertThat(summary.normativeRootGroups).isEqualTo(11);
        assertThat(summary.evidenceInsufficientRootGroups).isEqualTo(7);
        assertThat(summary.pdfVisibleRoots).isEqualTo(11);
        assertThat(summary.typedRootsMissingXmlMappings).isEqualTo(0);
        assertThat(summary.containerRootsWithUnexpectedXmlMappings).isEqualTo(0);
    }

    private static SpecificInfoClosureRow buildRow(SpecCatalog specCatalog, SpecificInfoRootDefinition definition) {
        SpecAssetModels.FieldCatalogEntry rootField = specCatalog.findField(definition.fieldKey)
                .orElseThrow();
        SpecAssetModels.NormativeMatrixEntry matrixEntry = specCatalog
                .findNormativeMatrixEntry(definition.matrixKey())
                .orElseThrow();

        long childFieldCount = specCatalog.getFieldCatalog().stream()
                .filter(field -> field.key.startsWith(definition.fieldKey + "."))
                .count();
        long childFieldsWithRulesCount = specCatalog.getFieldCatalog().stream()
                .filter(field -> field.key.startsWith(definition.fieldKey + "."))
                .filter(field -> !field.rules.isEmpty())
                .count();
        long xmlMappingCount = specCatalog.getXmlMappingRegistry().stream()
                .filter(mapping -> Objects.equals(mapping.fieldKey, definition.fieldKey)
                        || mapping.fieldKey.startsWith(definition.fieldKey + "."))
                .count();

        assertThat(rootField.type).isEqualTo(definition.fieldType);
        assertThat(rootField.invoiceTypes).containsExactly(definition.invoiceType);
        assertThat(matrixEntry.evidenceStatus).isEqualTo(definition.expectedEvidenceStatus);
        assertThat(matrixEntry.blocked).isFalse();
        assertThat(asStringList(matrixEntry.attributes.get("fieldKeys"))).containsExactly(definition.fieldKey);

        if (definition.category == SpecificInfoCategory.CONTAINER_ONLY) {
            assertThat(rootField.visibleSources).containsExactly("XML", "OFD");
            assertThat(childFieldCount).isZero();
            assertThat(xmlMappingCount).isZero();
        } else {
            assertThat(rootField.visibleSources).contains("XML", "OFD", "PDF");
            assertThat(xmlMappingCount).isGreaterThan(0);
        }

        SpecificInfoClosureRow row = new SpecificInfoClosureRow();
        row.fieldKey = definition.fieldKey;
        row.matrixKey = definition.matrixKey();
        row.invoiceType = definition.invoiceType;
        row.category = definition.category.name();
        row.fieldType = rootField.type;
        row.matrixEvidenceStatus = matrixEntry.evidenceStatus;
        row.visibleSources = new ArrayList<>(rootField.visibleSources);
        row.childFieldCount = childFieldCount;
        row.childFieldsWithRulesCount = childFieldsWithRulesCount;
        row.xmlMappingCount = xmlMappingCount;
        row.notes = new ArrayList<>(matrixEntry.notes);
        return row;
    }

    private static SpecificInfoClosureSummary buildSummary(List<SpecificInfoClosureRow> rows) {
        SpecificInfoClosureSummary summary = new SpecificInfoClosureSummary();
        summary.totalRoots = rows.size();
        for (SpecificInfoClosureRow row : rows) {
            SpecificInfoCategory category = SpecificInfoCategory.valueOf(row.category);
            switch (category) {
                case TYPED_OBJECT -> {
                    summary.typedRoots++;
                    summary.typedObjectRoots++;
                }
                case TYPED_LIST -> {
                    summary.typedRoots++;
                    summary.typedListRoots++;
                }
                case CONTAINER_ONLY -> summary.containerOnlyRoots++;
            }

            if ("normative".equals(row.matrixEvidenceStatus)) {
                summary.normativeRootGroups++;
            }
            if ("evidence-insufficient".equals(row.matrixEvidenceStatus)) {
                summary.evidenceInsufficientRootGroups++;
            }
            if (row.visibleSources.contains("PDF")) {
                summary.pdfVisibleRoots++;
            }
            if (category != SpecificInfoCategory.CONTAINER_ONLY && row.xmlMappingCount == 0) {
                summary.typedRootsMissingXmlMappings++;
            }
            if (category == SpecificInfoCategory.CONTAINER_ONLY && row.xmlMappingCount > 0) {
                summary.containerRootsWithUnexpectedXmlMappings++;
            }
        }
        return summary;
    }

    private static String renderMarkdown(SpecificInfoClosureReport report) {
        StringBuilder builder = new StringBuilder();
        builder.append("# SpecificInfo Closure Report").append(System.lineSeparator()).append(System.lineSeparator());
        builder.append("- Generated on: `").append(report.generatedOn).append('`').append(System.lineSeparator());
        builder.append("- Total roots: `").append(report.summary.totalRoots).append('`').append(System.lineSeparator());
        builder.append("- Typed roots: `").append(report.summary.typedRoots).append('`').append(System.lineSeparator());
        builder.append("- Typed object roots: `").append(report.summary.typedObjectRoots).append('`')
                .append(System.lineSeparator());
        builder.append("- Typed list roots: `").append(report.summary.typedListRoots).append('`')
                .append(System.lineSeparator());
        builder.append("- Container-only roots: `").append(report.summary.containerOnlyRoots).append('`')
                .append(System.lineSeparator());
        builder.append("- Normative root groups: `").append(report.summary.normativeRootGroups).append('`')
                .append(System.lineSeparator());
        builder.append("- Evidence-insufficient root groups: `")
                .append(report.summary.evidenceInsufficientRootGroups).append('`').append(System.lineSeparator());
        builder.append("- PDF-visible roots: `").append(report.summary.pdfVisibleRoots).append('`')
                .append(System.lineSeparator());
        builder.append("- Typed roots missing XML mappings: `").append(report.summary.typedRootsMissingXmlMappings)
                .append('`').append(System.lineSeparator());
        builder.append("- Container roots with unexpected XML mappings: `")
                .append(report.summary.containerRootsWithUnexpectedXmlMappings).append('`')
                .append(System.lineSeparator()).append(System.lineSeparator());

        builder.append("## Roots").append(System.lineSeparator()).append(System.lineSeparator());
        builder.append("| fieldKey | category | fieldType | invoiceType | matrixStatus | xmlMappings | childFields | ruledChildFields | visibleSources |")
                .append(System.lineSeparator());
        builder.append("| --- | --- | --- | --- | --- | --- | --- | --- | --- |")
                .append(System.lineSeparator());
        for (SpecificInfoClosureRow row : report.rows) {
            builder.append("| `").append(row.fieldKey).append("` | `").append(row.category).append("` | `")
                    .append(row.fieldType).append("` | `").append(row.invoiceType).append("` | `")
                    .append(row.matrixEvidenceStatus).append("` | `").append(row.xmlMappingCount).append("` | `")
                    .append(row.childFieldCount).append("` | `").append(row.childFieldsWithRulesCount).append("` | `")
                    .append(String.join(", ", row.visibleSources)).append("` |")
                    .append(System.lineSeparator());
        }
        return builder.toString();
    }

    private static List<SpecificInfoRootDefinition> buildRootDefinitions() {
        return List.of(
                definition("specificInfo.agriculturalProductsSales", "agricultural_sale", SpecificInfoCategory.CONTAINER_ONLY, "object", "evidence-insufficient"),
                definition("specificInfo.agriculturalProductsPurchase", "agricultural_purchase", SpecificInfoCategory.CONTAINER_ONLY, "object", "evidence-insufficient"),
                definition("specificInfo.photovoltaicPurchase", "photovoltaic_purchase", SpecificInfoCategory.CONTAINER_ONLY, "object", "evidence-insufficient"),
                definition("specificInfo.rareEarth", "rare_earth", SpecificInfoCategory.CONTAINER_ONLY, "object", "evidence-insufficient"),
                definition("specificInfo.refinedOil", "refined_oil", SpecificInfoCategory.CONTAINER_ONLY, "object", "evidence-insufficient"),
                definition("specificInfo.tobacco", "tobacco", SpecificInfoCategory.CONTAINER_ONLY, "object", "evidence-insufficient"),
                definition("specificInfo.electronicTobacco", "electronic_tobacco", SpecificInfoCategory.CONTAINER_ONLY, "object", "evidence-insufficient"),
                definition("specificInfo.constructionServices", "construction_service", SpecificInfoCategory.TYPED_OBJECT, "object", "normative"),
                definition("specificInfo.realEstateSales", "real_estate_sale", SpecificInfoCategory.TYPED_OBJECT, "object", "normative"),
                definition("specificInfo.medicalServiceOutpatient", "medical_outpatient", SpecificInfoCategory.TYPED_OBJECT, "object", "normative"),
                definition("specificInfo.medicalServicesInpatient", "medical_inpatient", SpecificInfoCategory.TYPED_OBJECT, "object", "normative"),
                definition("specificInfo.differentialTaxation", "differential_taxation", SpecificInfoCategory.TYPED_OBJECT, "object", "normative"),
                definition("specificInfo.redEInvoice", "red_invoice", SpecificInfoCategory.TYPED_OBJECT, "object", "normative"),
                definition("specificInfo.realEstateLease", "real_estate_lease", SpecificInfoCategory.TYPED_OBJECT, "object", "normative"),
                definition("specificInfo.freightServices", "freight_transport", SpecificInfoCategory.TYPED_LIST, "object-list", "normative"),
                definition("specificInfo.passengerTransportations", "passenger_transport", SpecificInfoCategory.TYPED_LIST, "object-list", "normative"),
                definition("specificInfo.taxationOfVehicleAndVesselUseTax", "vehicle_vessel_tax_collection", SpecificInfoCategory.TYPED_OBJECT, "object", "normative"),
                definition("specificInfo.tractorAndHarvester", "tractor_harvester", SpecificInfoCategory.TYPED_OBJECT, "object", "normative"));
    }

    private static SpecificInfoRootDefinition definition(String fieldKey,
            String invoiceType,
            SpecificInfoCategory category,
            String fieldType,
            String expectedEvidenceStatus) {
        SpecificInfoRootDefinition definition = new SpecificInfoRootDefinition();
        definition.fieldKey = fieldKey;
        definition.invoiceType = invoiceType;
        definition.category = category;
        definition.fieldType = fieldType;
        definition.expectedEvidenceStatus = expectedEvidenceStatus;
        return definition;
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

    private enum SpecificInfoCategory {
        TYPED_OBJECT,
        TYPED_LIST,
        CONTAINER_ONLY
    }

    private static final class SpecificInfoRootDefinition {
        public String fieldKey;
        public String invoiceType;
        public SpecificInfoCategory category;
        public String fieldType;
        public String expectedEvidenceStatus;

        public String matrixKey() {
            return "fieldGroup." + fieldKey;
        }
    }

    private static final class SpecificInfoClosureReport {
        public String generatedOn;
        public SpecificInfoClosureSummary summary;
        public List<SpecificInfoClosureRow> rows = new ArrayList<>();
    }

    private static final class SpecificInfoClosureSummary {
        public int totalRoots;
        public int typedRoots;
        public int typedObjectRoots;
        public int typedListRoots;
        public int containerOnlyRoots;
        public int normativeRootGroups;
        public int evidenceInsufficientRootGroups;
        public int pdfVisibleRoots;
        public int typedRootsMissingXmlMappings;
        public int containerRootsWithUnexpectedXmlMappings;
    }

    private static final class SpecificInfoClosureRow {
        public String fieldKey;
        public String matrixKey;
        public String invoiceType;
        public String category;
        public String fieldType;
        public String matrixEvidenceStatus;
        public List<String> visibleSources = new ArrayList<>();
        public long childFieldCount;
        public long childFieldsWithRulesCount;
        public long xmlMappingCount;
        public List<String> notes = new ArrayList<>();
    }
}

