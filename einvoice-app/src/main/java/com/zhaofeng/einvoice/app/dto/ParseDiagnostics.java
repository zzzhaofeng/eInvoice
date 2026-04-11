package com.zhaofeng.einvoice.app.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.zhaofeng.einvoice.core.model.CompletenessReport;
import com.zhaofeng.einvoice.core.model.InvoiceDocument;
import com.zhaofeng.einvoice.core.model.ParseResult;
import com.zhaofeng.einvoice.core.model.ValidationResult;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 诊断模式下的附加输出。
 * 这一层保留给调试页、回归测试和内部排障使用，不作为默认公网输出。
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
@Schema(description = "解析诊断数据，仅在 includeDiagnostics=true 时返回。")
public class ParseDiagnostics {

    @Schema(description = "内部完整 InvoiceDocument。")
    public InvoiceDocument document;

    @Schema(description = "解析元数据，包含 extractionMode、layoutProfileId、fieldSources、degradedReasons 等。")
    public InvoiceDocument.ParseMetadata metadata;

    @Schema(description = "完整性分析结果。")
    public CompletenessReport completeness;

    @Schema(description = "校验执行结果。")
    public ValidationResult validation;

    public static ParseDiagnostics from(ParseResult result) {
        ParseDiagnostics diagnostics = new ParseDiagnostics();
        diagnostics.document = result.document;
        diagnostics.metadata = result.metadata;
        diagnostics.completeness = result.completeness;
        diagnostics.validation = result.validation;
        return diagnostics;
    }
}
