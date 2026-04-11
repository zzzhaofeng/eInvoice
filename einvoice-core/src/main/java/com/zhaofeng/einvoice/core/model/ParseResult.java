package com.zhaofeng.einvoice.core.model;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_EMPTY)
public class ParseResult {

    public InvoiceDocument document = new InvoiceDocument();
    public InvoiceDocument.ParseMetadata metadata = document.parseMetadata;
    public CompletenessReport completeness = new CompletenessReport();
    public ValidationResult validation = new ValidationResult();
}

