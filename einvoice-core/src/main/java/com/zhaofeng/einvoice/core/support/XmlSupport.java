package com.zhaofeng.einvoice.core.support;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathFactory;

import org.apache.commons.lang3.StringUtils;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import com.zhaofeng.einvoice.core.model.InvoiceParseException;

/**
 * XML 解析辅助工具。
 * 统一提供安全解析、XPath 查询、按 local-name 遍历，以及稳定的 raw 结构映射。
 */
public final class XmlSupport {

    // 解析 XML 时复用线程内对象，避免高频请求反复创建 Builder 和 XPath。
    private static final ThreadLocal<DocumentBuilder> DOCUMENT_BUILDERS = ThreadLocal.withInitial(
            XmlSupport::createSecureDocumentBuilder);
    private static final ThreadLocal<XPath> XPATHS = ThreadLocal.withInitial(
            () -> XPathFactory.newInstance().newXPath());

    private XmlSupport() {
    }

    public static Document parse(byte[] bytes) {
        try {
            return documentBuilder().parse(new ByteArrayInputStream(bytes));
        } catch (Exception ex) {
            throw new InvoiceParseException("解析 XML 内容失败", ex);
        }
    }

    public static String findFirstString(Document document, List<String> paths) {
        for (String path : paths) {
            String value = evaluateString(document, path);
            if (StringUtils.isNotBlank(value)) {
                return value.trim();
            }
        }
        return null;
    }

    public static Element findFirstElement(Document document, List<String> paths) {
        for (String path : paths) {
            Element element = evaluateElement(document, path);
            if (element != null) {
                return element;
            }
        }
        return null;
    }

    public static Element findFirstElementByLocalName(Document document, String localName) {
        return findFirstElementByLocalName(document == null ? null : document.getDocumentElement(), localName);
    }

    public static Element findFirstElementByLocalName(Element root, String localName) {
        if (root == null) {
            return null;
        }
        if (localName.equals(getLocalName(root))) {
            return root;
        }
        for (Element child : childElements(root)) {
            Element match = findFirstElementByLocalName(child, localName);
            if (match != null) {
                return match;
            }
        }
        return null;
    }

    public static List<Element> findDescendantsByLocalName(Element root, String localName) {
        List<Element> result = new ArrayList<>();
        collectDescendantsByLocalName(root, localName, result);
        return result;
    }

    public static String childText(Element parent, String... aliases) {
        if (parent == null || aliases == null || aliases.length == 0) {
            return null;
        }
        List<Element> children = childElements(parent);
        for (String alias : aliases) {
            for (Element child : children) {
                if (alias.equals(getLocalName(child))) {
                    String value = child.getTextContent();
                    if (StringUtils.isNotBlank(value)) {
                        return value.trim();
                    }
                }
            }
        }
        return null;
    }

    public static List<Element> childElements(Element parent) {
        List<Element> result = new ArrayList<>();
        if (parent == null) {
            return result;
        }
        NodeList children = parent.getChildNodes();
        for (int index = 0; index < children.getLength(); index++) {
            Node child = children.item(index);
            if (child instanceof Element element) {
                result.add(element);
            }
        }
        return result;
    }

    public static Map<String, Object> toStructuredMap(Element element) {
        Object value = toStructuredValue(element);
        if (value instanceof Map<?, ?> mapValue) {
            @SuppressWarnings("unchecked")
            Map<String, Object> result = (Map<String, Object>) mapValue;
            return result;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put(getLocalName(element), value);
        return result;
    }

    public static String documentText(Document document) {
        return document == null || document.getDocumentElement() == null ? "" : document.getDocumentElement().getTextContent();
    }

    private static void collectDescendantsByLocalName(Element root, String localName, List<Element> result) {
        if (root == null) {
            return;
        }
        if (localName.equals(getLocalName(root))) {
            result.add(root);
        }
        for (Element child : childElements(root)) {
            collectDescendantsByLocalName(child, localName, result);
        }
    }

    private static Object toStructuredValue(Element element) {
        List<Element> children = childElements(element);
        if (children.isEmpty()) {
            return element.getTextContent() == null ? "" : element.getTextContent().trim();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        for (Element child : children) {
            String key = getLocalName(child);
            Object value = toStructuredValue(child);
            if (!result.containsKey(key)) {
                result.put(key, value);
            } else if (result.get(key) instanceof List<?> existingList) {
                @SuppressWarnings("unchecked")
                List<Object> values = (List<Object>) existingList;
                values.add(value);
            } else {
                List<Object> values = new ArrayList<>();
                values.add(result.get(key));
                values.add(value);
                result.put(key, values);
            }
        }
        return result;
    }

    private static String evaluateString(Document document, String path) {
        try {
            return xpath().evaluate(path, document);
        } catch (Exception ex) {
            throw new InvoiceParseException("执行 XPath 失败: " + path, ex);
        }
    }

    private static Element evaluateElement(Document document, String path) {
        try {
            Node node = (Node) xpath().evaluate(path, document, XPathConstants.NODE);
            return node instanceof Element element ? element : null;
        } catch (Exception ex) {
            throw new InvoiceParseException("执行 XPath 节点查询失败: " + path, ex);
        }
    }

    private static DocumentBuilder documentBuilder() {
        try {
            DocumentBuilder builder = DOCUMENT_BUILDERS.get();
            builder.reset();
            return builder;
        } catch (UnsupportedOperationException ex) {
            DOCUMENT_BUILDERS.remove();
            return DOCUMENT_BUILDERS.get();
        }
    }

    private static XPath xpath() {
        XPath xpath = XPATHS.get();
        xpath.reset();
        return xpath;
    }

    private static DocumentBuilder createSecureDocumentBuilder() {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            return factory.newDocumentBuilder();
        } catch (Exception ex) {
            throw new IllegalStateException("创建 XML 解析器失败", ex);
        }
    }

    private static String getLocalName(Node node) {
        return node.getLocalName() != null ? node.getLocalName() : node.getNodeName().replaceFirst("^.*:", "");
    }
}
