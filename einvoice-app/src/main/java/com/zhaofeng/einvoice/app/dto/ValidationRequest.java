package com.zhaofeng.einvoice.app.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.zhaofeng.einvoice.core.model.GenerationComplianceContext;
import com.zhaofeng.einvoice.core.model.InvoiceDocument;
import com.zhaofeng.einvoice.core.model.ValidationScope;

import io.swagger.v3.oas.annotations.media.Schema;

@JsonInclude(JsonInclude.Include.NON_EMPTY)
@Schema(description = "校验请求。对已归一化的发票对象执行规则校验。")
public class ValidationRequest {

    @Schema(description = "待校验的归一化发票对象。适合内部诊断或高级校验场景。")
    public InvoiceDocument document;

    @Schema(description = "待校验的公开票面结构。推荐直接复用 /parse 响应里的 invoice 对象，并原样保留 validationToken；缺失或篡改 token 会被拒绝。")
    public PublicInvoiceView invoice;

    @Schema(description = "生成/合规上下文，按需提供。")
    public GenerationComplianceContext generationContext;

    @Schema(description = "校验范围。DOCUMENT_ONLY 仅执行文档级规则；FULL_COMPLIANCE 执行更完整的合规规则。")
    public ValidationScope scope = ValidationScope.DOCUMENT_ONLY;
}
