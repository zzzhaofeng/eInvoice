package com.zhaofeng.einvoice.core.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.zhaofeng.einvoice.core.support.FieldPathAccessor;

class ParseMetadataFieldSourceIndexTest {

    @Test
    void shouldResolveAncestorSourceFromIndexedPaths() {
        InvoiceDocument document = new InvoiceDocument();
        FieldPathAccessor.recordSource(document, "specificInfo.freightServices", SourceFormat.PDF, "layout-table",
                "表格主链");

        assertThat(document.parseMetadata.hasFieldSource("specificInfo.freightServices")).isTrue();
        assertThat(document.parseMetadata.hasAncestorFieldSource("specificInfo.freightServices.departure")).isTrue();
        assertThat(document.parseMetadata.hasAncestorFieldSource("specificInfo.freightServices")).isFalse();
        assertThat(document.parseMetadata
                .hasFieldSourceStrategyOrAncestor("specificInfo.freightServices.departure", "layout-table"))
                .isTrue();
        assertThat(document.parseMetadata
                .hasFieldSourceStrategyOrAncestor("specificInfo.freightServices.departure", "remark-section"))
                .isFalse();
    }

    @Test
    void shouldInvalidateIndexWhenFieldSourceIsOverwritten() {
        InvoiceDocument document = new InvoiceDocument();
        FieldPathAccessor.recordSource(document, "documentInfo.qrInfo", SourceFormat.PDF, "qr-code", "二维码主链");

        assertThat(document.parseMetadata.hasFieldSourceStrategyOrAncestor("documentInfo.qrInfo.invoiceNumber",
                "qr-code")).isTrue();

        FieldPathAccessor.recordSource(document, "documentInfo.qrInfo", SourceFormat.XML, "xml-derived", "XML 映射");

        assertThat(document.parseMetadata.hasFieldSourceStrategyOrAncestor("documentInfo.qrInfo.invoiceNumber",
                "qr-code")).isFalse();
        assertThat(document.parseMetadata.hasFieldSourceStrategyOrAncestor("documentInfo.qrInfo.invoiceNumber",
                "xml-derived")).isTrue();
    }
}
