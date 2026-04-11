package com.zhaofeng.einvoice.core.support;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.imageio.ImageIO;

import org.apache.commons.lang3.StringUtils;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceDictionary;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceEntry;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.LuminanceSource;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.NotFoundException;
import com.google.zxing.Result;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.GlobalHistogramBinarizer;
import com.google.zxing.common.HybridBinarizer;
import com.zhaofeng.einvoice.core.model.InvoiceDocument;
import com.zhaofeng.einvoice.core.model.SourceFormat;

/**
 * 二维码辅助工具。
 * 负责二维码主串解析、PDF 图像扫描、字段回填和当前 CRC 计算/格式校验。
 */
public final class QrSupport {

    private static final int[] QR_SCAN_DPI_CANDIDATES = { 300, 220, 160 };
    private static final Map<DecodeHintType, Object> QR_DECODE_HINTS = createDecodeHints();
    private static final Map<DecodeHintType, Object> QR_FAST_DECODE_HINTS = createFastDecodeHints();
    private static final ThreadLocal<MultiFormatReader> QR_READERS = ThreadLocal.withInitial(MultiFormatReader::new);
    private static final int MIN_EMBEDDED_QR_EDGE = 48;
    private static final int MAX_EMBEDDED_QR_EDGE = 1600;
    private static final double EMBEDDED_QR_MIN_ASPECT_RATIO = 0.75d;
    private static final double EMBEDDED_QR_MAX_ASPECT_RATIO = 1.35d;

    private QrSupport() {
    }

    // 把二维码主串按约定顺序拆回 documentInfo.qrInfo.*，并统一记录来源策略。
    public static void populateFromRawPayload(InvoiceDocument document, String rawPayload, SourceFormat sourceFormat, String strategy) {
        String normalizedPayload = normalizePayload(rawPayload);
        if (StringUtils.isBlank(normalizedPayload)) {
            return;
        }

        String[] parts = normalizedPayload.split(",", -1);
        FieldPathAccessor.setValue(document, "documentInfo.qrInfo.rawPayload", normalizedPayload, sourceFormat, strategy);
        if (parts.length > 0) {
            FieldPathAccessor.setValue(document, "documentInfo.qrInfo.version", parts[0], sourceFormat, strategy);
        }
        if (parts.length > 1) {
            FieldPathAccessor.setValue(document, "documentInfo.qrInfo.invoiceTypeCode", parts[1], sourceFormat, strategy);
        }
        if (parts.length > 2) {
            FieldPathAccessor.setValue(document, "documentInfo.qrInfo.invoiceCode", parts[2], sourceFormat, strategy);
        }
        if (parts.length > 3) {
            FieldPathAccessor.setValue(document, "documentInfo.qrInfo.invoiceNumber", parts[3], sourceFormat, strategy);
        }
        if (parts.length > 4) {
            FieldPathAccessor.setValue(document, "documentInfo.qrInfo.amountIncludingTax", parts[4], sourceFormat, strategy);
        }
        if (parts.length > 5) {
            FieldPathAccessor.setValue(document, "documentInfo.qrInfo.issueDate", parts[5], sourceFormat, strategy);
        }
        if (parts.length > 6) {
            FieldPathAccessor.setValue(document, "documentInfo.qrInfo.checksum", parts[6], sourceFormat, strategy);
        }
        if (parts.length > 7) {
            FieldPathAccessor.setValue(document, "documentInfo.qrInfo.crc", parts[7], sourceFormat, strategy);
        }
    }

