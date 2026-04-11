package com.zhaofeng.einvoice.app.support;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.TreeSet;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.apache.commons.lang3.StringUtils;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.zhaofeng.einvoice.app.dto.PublicInvoiceView;
import com.zhaofeng.einvoice.core.model.InvoiceDocument;
import com.zhaofeng.einvoice.core.model.SourceFormat;

/**
 * 公开票面响应默认不暴露 parseMetadata，但 /parse -> /validate 这条链路仍需要最小上下文闭环。
 * 这里使用受保护的 token 承载最小校验信息，并绑定公开 invoice 指纹，避免被篡改或错配。
 */
public final class PublicValidationContextCodec {

    private static final String TOKEN_PREFIX = "pvc2.";
    private static final String LEGACY_TOKEN_PREFIX = "pvc1.";
    private static final int TOKEN_IV_LENGTH = 12;
    private static final int TOKEN_AUTH_TAG_BITS = 128;
    private static final SecureRandom TOKEN_RANDOM = new SecureRandom();
    private static final List<String> QR_CODE_VISIBLE_FIELDS = List.of(
            "documentInfo.qrInfo.rawPayload",
            "documentInfo.qrInfo.version",
            "documentInfo.qrInfo.invoiceTypeCode",
            "documentInfo.qrInfo.invoiceCode",
            "documentInfo.qrInfo.invoiceNumber",
            "documentInfo.qrInfo.amountIncludingTax",
            "documentInfo.qrInfo.issueDate",
            "documentInfo.qrInfo.crc");
    private static final List<String> XML_DERIVED_VISIBLE_FIELDS = List.of(
            "documentInfo.qrInfo.version",
            "documentInfo.qrInfo.invoiceTypeCode",
            "documentInfo.qrInfo.invoiceNumber",
            "documentInfo.qrInfo.amountIncludingTax",
            "documentInfo.qrInfo.issueDate");

    private PublicValidationContextCodec() {
    }

    public static String encode(InvoiceDocument document, PublicInvoiceView invoice, ObjectMapper objectMapper,
            String secret) {
        if (document == null) {
            return null;
        }
        PublicValidationContext context = PublicValidationContext.from(document);
        PublicInvoiceView normalizedInvoice = invoice == null ? PublicInvoiceView.from(document) : invoice;
        context.invoiceFingerprint = computeInvoiceFingerprint(normalizedInvoice, objectMapper);
        try {
            byte[] payload = objectMapper.writeValueAsBytes(context);
            return TOKEN_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(encrypt(payload, secret));
        } catch (JsonProcessingException | GeneralSecurityException exception) {
            throw new IllegalStateException("无法生成公开校验 token", exception);
        }
    }

    public static void apply(String token, InvoiceDocument document, ObjectMapper objectMapper, String secret) {
        if (document == null) {
            return;
        }
        if (StringUtils.isBlank(token)) {
            throw new IllegalArgumentException("公开票面校验必须提供 validationToken");
        }
        PublicValidationContext context = decode(token, objectMapper, secret);
        String invoiceFingerprint = computeInvoiceFingerprint(PublicInvoiceView.from(document), objectMapper);
        if (!StringUtils.equals(context.invoiceFingerprint, invoiceFingerprint)) {
            throw new IllegalArgumentException("validationToken 与当前 invoice 内容不匹配，请重新调用 /parse 获取最新结果");
        }

        document.parseMetadata.fileName = context.fileName;
        document.parseMetadata.sourceFormat = context.sourceFormat;
        document.parseMetadata.detectedSourceFormat = parseSourceFormat(context.detectedSourceFormat);
        document.parseMetadata.extractionMode = context.extractionMode;
        document.parseMetadata.ofdParseStrategy = context.ofdParseStrategy;
        document.parseMetadata.matchedTemplateId = context.matchedTemplateId;
        document.parseMetadata.xmlVersion = context.xmlVersion;
        document.parseMetadata.parserVersion = StringUtils.defaultIfBlank(context.parserVersion,
                StringUtils.isNotBlank(context.xmlVersion) ? "public-validation-token" : null);
        document.documentInfo.sourceFormat = context.sourceFormat;
        document.documentInfo.qrInfo.rawPayload = context.qrRawPayload;

        rebuildQrFieldSources(document, context.qrVisibilityPath);
    }

