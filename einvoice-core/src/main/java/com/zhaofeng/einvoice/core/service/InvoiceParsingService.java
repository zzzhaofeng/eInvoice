package com.zhaofeng.einvoice.core.service;

import com.zhaofeng.einvoice.core.model.InvoiceDocument;
import com.zhaofeng.einvoice.core.model.InvoiceParseException;
import com.zhaofeng.einvoice.core.model.ParseRequestContext;
import com.zhaofeng.einvoice.core.model.ParseResult;
import com.zhaofeng.einvoice.core.model.SourceFormat;
import com.zhaofeng.einvoice.core.parser.InvoiceTypeDetector;
import com.zhaofeng.einvoice.core.parser.OfdInvoiceParser;
import com.zhaofeng.einvoice.core.parser.PdfInvoiceParser;
import com.zhaofeng.einvoice.core.parser.SourceDetector;
import com.zhaofeng.einvoice.core.parser.XmlInvoiceParser;
import com.zhaofeng.einvoice.core.spec.SpecCatalog;

/**
 * 解析总入口。
 * 负责把“来源识别 -> 分格式解析 -> 完整性分析 -> 校验”串成一条统一主链。
 */
public class InvoiceParsingService {

    private final SpecCatalog specCatalog;
    private final SourceDetector sourceDetector;
    private final XmlInvoiceParser xmlInvoiceParser;
    private final OfdInvoiceParser ofdInvoiceParser;
    private final PdfInvoiceParser pdfInvoiceParser;
    private final CompletenessAnalyzer completenessAnalyzer;
    private final InvoiceValidationService invoiceValidationService;

    public InvoiceParsingService() {
        this(new SpecCatalog());
    }

    public InvoiceParsingService(SpecCatalog specCatalog) {
        this(specCatalog, new CompletenessAnalyzer(specCatalog), new InvoiceValidationService(new ValidationEngine(specCatalog)));
    }

    public InvoiceParsingService(SpecCatalog specCatalog, CompletenessAnalyzer completenessAnalyzer,
            InvoiceValidationService invoiceValidationService) {
        this.specCatalog = specCatalog;
        this.completenessAnalyzer = completenessAnalyzer;
        this.invoiceValidationService = invoiceValidationService;
        this.sourceDetector = new SourceDetector();
        InvoiceTypeDetector invoiceTypeDetector = new InvoiceTypeDetector(specCatalog);
        this.xmlInvoiceParser = new XmlInvoiceParser(specCatalog, invoiceTypeDetector);
        this.pdfInvoiceParser = new PdfInvoiceParser(specCatalog, invoiceTypeDetector);
        this.ofdInvoiceParser = new OfdInvoiceParser(xmlInvoiceParser, pdfInvoiceParser);
    }

    // 先识别真实来源格式，再进入对应解析器，最后统一补完整性和校验视图。
    public ParseResult parse(byte[] payload, ParseRequestContext requestContext) {
        ParseRequestContext context = requestContext == null ? new ParseRequestContext() : requestContext;
        SourceFormat detectedSourceFormat = sourceDetector.detect(payload, context.fileName);
        SourceFormat effectiveSourceFormat = resolveEffectiveSourceFormat(context.requestedSourceFormat, detectedSourceFormat);

        if (effectiveSourceFormat != detectedSourceFormat) {
            throw new InvoiceParseException("请求的来源格式与识别出的文件格式不一致");
        }

        InvoiceDocument document = switch (effectiveSourceFormat) {
        case XML -> xmlInvoiceParser.parse(payload, context.fileName, SourceFormat.XML);
        case OFD -> ofdInvoiceParser.parse(payload, context.fileName);
        case PDF -> pdfInvoiceParser.parse(payload, context.fileName, context.templateId);
        case AUTO -> throw new InvoiceParseException("AUTO 不能作为最终生效的来源格式");
        };

        document.parseMetadata.requestedSourceFormat = context.requestedSourceFormat == null ? SourceFormat.AUTO
                : context.requestedSourceFormat;
        document.parseMetadata.detectedSourceFormat = detectedSourceFormat;
        document.parseMetadata.sourceFormat = effectiveSourceFormat.name();
        document.parseMetadata.templateId = context.templateId;
        document.parseMetadata.requestedTemplateId = context.templateId;

        ParseResult result = new ParseResult();
        result.document = document;
        result.metadata = document.parseMetadata;
        if (context.includeCompleteness) {
            result.completeness = completenessAnalyzer.analyze(document);
        } else {
            result.completeness = null;
        }
        if (context.includeValidation) {
            result.validation = invoiceValidationService.validate(document, null,
                    com.zhaofeng.einvoice.core.model.ValidationScope.DOCUMENT_ONLY);
        } else {
            result.validation = null;
        }
        return result;
    }

    public SpecCatalog getSpecCatalog() {
        return specCatalog;
    }

    private SourceFormat resolveEffectiveSourceFormat(SourceFormat requestedSourceFormat, SourceFormat detectedSourceFormat) {
        // 调用方未强制指定格式时，以自动识别结果为准。
        if (requestedSourceFormat == null || requestedSourceFormat == SourceFormat.AUTO) {
            return detectedSourceFormat;
        }
        return requestedSourceFormat;
    }
}
