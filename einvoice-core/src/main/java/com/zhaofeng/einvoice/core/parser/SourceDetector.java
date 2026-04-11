package com.zhaofeng.einvoice.core.parser;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.zip.ZipInputStream;

import com.zhaofeng.einvoice.core.model.InvoiceParseException;
import com.zhaofeng.einvoice.core.model.SourceFormat;

/**
 * 根据文件头和压缩包内容判断真实来源格式。
 * 当前只负责识别 PDF / OFD / XML，不负责更细的票种判断。
 */
public class SourceDetector {

    // 先看魔数，再看压缩包内部结构，最后再退到 XML 文本特征识别。
    public SourceFormat detect(byte[] payload, String fileName) {
        if (payload == null || payload.length == 0) {
            throw new InvoiceParseException("发票文件内容为空");
        }
        if (startsWith(payload, "%PDF-")) {
            return SourceFormat.PDF;
        }
        if (startsWith(payload, "PK")) {
            return detectZipType(payload, fileName);
        }
        String prefix = new String(payload, 0, Math.min(payload.length, 256), StandardCharsets.UTF_8)
                .trim()
                .toLowerCase(Locale.ROOT);
        if (prefix.startsWith("<?xml") || prefix.startsWith("<")) {
            return SourceFormat.XML;
        }
        throw new InvoiceParseException("无法识别发票来源格式");
    }

    // OFD 本质上是压缩包，这里通过典型入口文件判定是否属于受支持的 OFD 结构。
    private SourceFormat detectZipType(byte[] payload, String fileName) {
        try (ZipInputStream zipInputStream = new ZipInputStream(new ByteArrayInputStream(payload))) {
            java.util.zip.ZipEntry entry;
            while ((entry = zipInputStream.getNextEntry()) != null) {
                String name = entry.getName().toLowerCase(Locale.ROOT);
                if (name.endsWith("ofd.xml") || name.contains("original_invoice.xml")) {
                    return SourceFormat.OFD;
                }
            }
        } catch (Exception ex) {
            throw new InvoiceParseException("检查压缩包内容以识别来源格式时失败", ex);
        }
        String lowerFileName = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        if (lowerFileName.endsWith(".ofd")) {
            return SourceFormat.OFD;
        }
        throw new InvoiceParseException("压缩包内容不符合已支持的 OFD 结构");
    }

    private boolean startsWith(byte[] payload, String expected) {
        if (payload.length < expected.length()) {
            return false;
        }
        for (int index = 0; index < expected.length(); index++) {
            if (payload[index] != expected.charAt(index)) {
                return false;
            }
        }
        return true;
    }
}