    private static PublicValidationContext decode(String token, ObjectMapper objectMapper, String secret) {
        if (StringUtils.isBlank(token)) {
            throw new IllegalArgumentException("公开票面校验必须提供 validationToken");
        }
        if (token.startsWith(LEGACY_TOKEN_PREFIX)) {
            throw new IllegalArgumentException("validationToken 版本已过期，请重新调用 /parse 获取最新结果");
        }
        if (!token.startsWith(TOKEN_PREFIX)) {
            throw new IllegalArgumentException("公开票面中的 validationToken 无法解析");
        }
        try {
            byte[] payload = decrypt(Base64.getUrlDecoder().decode(token.substring(TOKEN_PREFIX.length())), secret);
            return objectMapper.readValue(payload, PublicValidationContext.class);
        } catch (IllegalArgumentException | IOException | GeneralSecurityException exception) {
            throw new IllegalArgumentException("公开票面中的 validationToken 无法解析", exception);
        }
    }

    private static void rebuildQrFieldSources(InvoiceDocument document, String qrVisibilityPath) {
        document.parseMetadata.fieldSources.entrySet()
                .removeIf(entry -> entry.getKey().startsWith("documentInfo.qrInfo."));
        List<String> visibleFieldKeys = switch (StringUtils.defaultString(qrVisibilityPath)) {
        case "qr-code" -> QR_CODE_VISIBLE_FIELDS;
        case "xml-derived" -> XML_DERIVED_VISIBLE_FIELDS;
        default -> List.of();
        };
        for (String fieldKey : visibleFieldKeys) {
            InvoiceDocument.FieldSource fieldSource = new InvoiceDocument.FieldSource();
            fieldSource.source = "public-validation-token";
            fieldSource.strategy = qrVisibilityPath;
            fieldSource.note = "replayed-from-public-invoice";
            document.parseMetadata.putFieldSource(fieldKey, fieldSource);
        }
    }

    private static SourceFormat parseSourceFormat(String rawValue) {
        if (StringUtils.isBlank(rawValue)) {
            return SourceFormat.AUTO;
        }
        try {
            return SourceFormat.valueOf(rawValue);
        } catch (IllegalArgumentException ignored) {
            return SourceFormat.AUTO;
        }
    }

    private static String computeInvoiceFingerprint(Object invoice, ObjectMapper objectMapper) {
        if (invoice == null) {
            return null;
        }
        JsonNode invoiceNode = invoice instanceof JsonNode jsonNode ? jsonNode : objectMapper.valueToTree(invoice);
        JsonNode canonicalNode = canonicalize(invoiceNode);
        try {
            byte[] canonicalBytes = objectMapper.writeValueAsBytes(canonicalNode);
            return sha256Hex(canonicalBytes);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("无法生成公开票面指纹", exception);
        }
    }

    private static JsonNode canonicalize(JsonNode node) {
        if (node == null || node.isNull()) {
            return JsonNodeFactory.instance.nullNode();
        }
        if (node.isObject()) {
            ObjectNode canonicalObject = JsonNodeFactory.instance.objectNode();
            TreeSet<String> fieldNames = new TreeSet<>();
            node.fieldNames().forEachRemaining(fieldNames::add);
            for (String fieldName : fieldNames) {
                if ("validationToken".equals(fieldName)) {
                    continue;
                }
                canonicalObject.set(fieldName, canonicalize(node.get(fieldName)));
            }
            return canonicalObject;
        }
        if (node.isArray()) {
            ArrayNode canonicalArray = JsonNodeFactory.instance.arrayNode();
            for (JsonNode child : node) {
                canonicalArray.add(canonicalize(child));
            }
            return canonicalArray;
        }
        return node.deepCopy();
    }

    private static byte[] encrypt(byte[] payload, String secret) throws GeneralSecurityException {
        byte[] iv = new byte[TOKEN_IV_LENGTH];
        TOKEN_RANDOM.nextBytes(iv);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(secret), new GCMParameterSpec(TOKEN_AUTH_TAG_BITS, iv));
        byte[] cipherText = cipher.doFinal(payload);

