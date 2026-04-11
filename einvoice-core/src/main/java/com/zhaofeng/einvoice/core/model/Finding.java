package com.zhaofeng.einvoice.core.model;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_EMPTY)
public class Finding {

    public String severity;
    public String ruleId;
    public String fieldKey;
    public String message;
    public String source;
}

