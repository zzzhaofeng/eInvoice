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
import java.util.Set;

import org.apache.commons.lang3.StringUtils;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

class PdfProfileClosureReportTest {

    private static final Path REPORT_DIR = Paths.get("target", "reports");
    private static final String REPORT_BASENAME = "pdf-profile-closure-report";

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper()
            .findAndRegisterModules()
            .enable(SerializationFeature.INDENT_OUTPUT);

    private static final Set<String> COMMON_PUBLIC_FIELDS = Set.of(
            "documentInfo.title",
            "documentInfo.invoiceNumber",
            "documentInfo.issueDate",
            "buyer.name",
            "buyer.taxId",
            "seller.name",
            "seller.taxId",
            "totals.amountExcludingTax",
            "totals.taxAmount",
            "totals.amountIncludingTax",
            "totals.amountIncludingTaxUpper",
            "remarks.drawer",
            "remarks.payee",
            "remarks.reviewer");

    private static final Map<String, ProfileClosureDefinition> PROFILE_CLOSURES = buildProfileClosures();

    @Test
    void shouldGeneratePdfProfileClosureReport() throws IOException {
        SpecCatalog specCatalog = new SpecCatalog();

        List<String> profileIds = specCatalog.getPdfLayoutProfiles().stream()
                .map(profile -> profile.id)
                .sorted()
                .toList();
        assertThat(PROFILE_CLOSURES.keySet()).containsExactlyInAnyOrderElementsOf(profileIds);

        List<ProfileClosureReportRow> profiles = specCatalog.getPdfLayoutProfiles().stream()
                .sorted(Comparator.comparing(profile -> profile.id))
                .map(profile -> buildRow(specCatalog, profile, PROFILE_CLOSURES.get(profile.id)))
                .toList();

        ReportSummary summary = buildSummary(profiles);
        PdfProfileClosureReport report = new PdfProfileClosureReport();
        report.generatedOn = LocalDate.now().toString();
        report.totalProfiles = profiles.size();
        report.summary = summary;
        report.profiles = profiles;

        Files.createDirectories(REPORT_DIR);
        OBJECT_MAPPER.writeValue(REPORT_DIR.resolve(REPORT_BASENAME + ".json").toFile(), report);
        Files.writeString(REPORT_DIR.resolve(REPORT_BASENAME + ".md"), renderMarkdown(report), StandardCharsets.UTF_8);

        assertThat(summary.totalProfiles).isEqualTo(23);
        assertThat(summary.publicFields.stableLayoutMainPath).isEqualTo(21);
        assertThat(summary.publicFields.transitionalLayoutMainPath).isEqualTo(0);
        assertThat(summary.publicFields.specificFieldsOnly).isEqualTo(0);
        assertThat(summary.publicFields.textProfileOnly).isEqualTo(0);
        assertThat(summary.publicFields.blockedHeaderOnly).isEqualTo(2);
        assertThat(summary.publicFields.sameClassGapStrict).isEqualTo(0);
        assertThat(summary.publicFields.sameClassGapWide).isEqualTo(2);
        assertThat(summary.lineItems.layoutTableMainPath).isEqualTo(21);
        assertThat(summary.lineItems.layoutTableWithRegionFallback).isEqualTo(0);
        assertThat(summary.lineItems.templateLinesMainPath).isEqualTo(0);
        assertThat(summary.lineItems.blockedOrNotModeled).isEqualTo(2);
    }

