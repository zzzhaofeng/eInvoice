package com.zhaofeng.einvoice.core.parser;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.apache.commons.lang3.StringUtils;

import com.zhaofeng.einvoice.core.model.InvoiceDocument;
import com.zhaofeng.einvoice.core.model.SourceFormat;
import com.zhaofeng.einvoice.core.parser.layout.LayoutSnapshot;
import com.zhaofeng.einvoice.core.support.QrSupport;

/**
 * OFD 解析器。
 * 主路径固定为：embedded-xml -> structured layout -> text-fallback。
 */
public class OfdInvoiceParser {

    private final XmlInvoiceParser xmlInvoiceParser;
    private final PdfInvoiceParser pdfInvoiceParser;
    private final OfdTextLayoutExtractor ofdTextLayoutExtractor;

    public OfdInvoiceParser(XmlInvoiceParser xmlInvoiceParser, PdfInvoiceParser pdfInvoiceParser) {
        this.xmlInvoiceParser = xmlInvoiceParser;
        this.pdfInvoiceParser = pdfInvoiceParser;
        this.ofdTextLayoutExtractor = new OfdTextLayoutExtractor();
    }

    // OFD 优先找内嵌 XML；找不到时，再走共享布局链，最后才退化到文本级布局解析。
    public InvoiceDocument parse(byte[] ofdBytes, String fileName) {
        OfdArchive archive = OfdArchive.read(ofdBytes);
        if (archive.originalInvoiceXmlPayload != null) {
            InvoiceDocument invoiceDocument = xmlInvoiceParser.parse(archive.originalInvoiceXmlPayload, fileName,
                    SourceFormat.OFD);
            invoiceDocument.parseMetadata.ofdEmbeddedXmlEntry = archive.originalInvoiceXmlEntry;
            invoiceDocument.parseMetadata.ofdParseStrategy = "embedded-xml";
            invoiceDocument.parseMetadata.extractionMode = "ofd-embedded-xml";
            invoiceDocument.parseMetadata.evidenceFlags.add("embedded-xml");
            invoiceDocument.parseMetadata.parserVersion = "ofd-v4-1.0";
            return invoiceDocument;
        }

        LayoutSnapshot layoutSnapshot = ofdTextLayoutExtractor.extractLayoutSnapshot(archive.layoutXmlEntries);
        boolean structuredLayout = layoutSnapshot.evidenceFlags.contains("layout-ofd-structured");
        // OFD 二维码只在结构化布局路径上尝试独立提取，不复用 PDF 渲染链作为主路径。
        String qrPayload = structuredLayout ? tryDecodeQrFromStructuredOfd(ofdBytes, layoutSnapshot) : null;
        if (StringUtils.isNotBlank(qrPayload)) {
            layoutSnapshot.evidenceFlags.add("layout-ofd-qr-decoded");
        }
        if (!structuredLayout) {
            layoutSnapshot.degradedReasons.add(0, "未命中内嵌 original_invoice.xml，当前按 OFD 版式文本对象执行降级解析");
        }
        InvoiceDocument invoiceDocument = pdfInvoiceParser.parseLayoutSnapshot(
                layoutSnapshot,
                fileName,
                null,
                SourceFormat.OFD,
                qrPayload,
                structuredLayout ? "ofd-v4-1.3-layout" : "ofd-v4-1.2-layout");
        invoiceDocument.parseMetadata.ofdEmbeddedXmlEntry = null;
        invoiceDocument.parseMetadata.ofdParseStrategy = structuredLayout ? "layout" : "text-fallback";
        invoiceDocument.parseMetadata.extractionMode = structuredLayout ? "ofd-layout" : "ofd-layout-text";
        return invoiceDocument;
    }

    // 只要 OFD 已经具备结构化二维码候选区，就尝试直接扫描 OFD 内部图片资源。
    private String tryDecodeQrFromStructuredOfd(byte[] ofdBytes, LayoutSnapshot layoutSnapshot) {
        if (layoutSnapshot.pages.stream().noneMatch(page -> !page.qrCandidates.isEmpty())) {
            return null;
        }

        try (ZipInputStream zipInputStream = new ZipInputStream(new ByteArrayInputStream(ofdBytes))) {
            ZipEntry entry;
            while ((entry = zipInputStream.getNextEntry()) != null) {
                if (!isImageEntry(entry.getName())) {
                    continue;
                }
                ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
                zipInputStream.transferTo(outputStream);
                String decoded = QrSupport.tryDecodeImageBytes(outputStream.toByteArray());
                if (StringUtils.isNotBlank(decoded)) {
                    return decoded;
                }
            }
        } catch (Exception ignored) {
            return null;
        }
        return null;
    }

    private boolean isImageEntry(String entryName) {
        if (StringUtils.isBlank(entryName)) {
            return false;
        }
        String lowerName = entryName.toLowerCase(Locale.ROOT);
        return List.of(".png", ".jpg", ".jpeg", ".bmp", ".gif").stream()
                .anyMatch(lowerName::endsWith);
    }
}
