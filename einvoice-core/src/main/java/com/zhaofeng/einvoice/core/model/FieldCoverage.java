package com.zhaofeng.einvoice.core.model;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_EMPTY)
public class FieldCoverage {

    public String fieldKey;
    public String status;
    public String reason;
    public String source;
}

