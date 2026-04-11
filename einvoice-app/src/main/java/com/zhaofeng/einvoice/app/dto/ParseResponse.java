package com.zhaofeng.einvoice.app.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 对外解析响应。
 * 默认只返回面向业务调用方的票面结构化 JSON；
 * 只有显式打开诊断模式时，才附带内部解析诊断信息。
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
@Schema(description = "解析响应。默认返回统一票面结构；仅在 includeDiagnostics=true 时附带 diagnostics。")
public class ParseResponse {

    @Schema(description = "统一票面公开结构。字段采用 NON_EMPTY 语义，未提取到或当前票种不适用时不会返回。")
    public PublicInvoiceView invoice;

    @Schema(description = "诊断数据，仅用于调试与排障，默认不返回。")
    public ParseDiagnostics diagnostics;
}
