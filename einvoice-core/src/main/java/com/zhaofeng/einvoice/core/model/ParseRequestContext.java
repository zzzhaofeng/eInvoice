package com.zhaofeng.einvoice.core.model;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_EMPTY)
public class ParseRequestContext {

    public String fileName;
    public SourceFormat requestedSourceFormat = SourceFormat.AUTO;
    public String templateId = "AUTO";
    // 默认只做解析主链；完整性分析需要显式开启，避免普通 parse 请求承担额外 CPU 开销。
    public boolean includeCompleteness = false;
    // 规则校验同样按需启用，只有诊断或测试场景才显式开启。
    public boolean includeValidation = false;
}

