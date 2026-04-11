package com.zhaofeng.einvoice.core.parser;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;

import org.junit.jupiter.api.Test;

import com.zhaofeng.einvoice.core.model.InvoiceDocument;
import com.zhaofeng.einvoice.core.model.SourceFormat;
import com.zhaofeng.einvoice.core.parser.layout.LayoutInterpreter;
import com.zhaofeng.einvoice.core.spec.SpecCatalog;
import com.zhaofeng.einvoice.core.support.FieldPathAccessor;

class PdfInvoiceParserTest {

    @Test
    void shouldRecordOutpatientSpecificInfoRootSourceWhenPdfFieldsExist() throws Exception {
        PdfInvoiceParser parser = new PdfInvoiceParser(new SpecCatalog(),
                new InvoiceTypeDetector(new SpecCatalog()));
        InvoiceDocument document = new InvoiceDocument();

        FieldPathAccessor.setValue(document, "specificInfo.medicalServiceOutpatient.patientNumber", "OP-001",
                SourceFormat.PDF, "regex");

        invokeRecordSpecificInfoRootSources(parser, document);

        assertThat(document.parseMetadata.fieldSources).containsKey("specificInfo.medicalServiceOutpatient");
        assertThat(document.parseMetadata.fieldSources.get("specificInfo.medicalServiceOutpatient").strategy)
                .isEqualTo("pdf-specific-root");
    }

    @Test
    void shouldRecordInpatientSpecificInfoRootSourceWhenPdfFieldsExist() throws Exception {
        PdfInvoiceParser parser = new PdfInvoiceParser(new SpecCatalog(),
                new InvoiceTypeDetector(new SpecCatalog()));
        InvoiceDocument document = new InvoiceDocument();

        FieldPathAccessor.setValue(document, "specificInfo.medicalServicesInpatient.hospitalizationNumber", "IP-001",
                SourceFormat.PDF, "regex");

        invokeRecordSpecificInfoRootSources(parser, document);

        assertThat(document.parseMetadata.fieldSources).containsKey("specificInfo.medicalServicesInpatient");
        assertThat(document.parseMetadata.fieldSources.get("specificInfo.medicalServicesInpatient").strategy)
                .isEqualTo("pdf-specific-root");
    }

    @Test
    void shouldRecordRealEstateSaleSpecificInfoRootSourceWhenPdfFieldsExist() throws Exception {
        PdfInvoiceParser parser = new PdfInvoiceParser(new SpecCatalog(),
                new InvoiceTypeDetector(new SpecCatalog()));
        InvoiceDocument document = new InvoiceDocument();

        FieldPathAccessor.setValue(document, "specificInfo.realEstateSales.realEstateAddress", "深圳市南山区科技园1号",
                SourceFormat.PDF, "regex");

        invokeRecordSpecificInfoRootSources(parser, document);

        assertThat(document.parseMetadata.fieldSources).containsKey("specificInfo.realEstateSales");
        assertThat(document.parseMetadata.fieldSources.get("specificInfo.realEstateSales").strategy)
                .isEqualTo("pdf-specific-root");
    }

    @Test
    void shouldPreserveBalancedTaxCategoryStarsInLayoutLineItemName() throws Exception {
        PdfInvoiceParser parser = new PdfInvoiceParser(new SpecCatalog(),
                new InvoiceTypeDetector(new SpecCatalog()));
        LayoutInterpreter.TableRow row = new LayoutInterpreter.TableRow();
        row.leadingText = "*谷物*小麦";
        row.columnValues.put("amount", "1029357.80");
        row.columnValues.put("tax_rate", "9%");
        row.columnValues.put("tax_amount", "92642.20");

        InvoiceDocument.LineItem lineItem = invokeParseStandardLayoutLineItem(parser, row);

        assertThat(lineItem).isNotNull();
        assertThat(lineItem.name).isEqualTo("*谷物*小麦");
    }

    @Test
    void shouldStillTrimSingleLeadingStarInLayoutLineItemName() throws Exception {
        PdfInvoiceParser parser = new PdfInvoiceParser(new SpecCatalog(),
                new InvoiceTypeDetector(new SpecCatalog()));
        LayoutInterpreter.TableRow row = new LayoutInterpreter.TableRow();
        row.leadingText = "*咨询服务";
        row.columnValues.put("amount", "100.00");
        row.columnValues.put("tax_rate", "13%");
        row.columnValues.put("tax_amount", "13.00");

        InvoiceDocument.LineItem lineItem = invokeParseStandardLayoutLineItem(parser, row);

        assertThat(lineItem).isNotNull();
        assertThat(lineItem.name).isEqualTo("咨询服务");
    }

    private void invokeRecordSpecificInfoRootSources(PdfInvoiceParser parser, InvoiceDocument document)
            throws Exception {
        Method method = PdfInvoiceParser.class.getDeclaredMethod("recordSpecificInfoRootSources",
                InvoiceDocument.class);
        method.setAccessible(true);
        method.invoke(parser, document);
    }

    private InvoiceDocument.LineItem invokeParseStandardLayoutLineItem(PdfInvoiceParser parser,
            LayoutInterpreter.TableRow row) throws Exception {
        Method method = PdfInvoiceParser.class.getDeclaredMethod("parseStandardLayoutLineItem",
                LayoutInterpreter.TableRow.class);
        method.setAccessible(true);
        return (InvoiceDocument.LineItem) method.invoke(parser, row);
    }
}