    private static ProfileClosureReportRow buildRow(SpecCatalog specCatalog,
            SpecAssetModels.PdfLayoutProfileDefinition profile,
            ProfileClosureDefinition definition) {
        List<SpecAssetModels.NormativeMatrixEntry> matrixEntries = specCatalog.getNormativeMatrix().stream()
                .filter(entry -> profile.id.equals(String.valueOf(entry.attributes.get("profileId"))))
                .filter(entry -> !StringUtils.startsWith(entry.key, "evidence."))
                .sorted(Comparator.comparing(entry -> entry.key))
                .toList();

        List<String> matrixKeys = matrixEntries.stream()
                .map(entry -> entry.key)
                .toList();

        List<String> commonFieldRules = profile.fieldRules.stream()
                .map(rule -> rule.fieldKey)
                .filter(COMMON_PUBLIC_FIELDS::contains)
                .distinct()
                .sorted()
                .toList();

        List<String> regionModes = profile.regions.stream()
                .map(region -> region.id + ":" + region.mode)
                .toList();

        boolean blockedDetailBoundary = profile.invoiceTypes.stream()
                .anyMatch(invoiceType -> hasBlockedDetailBoundary(specCatalog, invoiceType));

        ProfileClosureReportRow row = new ProfileClosureReportRow();
        row.profileId = profile.id;
        row.invoiceTypes = new ArrayList<>(profile.invoiceTypes);
        row.publicFieldsStatus = definition.publicFieldsStatus.name();
        row.lineItemsStatus = definition.lineItemsStatus.name();
        row.sameClassGapStrict = definition.publicFieldsStatus != PublicFieldsStatus.STABLE_LAYOUT_MAIN_PATH
                && definition.publicFieldsStatus != PublicFieldsStatus.BLOCKED_HEADER_ONLY;
        row.sameClassGapWide = definition.publicFieldsStatus != PublicFieldsStatus.STABLE_LAYOUT_MAIN_PATH;
        row.blockedDetailBoundary = blockedDetailBoundary;
        row.hasMatrixPublicFields = matrixKeys.stream().anyMatch(key -> key.endsWith(".public-fields"));
        row.hasMatrixHeaderFields = matrixKeys.stream().anyMatch(key -> key.endsWith(".header-fields"));
        row.hasMatrixStandardLineItems = matrixKeys.stream().anyMatch(key -> key.endsWith(".standard-line-items"));
        row.hasMatrixRemarkBlock = matrixKeys.stream().anyMatch(key -> key.endsWith(".remark-block"));
        row.matrixKeys = matrixKeys;
        row.commonFieldRuleKeys = commonFieldRules;
        row.regionModes = regionModes;
        row.notes = new ArrayList<>(definition.notes);
        return row;
    }

    private static boolean hasBlockedDetailBoundary(SpecCatalog specCatalog, String invoiceType) {
        return specCatalog.findNormativeMatrixEntry("invoiceType." + invoiceType + ".detail")
                .map(entry -> entry.blocked || Objects.equals(entry.evidenceStatus, "blocked"))
                .orElse(false);
    }

    private static ReportSummary buildSummary(List<ProfileClosureReportRow> profiles) {
        ReportSummary summary = new ReportSummary();
        summary.totalProfiles = profiles.size();
        summary.publicFields = new PublicFieldsSummary();
        summary.lineItems = new LineItemsSummary();

        for (ProfileClosureReportRow row : profiles) {
            PublicFieldsStatus publicFieldsStatus = PublicFieldsStatus.valueOf(row.publicFieldsStatus);
            switch (publicFieldsStatus) {
                case STABLE_LAYOUT_MAIN_PATH -> summary.publicFields.stableLayoutMainPath++;
                case TRANSITIONAL_LAYOUT_MAIN_PATH -> summary.publicFields.transitionalLayoutMainPath++;
                case SPECIFIC_FIELDS_ONLY -> summary.publicFields.specificFieldsOnly++;
                case TEXT_PROFILE_ONLY -> summary.publicFields.textProfileOnly++;
                case BLOCKED_HEADER_ONLY -> summary.publicFields.blockedHeaderOnly++;
            }
            if (row.sameClassGapStrict) {
                summary.publicFields.sameClassGapStrict++;
            }
            if (row.sameClassGapWide) {
                summary.publicFields.sameClassGapWide++;
            }

            LineItemsStatus lineItemsStatus = LineItemsStatus.valueOf(row.lineItemsStatus);
            switch (lineItemsStatus) {
                case LAYOUT_TABLE_MAIN_PATH -> summary.lineItems.layoutTableMainPath++;
                case LAYOUT_TABLE_WITH_REGION_FALLBACK -> summary.lineItems.layoutTableWithRegionFallback++;
                case TEMPLATE_LINES_MAIN_PATH -> summary.lineItems.templateLinesMainPath++;
                case BLOCKED_OR_NOT_MODELED -> summary.lineItems.blockedOrNotModeled++;
            }
        }

        return summary;
    }

