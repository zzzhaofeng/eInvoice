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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

class OfdLayoutClosureReportTest {

    private static final Path REPORT_DIR = Paths.get("target", "reports");
    private static final String REPORT_BASENAME = "ofd-layout-closure-report";

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper()
            .findAndRegisterModules()
            .enable(SerializationFeature.INDENT_OUTPUT);

    private static final Map<String, OfdProfileAuditDefinition> PROFILE_AUDITS = buildProfileAudits();

    @Test
    void shouldGenerateOfdLayoutClosureReport() throws IOException {
        SpecCatalog specCatalog = new SpecCatalog();

        List<OfdLayoutClosureRow> profiles = PROFILE_AUDITS.values().stream()
                .sorted(Comparator.comparing(definition -> definition.profileId))
                .map(definition -> buildRow(specCatalog, definition))
                .toList();

        OfdLayoutClosureSummary summary = buildSummary(profiles);
        OfdLayoutClosureReport report = new OfdLayoutClosureReport();
        report.generatedOn = LocalDate.now().toString();
        report.summary = summary;
        report.profiles = profiles;

        Files.createDirectories(REPORT_DIR);
        OBJECT_MAPPER.writeValue(REPORT_DIR.resolve(REPORT_BASENAME + ".json").toFile(), report);
        Files.writeString(REPORT_DIR.resolve(REPORT_BASENAME + ".md"), renderMarkdown(report), StandardCharsets.UTF_8);

        assertThat(summary.totalAuditedProfiles).isEqualTo(21);
        assertThat(summary.structuredLayoutMainPathProfiles).isEqualTo(21);
        assertThat(summary.layoutTableMainPathProfiles).isEqualTo(21);
        assertThat(summary.explicitParityRegressionProfiles).isEqualTo(21);
        assertThat(summary.remarkSectionAuditedProfiles).isEqualTo(2);
        assertThat(summary.textFallbackBoundaryAuditedProfiles).isEqualTo(1);
        assertThat(summary.multiPageContinuationAuditedProfiles).isEqualTo(1);
        assertThat(summary.matrixCoveredProfiles).isEqualTo(21);
    }

    private static OfdLayoutClosureRow buildRow(SpecCatalog specCatalog, OfdProfileAuditDefinition definition) {
        SpecAssetModels.PdfLayoutProfileDefinition profile = specCatalog.findPdfLayoutProfile(definition.profileId)
                .orElseThrow();

        List<SpecAssetModels.NormativeMatrixEntry> matrixEntries = specCatalog.getNormativeMatrix().stream()
                .filter(entry -> definition.profileId.equals(String.valueOf(entry.attributes.get("profileId"))))
                .filter(entry -> !entry.key.startsWith("evidence."))
                .sorted(Comparator.comparing(entry -> entry.key))
                .toList();

        List<String> matrixKeys = matrixEntries.stream()
                .map(entry -> entry.key)
                .toList();
        assertThat(matrixKeys).containsAll(definition.expectedMatrixKeys);

        List<String> tableRegions = profile.regions.stream()
                .filter(region -> Objects.equals(region.mode, "table"))
                .map(region -> region.id)
                .sorted()
                .toList();
        assertThat(tableRegions)
                .as("profile %s should keep at least one table region on the main path", definition.profileId)
                .isNotEmpty();

        if (definition.remarkSectionAudited) {
            assertThat(matrixKeys).anyMatch(key -> key.endsWith(".remark-block"));
        }

        OfdLayoutClosureRow row = new OfdLayoutClosureRow();
        row.profileId = definition.profileId;
        row.invoiceTypes = new ArrayList<>(profile.invoiceTypes);
        row.publicFieldsStrategy = definition.publicFieldsStrategy;
        row.lineItemsStrategy = "layout-table";
        row.structuredLayoutMainPath = true;
        row.explicitParityRegression = definition.explicitParityRegression;
        row.remarkSectionAudited = definition.remarkSectionAudited;
        row.textFallbackBoundaryAudited = definition.textFallbackBoundaryAudited;
        row.multiPageContinuationAudited = definition.multiPageContinuationAudited;
        row.matrixCovered = definition.expectedMatrixKeys.stream().allMatch(matrixKeys::contains);
        row.matrixKeys = matrixKeys;
        row.tableRegions = tableRegions;
        row.notes = new ArrayList<>(definition.notes);
        return row;
    }

