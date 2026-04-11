package com.zhaofeng.einvoice.core.model;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_EMPTY)
public class CompletenessReport {

    public int presentCount;
    public int missingCount;
    public int notVisibleCount;
    public int notCoveredCount;
    public List<FieldCoverage> items = new ArrayList<>();
}