    private static String renderMarkdown(PdfProfileClosureReport report) {
        StringBuilder builder = new StringBuilder();
        builder.append("# PDF Profile Closure Report").append(System.lineSeparator()).append(System.lineSeparator());
        builder.append("- Generated on: `").append(report.generatedOn).append('`').append(System.lineSeparator());
        builder.append("- Total PDF profiles: `").append(report.totalProfiles).append('`').append(System.lineSeparator());
        builder.append("- Public-field same-class gap, strict: `").append(report.summary.publicFields.sameClassGapStrict)
                .append("`").append(System.lineSeparator());
        builder.append("- Public-field same-class gap, wide: `").append(report.summary.publicFields.sameClassGapWide)
                .append("`").append(System.lineSeparator()).append(System.lineSeparator());

        builder.append("## Public Fields Summary").append(System.lineSeparator()).append(System.lineSeparator());
        builder.append("- Stable layout main path: `").append(report.summary.publicFields.stableLayoutMainPath)
                .append("`").append(System.lineSeparator());
        builder.append("- Transitional layout main path: `")
                .append(report.summary.publicFields.transitionalLayoutMainPath).append('`')
                .append(System.lineSeparator());
        builder.append("- Specific-fields only: `").append(report.summary.publicFields.specificFieldsOnly)
                .append("`").append(System.lineSeparator());
        builder.append("- Text-profile only: `").append(report.summary.publicFields.textProfileOnly)
                .append("`").append(System.lineSeparator());
        builder.append("- Blocked header only: `").append(report.summary.publicFields.blockedHeaderOnly)
                .append("`").append(System.lineSeparator()).append(System.lineSeparator());

        builder.append("## Line Items Summary").append(System.lineSeparator()).append(System.lineSeparator());
        builder.append("- Layout-table main path: `").append(report.summary.lineItems.layoutTableMainPath)
                .append("`").append(System.lineSeparator());
        builder.append("- Layout-table with region fallback: `")
                .append(report.summary.lineItems.layoutTableWithRegionFallback).append('`')
                .append(System.lineSeparator());
        builder.append("- Template-lines main path: `").append(report.summary.lineItems.templateLinesMainPath)
                .append("`").append(System.lineSeparator());
        builder.append("- Blocked or not modeled: `").append(report.summary.lineItems.blockedOrNotModeled)
                .append("`").append(System.lineSeparator()).append(System.lineSeparator());

        builder.append("## Profiles").append(System.lineSeparator()).append(System.lineSeparator());
        builder.append("| profileId | publicFields | lineItems | strictGap | blocked | matrixKeys |").append(System.lineSeparator());
        builder.append("| --- | --- | --- | --- | --- | --- |").append(System.lineSeparator());
        for (ProfileClosureReportRow row : report.profiles) {
            builder.append("| `").append(row.profileId).append("` | `").append(row.publicFieldsStatus).append("` | `")
                    .append(row.lineItemsStatus).append("` | `")
                    .append(row.sameClassGapStrict ? "yes" : "no").append("` | `")
                    .append(row.blockedDetailBoundary ? "yes" : "no").append("` | `")
                    .append(String.join(", ", row.matrixKeys)).append("` |")
                    .append(System.lineSeparator());
        }

        return builder.toString();
    }