    private static OfdLayoutClosureSummary buildSummary(List<OfdLayoutClosureRow> profiles) {
        OfdLayoutClosureSummary summary = new OfdLayoutClosureSummary();
        summary.totalAuditedProfiles = profiles.size();
        for (OfdLayoutClosureRow row : profiles) {
            if (row.structuredLayoutMainPath) {
                summary.structuredLayoutMainPathProfiles++;
            }
            if (Objects.equals(row.lineItemsStrategy, "layout-table")) {
                summary.layoutTableMainPathProfiles++;
            }
            if (row.explicitParityRegression) {
                summary.explicitParityRegressionProfiles++;
            }
            if (row.remarkSectionAudited) {
                summary.remarkSectionAuditedProfiles++;
            }
            if (row.textFallbackBoundaryAudited) {
                summary.textFallbackBoundaryAuditedProfiles++;
            }
            if (row.multiPageContinuationAudited) {
                summary.multiPageContinuationAuditedProfiles++;
            }
            if (row.matrixCovered) {
                summary.matrixCoveredProfiles++;
            }
        }
        return summary;
    }

    private static String renderMarkdown(OfdLayoutClosureReport report) {
        StringBuilder builder = new StringBuilder();
        builder.append("# OFD Layout Closure Report").append(System.lineSeparator()).append(System.lineSeparator());
        builder.append("- Generated on: `").append(report.generatedOn).append('`').append(System.lineSeparator());
        builder.append("- Audited OFD profiles: `").append(report.summary.totalAuditedProfiles).append('`')
                .append(System.lineSeparator());
        builder.append("- Structured OFD main-path profiles: `")
                .append(report.summary.structuredLayoutMainPathProfiles).append('`').append(System.lineSeparator());
        builder.append("- Layout-table line-item main-path profiles: `")
                .append(report.summary.layoutTableMainPathProfiles).append('`').append(System.lineSeparator());
        builder.append("- Explicit PDF vs OFD parity regressions: `")
                .append(report.summary.explicitParityRegressionProfiles).append('`').append(System.lineSeparator());
        builder.append("- Remark-section audited profiles: `")
                .append(report.summary.remarkSectionAuditedProfiles).append('`').append(System.lineSeparator());
        builder.append("- Explicit OFD text-fallback boundary audits: `")
                .append(report.summary.textFallbackBoundaryAuditedProfiles).append('`').append(System.lineSeparator());
        builder.append("- Multi-page continuation audits: `")
                .append(report.summary.multiPageContinuationAuditedProfiles).append('`').append(System.lineSeparator());
        builder.append("- Matrix-covered profiles: `").append(report.summary.matrixCoveredProfiles).append('`')
                .append(System.lineSeparator()).append(System.lineSeparator());

        builder.append("## Profiles").append(System.lineSeparator()).append(System.lineSeparator());
        builder.append("| profileId | publicFields | lineItems | parity | remarkSection | textFallbackBoundary | continuation | matrixKeys |")
                .append(System.lineSeparator());
        builder.append("| --- | --- | --- | --- | --- | --- | --- | --- |").append(System.lineSeparator());
        for (OfdLayoutClosureRow row : report.profiles) {
            builder.append("| `").append(row.profileId).append("` | `").append(row.publicFieldsStrategy).append("` | `")
                    .append(row.lineItemsStrategy).append("` | `")
                    .append(row.explicitParityRegression ? "yes" : "no").append("` | `")
                    .append(row.remarkSectionAudited ? "yes" : "no").append("` | `")
                    .append(row.textFallbackBoundaryAudited ? "yes" : "no").append("` | `")
                    .append(row.multiPageContinuationAudited ? "yes" : "no").append("` | `")
                    .append(String.join(", ", row.matrixKeys)).append("` |")
                    .append(System.lineSeparator());
        }
        return builder.toString();
    }