        return ByteBuffer.allocate(iv.length + cipherText.length)
                .put(iv)
                .put(cipherText)
                .array();
    }

    private static byte[] decrypt(byte[] encryptedPayload, String secret) throws GeneralSecurityException {
        if (encryptedPayload == null || encryptedPayload.length <= TOKEN_IV_LENGTH) {
            throw new GeneralSecurityException("validation token payload is too short");
        }

        ByteBuffer buffer = ByteBuffer.wrap(encryptedPayload);
        byte[] iv = new byte[TOKEN_IV_LENGTH];
        buffer.get(iv);
        byte[] cipherText = new byte[buffer.remaining()];
        buffer.get(cipherText);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, deriveKey(secret), new GCMParameterSpec(TOKEN_AUTH_TAG_BITS, iv));
        return cipher.doFinal(cipherText);
    }

    private static SecretKeySpec deriveKey(String secret) throws GeneralSecurityException {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] keyBytes = digest
                .digest(StringUtils.defaultIfBlank(secret, "dev-only-change-me").getBytes(StandardCharsets.UTF_8));
        return new SecretKeySpec(keyBytes, "AES");
    }

    private static String sha256Hex(byte[] payload) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(payload);
            StringBuilder builder = new StringBuilder(hash.length * 2);
            for (byte value : hash) {
                builder.append(String.format(java.util.Locale.ROOT, "%02x", value));
            }
            return builder.toString();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("无法生成公开票面指纹摘要", exception);
        }
    }

    public static final class PublicValidationContext {
        public int version = 2;
        public String fileName;
        public String sourceFormat;
        public String detectedSourceFormat;
        public String extractionMode;
        public String ofdParseStrategy;
        public String matchedTemplateId;
        public String xmlVersion;
        public String parserVersion;
        public String qrVisibilityPath;
        public String qrRawPayload;
        public String invoiceFingerprint;

        private static PublicValidationContext from(InvoiceDocument document) {
            PublicValidationContext context = new PublicValidationContext();
            context.fileName = document.parseMetadata.fileName;
            context.sourceFormat = resolveSourceFormat(document);
            context.detectedSourceFormat = document.parseMetadata.detectedSourceFormat == null
                    ? null
                    : document.parseMetadata.detectedSourceFormat.name();
            context.extractionMode = document.parseMetadata.extractionMode;
            context.ofdParseStrategy = document.parseMetadata.ofdParseStrategy;
            context.matchedTemplateId = document.parseMetadata.matchedTemplateId;
            context.xmlVersion = document.parseMetadata.xmlVersion;
            context.parserVersion = document.parseMetadata.parserVersion;
            context.qrVisibilityPath = resolveQrVisibilityPath(document);
            context.qrRawPayload = document.documentInfo.qrInfo.rawPayload;
            return context;
        }

        private static String resolveSourceFormat(InvoiceDocument document) {
            if (document.parseMetadata.detectedSourceFormat != null
                    && document.parseMetadata.detectedSourceFormat != SourceFormat.AUTO) {
                return document.parseMetadata.detectedSourceFormat.name();
            }
            if (StringUtils.isNotBlank(document.parseMetadata.sourceFormat)) {
                return document.parseMetadata.sourceFormat;
            }
            return document.documentInfo.sourceFormat;
        }

        private static String resolveQrVisibilityPath(InvoiceDocument document) {
            if ("text-fallback".equalsIgnoreCase(document.parseMetadata.ofdParseStrategy)
                    || StringUtils.startsWithIgnoreCase(document.parseMetadata.extractionMode, "ofd-layout-text")) {
                return "not-visible";
            }
            String sourceFormat = resolveSourceFormat(document);
            if (SourceFormat.XML.name().equalsIgnoreCase(sourceFormat)) {
                return "xml-derived";
            }
            if (SourceFormat.OFD.name().equalsIgnoreCase(sourceFormat)
                    && "embedded-xml".equalsIgnoreCase(document.parseMetadata.ofdParseStrategy)) {
                return "xml-derived";
            }
            if (SourceFormat.OFD.name().equalsIgnoreCase(sourceFormat)
                    && "layout".equalsIgnoreCase(document.parseMetadata.ofdParseStrategy)) {
                return "qr-code";
            }
            if (SourceFormat.PDF.name().equalsIgnoreCase(sourceFormat)) {
                return "qr-code";
            }
            return "not-visible";
        }
    }
}
