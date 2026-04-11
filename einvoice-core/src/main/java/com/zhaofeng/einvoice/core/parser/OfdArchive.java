package com.zhaofeng.einvoice.core.parser;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.apache.commons.lang3.StringUtils;

import com.zhaofeng.einvoice.core.model.InvoiceParseException;

/**
 * OFD 压缩包的一次性读取结果。
 * 这里先把主链会反复消费的 embedded-xml 和版式 XML 收口成只读索引，
 * 避免同一个 OFD 在解析过程中重复全量扫描压缩包。
 */
final class OfdArchive {

    final String originalInvoiceXmlEntry;
    final byte[] originalInvoiceXmlPayload;
    final List<EntryPayload> layoutXmlEntries;

    private OfdArchive(String originalInvoiceXmlEntry, byte[] originalInvoiceXmlPayload,
            List<EntryPayload> layoutXmlEntries) {
        this.originalInvoiceXmlEntry = originalInvoiceXmlEntry;
        this.originalInvoiceXmlPayload = originalInvoiceXmlPayload;
        this.layoutXmlEntries = List.copyOf(layoutXmlEntries);
    }

    static OfdArchive read(byte[] ofdBytes) {
        String embeddedXmlEntry = null;
        byte[] embeddedXmlPayload = null;
        List<EntryPayload> layoutXmlEntries = new ArrayList<>();

        try (ZipInputStream zipInputStream = new ZipInputStream(new ByteArrayInputStream(ofdBytes))) {
            ZipEntry entry;
            while ((entry = zipInputStream.getNextEntry()) != null) {
                String normalizedName = normalizeEntryName(entry.getName());
                String lowerName = normalizedName.toLowerCase(Locale.ROOT);
                if (!lowerName.endsWith(".xml")) {
                    continue;
                }

                byte[] payload = readCurrentEntry(zipInputStream);
                if (lowerName.endsWith("original_invoice.xml")) {
                    embeddedXmlEntry = normalizedName;
                    embeddedXmlPayload = payload;
                    continue;
                }
                if (lowerName.contains("/attachs/")) {
                    continue;
                }
                layoutXmlEntries.add(new EntryPayload(normalizedName, payload));
            }
        } catch (Exception ex) {
            throw new InvoiceParseException("读取 OFD 压缩包内容失败", ex);
        }

        return new OfdArchive(embeddedXmlEntry, embeddedXmlPayload, layoutXmlEntries);
    }

    private static byte[] readCurrentEntry(ZipInputStream zipInputStream) throws java.io.IOException {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        zipInputStream.transferTo(outputStream);
        return outputStream.toByteArray();
    }

    private static String normalizeEntryName(String entryName) {
        return StringUtils.defaultString(entryName).replace('\\', '/');
    }

    static final class EntryPayload {
        final String name;
        final byte[] payload;

        private EntryPayload(String name, byte[] payload) {
            this.name = name;
            this.payload = payload;
        }
    }
}