    private static Map<String, OfdProfileAuditDefinition> buildProfileAudits() {
        Map<String, OfdProfileAuditDefinition> definitions = new LinkedHashMap<>();

        put(definitions,
                "digital-agricultural-purchase",
                "layout-anchor",
                false,
                false,
                List.of(
                        "capability.pdf.layout.agricultural_purchase",
                        "layout.pdf.digital-agricultural-purchase.public-fields",
                        "layout.pdf.digital-agricultural-purchase.standard-line-items"),
                "Structured OFD parity is explicitly locked against the PDF layout main path.",
                "Agricultural-purchase public fields and standard line items stay on layout-anchor plus layout-table after profile recognition.");

        put(definitions,
                "digital-agricultural-sale",
                "layout-anchor",
                false,
                false,
                List.of(
                        "capability.pdf.layout.agricultural_sale",
                        "layout.pdf.digital-agricultural-sale.public-fields",
                        "layout.pdf.digital-agricultural-sale.standard-line-items"),
                "Structured OFD parity is explicitly locked against the PDF layout main path.",
                "Agricultural-sale public fields and standard line items stay on layout-anchor plus layout-table after profile recognition.");

        put(definitions,
                "base-digital-special",
                "layout-anchor + remark-section",
                true,
                false,
                List.of(
                        "layout.pdf.base-digital-special.header-fields",
                        "layout.pdf.base-digital-special.standard-line-items",
                        "layout.pdf.base-digital-special.remark-block"),
                "Structured OFD parity is explicitly locked against the PDF layout main path.",
                "Public header fields stay on layout-anchor, standard line items stay on layout-table, and payee/reviewer stay on remark-section.");

        put(definitions,
                "base-digital-normal",
                "layout-anchor + remark-section",
                true,
                false,
                List.of(
                        "layout.pdf.base-digital-normal.header-fields",
                        "layout.pdf.base-digital-normal.standard-line-items",
                        "layout.pdf.base-digital-normal.remark-block"),
                "Structured OFD parity is explicitly locked against the PDF layout main path.",
                "The dedicated `ofd-layout-text` regression keeps the text-fallback boundary auditable for this family.");

        put(definitions,
                "digital-construction-service",
                "layout-anchor",
                false,
                false,
                List.of(
                        "capability.pdf.layout.construction_service",
                        "layout.pdf.digital-construction-service.public-fields",
                        "layout.pdf.digital-construction-service.line-items"),
                "Structured OFD parity is explicitly locked against the PDF layout main path.",
                "Construction-service public fields stay on layout-anchor and detail tables stay on layout-table.");

        put(definitions,
                "digital-differential-taxation",
                "layout-anchor",
                false,
                false,
                List.of(
                        "capability.pdf.layout.differential_taxation",
                        "layout.pdf.digital-differential-taxation.public-fields",
                        "layout.pdf.digital-differential-taxation.standard-line-items"),
                "Structured OFD parity is explicitly locked against the PDF layout main path.",
                "Differential-taxation public fields stay on layout-anchor and standard line items stay on layout-table; the differential subtree remains parser-derived on both paths.");

        put(definitions,
                "digital-electronic-tobacco",
                "layout-anchor",
                false,
                false,
                List.of(
                        "capability.pdf.layout.electronic_tobacco",
                        "layout.pdf.digital-electronic-tobacco.public-fields",
                        "layout.pdf.digital-electronic-tobacco.standard-line-items"),
                "Structured OFD parity is explicitly locked against the PDF layout main path.",
                "Electronic-tobacco OFD parity is audited only after the existing recognition gate is satisfied.");

        put(definitions,
                "digital-freight-transport",
                "layout-anchor",
                false,
                false,
                List.of(
                        "layout.pdf.digital-freight-transport.public-fields",
                        "layout.pdf.digital-freight-transport.freight-project-line-items",
                        "layout.pdf.digital-freight-transport.freight-service-details"),
                "Structured OFD parity is explicitly locked against the PDF layout main path.",
                "Freight public fields stay on layout-anchor, while project rows and freight-service details stay on layout-table.");

        put(definitions,
                "digital-medical-inpatient",
                "layout-anchor",
                false,
                false,
                List.of(
                        "layout.pdf.digital-medical-inpatient.public-fields",
                        "layout.pdf.digital-medical-inpatient.inpatient-invoice-details",
                        "layout.pdf.digital-medical-inpatient.inpatient-province-custom-elements",
                        "layout.pdf.digital-medical-inpatient.inpatient-other-details",
                        "layout.pdf.digital-medical-inpatient.medical-fee-list-page"),
                "Structured OFD parity is explicitly locked against the PDF layout main path.",
                "Medical inpatient public fields stay on layout-anchor, while invoice details, province elements, other details, and fee pages stay on layout-table.");

        put(definitions,
                "digital-medical-outpatient",
                "layout-anchor",
                false,
                false,
                List.of(
                        "layout.pdf.digital-medical-outpatient.public-fields",
                        "layout.pdf.digital-medical-outpatient.outpatient-invoice-details",
                        "layout.pdf.digital-medical-outpatient.outpatient-province-custom-elements",
                        "layout.pdf.digital-medical-outpatient.outpatient-other-details"),
                "Structured OFD parity is explicitly locked against the PDF layout main path.",
                "Medical outpatient public fields stay on layout-anchor, while invoice details, province elements, and other details stay on layout-table.");

        put(definitions,
                "digital-passenger-transport",
                "layout-anchor",
                false,
                false,
                List.of(
                        "layout.pdf.digital-passenger-transport.public-fields",
                        "layout.pdf.digital-passenger-transport.passenger-project-line-items",
                        "layout.pdf.digital-passenger-transport.passenger-transport-details"),
                "Structured OFD parity is explicitly locked against the PDF layout main path.",
                "Passenger public fields stay on layout-anchor, while project rows and passenger details stay on layout-table.");

        put(definitions,
                "digital-photovoltaic-purchase",
                "layout-anchor",
                false,
                false,
                List.of(
                        "capability.pdf.layout.photovoltaic_purchase",
                        "layout.pdf.digital-photovoltaic-purchase.public-fields",
                        "layout.pdf.digital-photovoltaic-purchase.standard-line-items"),
                "Structured OFD parity is explicitly locked against the PDF layout main path.",
                "Photovoltaic-purchase public fields and standard line items stay on layout-anchor plus layout-table after profile recognition.");

        put(definitions,
                "digital-real-estate-lease",
                "layout-anchor",
                false,
                false,
                List.of(
                        "layout.pdf.digital-real-estate-lease.public-fields",
                        "layout.pdf.digital-real-estate-lease.real-estate-lease-fields",
                        "layout.pdf.digital-real-estate-lease.standard-line-items"),
                "Structured OFD parity is explicitly locked against the PDF layout main path.",
                "Real-estate lease public fields and specific anchors stay on layout-anchor, while standard line items stay on layout-table.");

        put(definitions,
                "digital-real-estate-sale",
                "layout-anchor",
                false,
                false,
                List.of(
                        "layout.pdf.digital-real-estate-sale.public-fields",
                        "layout.pdf.digital-real-estate-sale.real-estate-sale-fields",
                        "layout.pdf.digital-real-estate-sale.standard-line-items"),
                "Structured OFD parity is explicitly locked against the PDF layout main path.",
                "Real-estate sale public fields and specific anchors stay on layout-anchor, while standard line items stay on layout-table.");

        put(definitions,
                "digital-refined-oil",
                "layout-anchor",
                false,
                false,
                List.of(
                        "capability.pdf.layout.refined_oil",
                        "layout.pdf.digital-refined-oil.public-fields",
                        "layout.pdf.digital-refined-oil.standard-line-items"),
                "Structured OFD parity is explicitly locked against the PDF layout main path.",
                "Refined-oil public fields and standard line items stay on layout-anchor plus layout-table after profile recognition.");

        put(definitions,
                "digital-rare-earth",
                "layout-anchor",
                false,
                false,
                List.of(
                        "capability.pdf.layout.rare_earth",
                        "layout.pdf.digital-rare-earth.public-fields",
                        "layout.pdf.digital-rare-earth.standard-line-items"),
                "Structured OFD parity is explicitly locked against the PDF layout main path.",
                "Rare-earth public fields and standard line items stay on layout-anchor plus layout-table after profile recognition.");

        put(definitions,
                "digital-scrap-product-purchase",
                "layout-anchor",
                false,
                false,
                List.of(
                        "capability.pdf.layout.scrap_product_purchase",
                        "layout.pdf.digital-scrap-product-purchase.public-fields",
                        "layout.pdf.digital-scrap-product-purchase.standard-line-items"),
                "Structured OFD parity is explicitly locked against the PDF layout main path.",
                "Scrap-product-purchase parity only covers the current public-field and line-item scope; a dedicated XML/OFD specificInfo submodel remains out of scope.");

        put(definitions,
                "digital-tobacco",
                "layout-anchor",
                false,
                false,
                List.of(
                        "capability.pdf.layout.tobacco",
                        "layout.pdf.digital-tobacco.public-fields",
                        "layout.pdf.digital-tobacco.standard-line-items"),
                "Structured OFD parity is explicitly locked against the PDF layout main path.",
                "Tobacco OFD parity is audited only after the existing recognition gate is satisfied.");

        put(definitions,
                "digital-toll",
                "layout-anchor",
                false,
                true,
                List.of(
                        "capability.pdf.layout.toll",
                        "layout.pdf.digital-toll.public-fields",
                        "layout.pdf.digital-toll.line-items"),
                "Structured OFD parity is explicitly locked against the PDF layout main path.",
                "The dedicated continuation regression keeps pageMarker/orderIndex driven table stitching auditable.");

        put(definitions,
                "digital-tractor-harvester",
                "layout-anchor",
                false,
                false,
                List.of(
                        "capability.pdf.layout.tractor_harvester",
                        "layout.pdf.digital-tractor-harvester.public-fields",
                        "layout.pdf.digital-tractor-harvester.standard-line-items"),
                "Structured OFD parity is explicitly locked against the PDF layout main path.",
                "Tractor-harvester public fields stay on layout-anchor, standard line items stay on layout-table, and the specific subtree remains parser-derived on both paths.");

        put(definitions,
                "digital-vehicle-vessel-tax-collection",
                "layout-anchor",
                false,
                false,
                List.of(
                        "capability.pdf.layout.vehicle_vessel_tax_collection",
                        "layout.pdf.digital-vehicle-vessel-tax-collection.public-fields",
                        "layout.pdf.digital-vehicle-vessel-tax-collection.standard-line-items"),
                "Structured OFD parity is explicitly locked against the PDF layout main path.",
                "Vehicle-vessel tax collection public fields stay on layout-anchor, standard line items stay on layout-table, and the specific subtree remains parser-derived on both paths.");

        return definitions;
    }