    private static Map<String, ProfileClosureDefinition> buildProfileClosures() {
        Map<String, ProfileClosureDefinition> definitions = new LinkedHashMap<>();

        put(definitions, "base-digital-special",
                PublicFieldsStatus.STABLE_LAYOUT_MAIN_PATH,
                LineItemsStatus.LAYOUT_TABLE_MAIN_PATH,
                "Public fields and standard line items stay on the structured layout main path.");
        put(definitions, "base-digital-normal",
                PublicFieldsStatus.STABLE_LAYOUT_MAIN_PATH,
                LineItemsStatus.LAYOUT_TABLE_MAIN_PATH,
                "Public fields and standard line items stay on the structured layout main path.");
        put(definitions, "digital-agricultural-purchase",
                PublicFieldsStatus.STABLE_LAYOUT_MAIN_PATH,
                LineItemsStatus.LAYOUT_TABLE_MAIN_PATH,
                "Public fields and standard line items stay on the dedicated layout-table main path.");
        put(definitions, "digital-agricultural-sale",
                PublicFieldsStatus.STABLE_LAYOUT_MAIN_PATH,
                LineItemsStatus.LAYOUT_TABLE_MAIN_PATH,
                "Public fields and standard line items stay on the dedicated layout-table main path.");
        put(definitions, "digital-civil-aviation",
                PublicFieldsStatus.BLOCKED_HEADER_ONLY,
                LineItemsStatus.BLOCKED_OR_NOT_MODELED,
                "Only header invoice-type fields are supported; detail fields stay blocked.");
        put(definitions, "digital-construction-service",
                PublicFieldsStatus.STABLE_LAYOUT_MAIN_PATH,
                LineItemsStatus.LAYOUT_TABLE_MAIN_PATH,
                "Public fields and construction-service details stay on the structured layout main path.");
        put(definitions, "digital-differential-taxation",
                PublicFieldsStatus.STABLE_LAYOUT_MAIN_PATH,
                LineItemsStatus.LAYOUT_TABLE_MAIN_PATH,
                "Public fields and standard line items stay on the dedicated layout-table main path.");
        put(definitions, "digital-electronic-tobacco",
                PublicFieldsStatus.STABLE_LAYOUT_MAIN_PATH,
                LineItemsStatus.LAYOUT_TABLE_MAIN_PATH,
                "Public fields and standard line items stay on the layout main path; recognition still depends on explicit templateId or obvious goods keywords.");
        put(definitions, "digital-freight-transport",
                PublicFieldsStatus.STABLE_LAYOUT_MAIN_PATH,
                LineItemsStatus.LAYOUT_TABLE_MAIN_PATH,
                "Public fields, project rows, and freight-specific tables stay on the shared layout main path.");
        put(definitions, "digital-medical-inpatient",
                PublicFieldsStatus.STABLE_LAYOUT_MAIN_PATH,
                LineItemsStatus.LAYOUT_TABLE_MAIN_PATH,
                "Public fields and inpatient tables stay on the shared layout-table main path.");
        put(definitions, "digital-medical-outpatient",
                PublicFieldsStatus.STABLE_LAYOUT_MAIN_PATH,
                LineItemsStatus.LAYOUT_TABLE_MAIN_PATH,
                "Public fields and outpatient tables stay on the shared layout-table main path.");
        put(definitions, "digital-passenger-transport",
                PublicFieldsStatus.STABLE_LAYOUT_MAIN_PATH,
                LineItemsStatus.LAYOUT_TABLE_MAIN_PATH,
                "Public fields, project rows, and passenger-specific tables stay on the shared layout main path.");
        put(definitions, "digital-photovoltaic-purchase",
                PublicFieldsStatus.STABLE_LAYOUT_MAIN_PATH,
                LineItemsStatus.LAYOUT_TABLE_MAIN_PATH,
                "Public fields and standard line items stay on the dedicated layout-table main path.");
        put(definitions, "digital-railway",
                PublicFieldsStatus.BLOCKED_HEADER_ONLY,
                LineItemsStatus.BLOCKED_OR_NOT_MODELED,
                "Only header invoice-type fields are supported; detail fields stay blocked.");
        put(definitions, "digital-rare-earth",
                PublicFieldsStatus.STABLE_LAYOUT_MAIN_PATH,
                LineItemsStatus.LAYOUT_TABLE_MAIN_PATH,
                "Public fields and standard line items stay on the dedicated layout-table main path.");
        put(definitions, "digital-real-estate-lease",
                PublicFieldsStatus.STABLE_LAYOUT_MAIN_PATH,
                LineItemsStatus.LAYOUT_TABLE_MAIN_PATH,
                "Public fields, real-estate anchors, and standard line items stay on the structured layout main path.");
        put(definitions, "digital-real-estate-sale",
                PublicFieldsStatus.STABLE_LAYOUT_MAIN_PATH,
                LineItemsStatus.LAYOUT_TABLE_MAIN_PATH,
                "Public fields, real-estate anchors, and standard line items stay on the structured layout main path.");
        put(definitions, "digital-refined-oil",
                PublicFieldsStatus.STABLE_LAYOUT_MAIN_PATH,
                LineItemsStatus.LAYOUT_TABLE_MAIN_PATH,
                "Public fields and standard line items stay on the dedicated layout-table main path.");
        put(definitions, "digital-scrap-product-purchase",
                PublicFieldsStatus.STABLE_LAYOUT_MAIN_PATH,
                LineItemsStatus.LAYOUT_TABLE_MAIN_PATH,
                "Public fields and standard line items stay on the layout main path; a dedicated XML/OFD specificInfo submodel is still out of scope.");
        put(definitions, "digital-tobacco",
                PublicFieldsStatus.STABLE_LAYOUT_MAIN_PATH,
                LineItemsStatus.LAYOUT_TABLE_MAIN_PATH,
                "Public fields and standard line items stay on the layout main path; recognition still depends on explicit templateId or obvious goods keywords.");
        put(definitions, "digital-toll",
                PublicFieldsStatus.STABLE_LAYOUT_MAIN_PATH,
                LineItemsStatus.LAYOUT_TABLE_MAIN_PATH,
                "Public fields and toll line items stay on the structured layout main path.");
        put(definitions, "digital-tractor-harvester",
                PublicFieldsStatus.STABLE_LAYOUT_MAIN_PATH,
                LineItemsStatus.LAYOUT_TABLE_MAIN_PATH,
                "Public fields and standard line items stay on the dedicated layout-table main path.");
        put(definitions, "digital-vehicle-vessel-tax-collection",
                PublicFieldsStatus.STABLE_LAYOUT_MAIN_PATH,
                LineItemsStatus.LAYOUT_TABLE_MAIN_PATH,
                "Public fields and standard line items stay on the dedicated layout-table main path.");

        return definitions;
    }

