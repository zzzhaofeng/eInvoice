package com.zhaofeng.einvoice.app.dto;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.zhaofeng.einvoice.core.model.Finding;
import com.zhaofeng.einvoice.core.model.ValidationScope;

import io.swagger.v3.oas.annotations.media.Schema;

@JsonInclude(JsonInclude.Include.NON_EMPTY)
@Schema(description = "校验响应。")
public class ValidationResponse {

    @Schema(description = "是否通过。")
    public boolean passed;

    @Schema(description = "实际执行的校验范围。")
    public ValidationScope scope;

    @Schema(description = "已执行规则数量。")
    public int executedRuleCount;

    @Schema(description = "跳过规则数量。")
    public int skippedRuleCount;

    @Schema(description = "校验发现列表。")
    public List<Finding> findings = new ArrayList<>();
}