    // PDF 侧优先整页扫描，再裁顶部左侧候选区补扫，尽量不把二维码识别绑死在单一 DPI 上。
    public static String tryDecodePdfQr(PDDocument document) {
        if (document == null || document.getNumberOfPages() == 0) {
            return null;
        }

        // 优先直接读取 PDF 内嵌图片/注释外观中的二维码，避免每次都走整页栅格化。
        String directDecoded = tryDecodePdfQrFromEmbeddedImages(document.getPage(0));
        if (StringUtils.isNotBlank(directDecoded)) {
            return normalizePayload(directDecoded);
        }

        PDFRenderer renderer = new PDFRenderer(document);
        try {
            for (int dpi : QR_SCAN_DPI_CANDIDATES) {
                BufferedImage fullPage = renderer.renderImageWithDPI(0, dpi, ImageType.GRAY);
                String decoded = decodeQrText(cropTopLeftRegion(fullPage));
                if (StringUtils.isNotBlank(decoded)) {
                    return normalizePayload(decoded);
                }

                decoded = decodeQrText(fullPage);
                if (StringUtils.isNotBlank(decoded)) {
                    return normalizePayload(decoded);
                }
            }
        } catch (IOException ignored) {
            return null;
        }
        return null;
    }

    private static String tryDecodePdfQrFromEmbeddedImages(PDPage page) {
        if (page == null) {
            return null;
        }
        try {
            Set<Object> visited = Collections.newSetFromMap(new IdentityHashMap<>());
            String decoded = tryDecodeFromResources(page.getResources(), visited);
            if (StringUtils.isNotBlank(decoded)) {
                return decoded;
            }
            for (PDAnnotation annotation : page.getAnnotations()) {
                decoded = tryDecodeFromAnnotation(annotation, visited);
                if (StringUtils.isNotBlank(decoded)) {
                    return decoded;
                }
            }
        } catch (IOException ignored) {
            return null;
        }
        return null;
    }

    private static String tryDecodeFromAnnotation(PDAnnotation annotation, Set<Object> visited) throws IOException {
        if (annotation == null) {
            return null;
        }

        PDAppearanceStream normalAppearanceStream = annotation.getNormalAppearanceStream();
        String decoded = tryDecodeFromForm(normalAppearanceStream, visited);
        if (StringUtils.isNotBlank(decoded)) {
            return decoded;
        }

        PDAppearanceDictionary appearanceDictionary = annotation.getAppearance();
        if (appearanceDictionary == null) {
            return null;
        }
        return tryDecodeFromAppearanceEntry(appearanceDictionary.getNormalAppearance(), visited);
    }

    private static String tryDecodeFromAppearanceEntry(PDAppearanceEntry entry, Set<Object> visited) throws IOException {
        if (entry == null) {
            return null;
        }
        if (entry.isStream()) {
            return tryDecodeFromForm(entry.getAppearanceStream(), visited);
        }
        if (!entry.isSubDictionary()) {
            return null;
        }
        for (PDAppearanceStream stream : entry.getSubDictionary().values()) {
            String decoded = tryDecodeFromForm(stream, visited);
            if (StringUtils.isNotBlank(decoded)) {
                return decoded;
            }
        }
        return null;
    }

    private static String tryDecodeFromResources(PDResources resources, Set<Object> visited) throws IOException {
        if (resources == null || !visited.add(resources)) {
            return null;
        }
        for (COSName name : resources.getXObjectNames()) {
            PDXObject xObject = resources.getXObject(name);
            if (xObject == null) {
                continue;
            }
            String decoded = tryDecodeFromXObject(xObject, visited);
            if (StringUtils.isNotBlank(decoded)) {
                return decoded;
            }
        }
        return null;
    }

    private static String tryDecodeFromXObject(PDXObject xObject, Set<Object> visited) throws IOException {
        if (xObject == null || !visited.add(xObject)) {
            return null;
        }
        if (xObject instanceof PDImageXObject imageXObject) {
            if (!looksLikeEmbeddedQrCandidate(imageXObject)) {
                return null;
            }
            return tryDecodeImageQr(imageXObject.getImage());
        }
        if (xObject instanceof PDFormXObject formXObject) {
            return tryDecodeFromForm(formXObject, visited);
        }
        return null;
    }