    private static void put(Map<String, ProfileClosureDefinition> definitions,
            String profileId,
            PublicFieldsStatus publicFieldsStatus,
            LineItemsStatus lineItemsStatus,
            String note) {
        ProfileClosureDefinition definition = new ProfileClosureDefinition();
        definition.profileId = profileId;
        definition.publicFieldsStatus = publicFieldsStatus;
        definition.lineItemsStatus = lineItemsStatus;
        definition.notes.add(note);
        definitions.put(profileId, definition);
    }

    private enum PublicFieldsStatus {
        STABLE_LAYOUT_MAIN_PATH,
        TRANSITIONAL_LAYOUT_MAIN_PATH,
        SPECIFIC_FIELDS_ONLY,
        TEXT_PROFILE_ONLY,
        BLOCKED_HEADER_ONLY
    }

    private enum LineItemsStatus {
        LAYOUT_TABLE_MAIN_PATH,
        LAYOUT_TABLE_WITH_REGION_FALLBACK,
        TEMPLATE_LINES_MAIN_PATH,
        BLOCKED_OR_NOT_MODELED
    }

    private static final class ProfileClosureDefinition {
        public String profileId;
        public PublicFieldsStatus publicFieldsStatus;
        public LineItemsStatus lineItemsStatus;
        public List<String> notes = new ArrayList<>();
    }

    private static final class PdfProfileClosureReport {
        public String generatedOn;
        public int totalProfiles;
        public ReportSummary summary;
        public List<ProfileClosureReportRow> profiles = new ArrayList<>();
    }

    private static final class ReportSummary {
        public int totalProfiles;
        public PublicFieldsSummary publicFields;
        public LineItemsSummary lineItems;
    }

    private static final class PublicFieldsSummary {
        public int stableLayoutMainPath;
        public int transitionalLayoutMainPath;
        public int specificFieldsOnly;
        public int textProfileOnly;
        public int blockedHeaderOnly;
        public int sameClassGapStrict;
        public int sameClassGapWide;
    }

    private static final class LineItemsSummary {
        public int layoutTableMainPath;
        public int layoutTableWithRegionFallback;
        public int templateLinesMainPath;
        public int blockedOrNotModeled;
    }

    private static final class ProfileClosureReportRow {
        public String profileId;
        public List<String> invoiceTypes = new ArrayList<>();
        public String publicFieldsStatus;
        public String lineItemsStatus;
        public boolean sameClassGapStrict;
        public boolean sameClassGapWide;
        public boolean blockedDetailBoundary;
        public boolean hasMatrixPublicFields;
        public boolean hasMatrixHeaderFields;
        public boolean hasMatrixStandardLineItems;
        public boolean hasMatrixRemarkBlock;
        public List<String> matrixKeys = new ArrayList<>();
        public List<String> commonFieldRuleKeys = new ArrayList<>();
        public List<String> regionModes = new ArrayList<>();
        public List<String> notes = new ArrayList<>();
    }
}

