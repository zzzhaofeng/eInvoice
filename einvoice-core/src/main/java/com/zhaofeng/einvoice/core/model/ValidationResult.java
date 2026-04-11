package com.zhaofeng.einvoice.core.model;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_EMPTY)
public class ValidationResult {

    public ValidationScope scope = ValidationScope.DOCUMENT_ONLY;
    public boolean passed = true;
    public int executedRuleCount;
    public int skippedRuleCount;
    public List<Finding> findings = new ArrayList<>();
}

