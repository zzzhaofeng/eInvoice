package com.zhaofeng.einvoice.core.service;

import com.zhaofeng.einvoice.core.model.GenerationComplianceContext;
import com.zhaofeng.einvoice.core.model.InvoiceDocument;
import com.zhaofeng.einvoice.core.model.ValidationResult;
import com.zhaofeng.einvoice.core.model.ValidationScope;
import com.zhaofeng.einvoice.core.spec.SpecCatalog;

/**
 * 校验服务门面。
 * 对外保持简单接口，真正的规则编排和判定都放在 ValidationEngine 中。
 */
public class InvoiceValidationService {

    private final ValidationEngine validationEngine;

    public InvoiceValidationService() {
        this(new SpecCatalog());
    }

    public InvoiceValidationService(SpecCatalog specCatalog) {
        this.validationEngine = new ValidationEngine(specCatalog);
    }

    public InvoiceValidationService(ValidationEngine validationEngine) {
        this.validationEngine = validationEngine;
    }

    // 统一把校验请求转交给规则引擎。
    public ValidationResult validate(InvoiceDocument invoiceDocument, GenerationComplianceContext generationComplianceContext,
            ValidationScope scope) {
        return validationEngine.validate(invoiceDocument, generationComplianceContext, scope);
    }
}
