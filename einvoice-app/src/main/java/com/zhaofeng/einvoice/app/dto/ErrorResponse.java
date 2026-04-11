package com.zhaofeng.einvoice.app.dto;

import java.time.OffsetDateTime;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_EMPTY)
public class ErrorResponse {

    public OffsetDateTime timestamp = OffsetDateTime.now();
    public int status;
    public String error;
    public String message;
    public String path;
}