    private static String tryDecodeFromForm(PDFormXObject formXObject, Set<Object> visited) throws IOException {
        if (formXObject == null) {
            return null;
        }
        String decoded = tryDecodeFromResources(formXObject.getResources(), visited);
        if (StringUtils.isNotBlank(decoded)) {
            return decoded;
        }
        return null;
    }

    public static String tryDecodeImageBytes(byte[] imageBytes) {
        if (imageBytes == null || imageBytes.length == 0) {
            return null;
        }
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(imageBytes));
            return tryDecodeImageQr(image);
        } catch (IOException ignored) {
            return null;
        }
    }

    public static String tryDecodeImageQr(BufferedImage image) {
        return normalizePayload(decodeQrText(image));
    }

    public static boolean isCrcFormatValid(String crc) {
        return StringUtils.isNotBlank(crc) && crc.matches("^[0-9A-Fa-f]{4}$");
    }

    /**
     * 二维码字段可见性按“当前来源路径”统一收口。
     * 这里不能因为内部对象里恰好有值，就放大 XML / OFD 的公开可见范围。
     */
    public static boolean isQrFieldVisibleOnCurrentPath(InvoiceDocument document, String fieldKey, SourceFormat sourceFormat) {
        if (document == null || StringUtils.isBlank(fieldKey)) {
            return false;
        }
        if (isOfdTextFallbackDocument(document)) {
            return false;
        }
        if (sourceFormat == SourceFormat.PDF) {
            return true;
        }
        if (sourceFormat == SourceFormat.XML) {
            return hasFieldSourceStrategy(document, fieldKey, "xml-derived");
        }
        if (sourceFormat == SourceFormat.OFD) {
            if (isOfdEmbeddedXmlDocument(document)) {
                return hasFieldSourceStrategy(document, fieldKey, "xml-derived");
            }
            if (isOfdLayoutDocument(document)) {
                return hasFieldSourceStrategy(document, fieldKey, "qr-code");
            }
        }
        return false;
    }

    // 当前 CRC 逻辑仍按既有门禁实现，仅用于校验和证据比对，不在这里做算法推断。
    public static String computePayloadCrc(String rawPayload) {
        String normalizedPayload = normalizePayload(rawPayload);
        if (StringUtils.isBlank(normalizedPayload)) {
            return null;
        }

        String[] parts = normalizedPayload.split(",", -1);
        if (parts.length < 8) {
            return null;
        }
        return computePayloadPrefixCrc(String.join(",", Arrays.copyOf(parts, 7)) + ",");
    }

    public static String computePayloadPrefixCrc(String payloadPrefix) {
        if (StringUtils.isBlank(payloadPrefix)) {
            return null;
        }

        int crc = 0x0000;
        byte[] bytes = payloadPrefix.getBytes(StandardCharsets.US_ASCII);
        for (byte currentByte : bytes) {
            crc ^= currentByte & 0xFF;
            for (int bit = 0; bit < 8; bit++) {
                if ((crc & 0x0001) != 0) {
                    crc = (crc >>> 1) ^ 0xA001;
                } else {
                    crc >>>= 1;
                }
            }
        }
        return String.format(java.util.Locale.ROOT, "%04X", crc & 0xFFFF);
    }

    private static String decodeQrText(BufferedImage image) {
        if (image == null) {
            return null;
        }

        LuminanceSource luminanceSource = new BufferedImageLuminanceSource(image);
        MultiFormatReader reader = QR_READERS.get();
        try {
            Result fastResult = reader.decode(
                    new BinaryBitmap(new GlobalHistogramBinarizer(luminanceSource)),
                    QR_FAST_DECODE_HINTS);
            if (fastResult != null && StringUtils.isNotBlank(fastResult.getText())) {
                return fastResult.getText();
            }
        } catch (NotFoundException ignored) {
            // Ignore and fall back to the heavier binarizer below.
        } finally {
            reader.reset();
        }
        try {
            Result fallbackResult = reader.decode(
                    new BinaryBitmap(new HybridBinarizer(luminanceSource)),
                    QR_DECODE_HINTS);
            return fallbackResult == null ? null : fallbackResult.getText();
        } catch (NotFoundException ignored) {
            return null;
        } finally {
            reader.reset();
        }
    }

    private static boolean looksLikeEmbeddedQrCandidate(PDImageXObject imageXObject) {
        int width = imageXObject.getWidth();
        int height = imageXObject.getHeight();
        if (width < MIN_EMBEDDED_QR_EDGE || height < MIN_EMBEDDED_QR_EDGE) {
            return false;
        }
        if (width > MAX_EMBEDDED_QR_EDGE || height > MAX_EMBEDDED_QR_EDGE) {
            return false;
        }
        double aspectRatio = width >= height ? (double) width / height : (double) height / width;
        return aspectRatio >= EMBEDDED_QR_MIN_ASPECT_RATIO && aspectRatio <= EMBEDDED_QR_MAX_ASPECT_RATIO;
    }

    private static Map<DecodeHintType, Object> createFastDecodeHints() {
        Map<DecodeHintType, Object> hints = new EnumMap<>(DecodeHintType.class);
        hints.put(DecodeHintType.POSSIBLE_FORMATS, List.of(BarcodeFormat.QR_CODE));
        return Collections.unmodifiableMap(hints);
    }

    private static Map<DecodeHintType, Object> createDecodeHints() {
        Map<DecodeHintType, Object> hints = new EnumMap<>(DecodeHintType.class);
        hints.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
        hints.put(DecodeHintType.POSSIBLE_FORMATS, List.of(BarcodeFormat.QR_CODE));
        return Collections.unmodifiableMap(hints);
    }

    private static BufferedImage cropTopLeftRegion(BufferedImage image) {
        int width = Math.min(Math.max(image.getWidth() / 3, 160), image.getWidth());
        int height = Math.min(Math.max(image.getHeight() / 3, 160), image.getHeight());
        return image.getSubimage(0, 0, width, height);
    }

    private static String normalizePayload(String rawPayload) {
        if (rawPayload == null) {
            return null;
        }
        return rawPayload.replace('\u00A0', ' ')
                .replace('\r', ' ')
                .replace('\n', ' ')
                .replace('，', ',')
                .trim();
    }

    public static boolean isOfdTextFallbackDocument(InvoiceDocument document) {
        if (document == null) {
            return false;
        }
        boolean ofdSource = document.parseMetadata.detectedSourceFormat == SourceFormat.OFD
                || SourceFormat.OFD.name().equalsIgnoreCase(StringUtils.trimToEmpty(document.parseMetadata.sourceFormat));
        if (!ofdSource) {
            return false;
        }
        return "text-fallback".equalsIgnoreCase(document.parseMetadata.ofdParseStrategy)
                || StringUtils.startsWithIgnoreCase(document.parseMetadata.extractionMode, "ofd-layout-text");
    }

    public static boolean isOfdEmbeddedXmlDocument(InvoiceDocument document) {
        return document != null
                && "embedded-xml".equalsIgnoreCase(StringUtils.trimToEmpty(document.parseMetadata.ofdParseStrategy));
    }

    public static boolean isOfdLayoutDocument(InvoiceDocument document) {
        return document != null
                && "layout".equalsIgnoreCase(StringUtils.trimToEmpty(document.parseMetadata.ofdParseStrategy));
    }

    private static boolean hasFieldSourceStrategy(InvoiceDocument document, String fieldKey, String expectedStrategy) {
        if (document == null || StringUtils.isBlank(fieldKey) || StringUtils.isBlank(expectedStrategy)) {
            return false;
        }
        return document.parseMetadata.hasFieldSourceStrategyOrAncestor(fieldKey, expectedStrategy);
    }
}