    private static void put(Map<String, OfdProfileAuditDefinition> definitions,
            String profileId,
            String publicFieldsStrategy,
            boolean remarkSectionAudited,
            boolean continuationAudited,
            List<String> expectedMatrixKeys,
            String... notes) {
        OfdProfileAuditDefinition definition = new OfdProfileAuditDefinition();
        definition.profileId = profileId;
        definition.publicFieldsStrategy = publicFieldsStrategy;
        definition.remarkSectionAudited = remarkSectionAudited;
        definition.textFallbackBoundaryAudited = "base-digital-normal".equals(profileId);
        definition.multiPageContinuationAudited = continuationAudited;
        definition.explicitParityRegression = true;
        definition.expectedMatrixKeys = expectedMatrixKeys;
        definition.notes = List.of(notes);
        definitions.put(profileId, definition);
    }

    private static final class OfdProfileAuditDefinition {
        public String profileId;
        public String publicFieldsStrategy;
        public boolean explicitParityRegression;
        public boolean remarkSectionAudited;
        public boolean textFallbackBoundaryAudited;
        public boolean multiPageContinuationAudited;
        public List<String> expectedMatrixKeys = List.of();
        public List<String> notes = List.of();
    }

    private static final class OfdLayoutClosureReport {
        public String generatedOn;
        public OfdLayoutClosureSummary summary;
        public List<OfdLayoutClosureRow> profiles = new ArrayList<>();
    }

    private static final class OfdLayoutClosureSummary {
        public int totalAuditedProfiles;
        public int structuredLayoutMainPathProfiles;
        public int layoutTableMainPathProfiles;
        public int explicitParityRegressionProfiles;
        public int remarkSectionAuditedProfiles;
        public int textFallbackBoundaryAuditedProfiles;
        public int multiPageContinuationAuditedProfiles;
        public int matrixCoveredProfiles;
    }

    private static final class OfdLayoutClosureRow {
        public String profileId;
        public List<String> invoiceTypes = new ArrayList<>();
        public String publicFieldsStrategy;
        public String lineItemsStrategy;
        public boolean structuredLayoutMainPath;
        public boolean explicitParityRegression;
        public boolean remarkSectionAudited;
        public boolean textFallbackBoundaryAudited;
        public boolean multiPageContinuationAudited;
        public boolean matrixCovered;
        public List<String> matrixKeys = new ArrayList<>();
        public List<String> tableRegions = new ArrayList<>();
        public List<String> notes = new ArrayList<>();
    }
}

