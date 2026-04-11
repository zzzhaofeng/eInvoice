package com.zhaofeng.einvoice.app.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.zhaofeng.einvoice.app.dto.ParseDiagnostics;
import com.zhaofeng.einvoice.app.dto.ParseResponse;
import com.zhaofeng.einvoice.app.dto.PublicInvoiceView;
import com.zhaofeng.einvoice.app.dto.ValidationRequest;
import com.zhaofeng.einvoice.app.dto.ValidationResponse;
import com.zhaofeng.einvoice.app.support.PublicValidationContextCodec;
import com.zhaofeng.einvoice.core.model.InvoiceDocument;
import com.zhaofeng.einvoice.core.model.ParseRequestContext;
import com.zhaofeng.einvoice.core.model.ParseResult;
import com.zhaofeng.einvoice.core.model.SourceFormat;
import com.zhaofeng.einvoice.core.model.ValidationResult;
import com.zhaofeng.einvoice.core.model.ValidationScope;
import com.zhaofeng.einvoice.core.service.InvoiceParsingService;
import com.zhaofeng.einvoice.core.service.InvoiceValidationService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * 对外 REST 入口。
 * 控制器只负责接收请求、组装上下文并调用核心服务，不在这里混入解析规则。
 */
@RestController
@RequestMapping("/api/v1/einvoices")
@Tag(name = "电子发票解析", description = "统一受理 PDF / OFD / XML 发票解析与校验。")
public class EinvoiceController {

    private final InvoiceParsingService invoiceParsingService;
    private final InvoiceValidationService invoiceValidationService;
    private final ObjectMapper objectMapper;
    private final String validationTokenSecret;

    public EinvoiceController(InvoiceParsingService invoiceParsingService,
            InvoiceValidationService invoiceValidationService,
            ObjectMapper objectMapper,
            @Value("${einvoice.public-validation.token-secret:dev-only-change-me}") String validationTokenSecret) {
        this.invoiceParsingService = invoiceParsingService;
        this.invoiceValidationService = invoiceValidationService;
        this.objectMapper = objectMapper;
        this.validationTokenSecret = validationTokenSecret;
    }

    @Operation(
            summary = "解析电子发票文件",
            description = "默认返回统一票面 JSON。只有 includeDiagnostics=true 时，才附带 diagnostics 诊断数据。")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "解析成功"),
            @ApiResponse(responseCode = "400", description = "请求参数错误"),
            @ApiResponse(responseCode = "500", description = "解析过程中发生异常")
    })
    @PostMapping(path = "/parse", consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ParseResponse parse(
            @Parameter(description = "待解析的发票文件，支持 PDF / OFD / XML。", required = true,
                    content = @Content(mediaType = MediaType.APPLICATION_OCTET_STREAM_VALUE,
                            schema = @Schema(type = "string", format = "binary")))
            @RequestParam("file") MultipartFile file,
            @Parameter(description = "来源格式。默认 AUTO，可选 AUTO / PDF / OFD / XML。", in = ParameterIn.QUERY)
            @RequestParam(name = "sourceFormat", defaultValue = "AUTO") SourceFormat sourceFormat,
            @Parameter(description = "显式模板 ID，默认 AUTO。仅在需要覆盖自动识别时传入。", in = ParameterIn.QUERY)
            @RequestParam(name = "templateId", defaultValue = "AUTO") String templateId,
            @Parameter(description = "是否附带 diagnostics 诊断数据，默认 false。", in = ParameterIn.QUERY)
            @RequestParam(name = "includeDiagnostics", defaultValue = "false") boolean includeDiagnostics)
            throws Exception {
        ParseRequestContext requestContext = new ParseRequestContext();
        requestContext.fileName = file.getOriginalFilename();
        requestContext.requestedSourceFormat = sourceFormat;
        requestContext.templateId = templateId;
        requestContext.includeCompleteness = includeDiagnostics;
        requestContext.includeValidation = includeDiagnostics;

        ParseResult result = invoiceParsingService.parse(file.getBytes(), requestContext);
        ParseResponse response = new ParseResponse();
        response.invoice = PublicInvoiceView.from(result.document);
        response.invoice.validationToken = PublicValidationContextCodec.encode(
                result.document,
                response.invoice,
                objectMapper,
                validationTokenSecret);
        if (includeDiagnostics) {
            response.diagnostics = ParseDiagnostics.from(result);
        }
        return response;
    }

    @Operation(
            summary = "校验归一化发票对象",
            description = "对归一化发票对象执行规则校验。推荐直接传入 /parse 响应里的 invoice 票面结构，也支持内部 InvoiceDocument。")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "校验成功"),
            @ApiResponse(responseCode = "400", description = "请求体不合法")
    })
    @PostMapping(path = "/validate", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ValidationResponse validate(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    description = "校验请求。推荐直接传入 /parse 响应里的 invoice 对象；如需高级校验，也可传内部 document。")
            @RequestBody ValidationRequest request) {
        ValidationScope scope = request.scope == null ? ValidationScope.DOCUMENT_ONLY : request.scope;
        InvoiceDocument document = resolveValidationDocument(request);
        ValidationResult result = invoiceValidationService.validate(document, request.generationContext, scope);

        ValidationResponse response = new ValidationResponse();
        response.passed = result.passed;
        response.scope = result.scope;
        response.executedRuleCount = result.executedRuleCount;
        response.skippedRuleCount = result.skippedRuleCount;
        response.findings = result.findings;
        return response;
    }

    private InvoiceDocument resolveValidationDocument(ValidationRequest request) {
        if (request != null && request.document != null) {
            return request.document;
        }
        if (request != null && request.invoice != null) {
            // 公开票面路径通过 validationToken 恢复最小校验上下文，避免退化为 AUTO 规则集。
            JsonNode invoiceNode = objectMapper.valueToTree(request.invoice);
            if (invoiceNode instanceof ObjectNode objectNode) {
                objectNode.remove("validationToken");
            }
            InvoiceDocument document = objectMapper.convertValue(invoiceNode, InvoiceDocument.class);
            PublicValidationContextCodec.apply(
                    request.invoice.validationToken,
                    document,
                    objectMapper,
                    validationTokenSecret);
            return document;
        }
        throw new IllegalArgumentException("校验请求必须提供 document 或 invoice");
    }
}
