package com.zhaofeng.einvoice.app.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.zhaofeng.einvoice.core.service.CompletenessAnalyzer;
import com.zhaofeng.einvoice.core.service.InvoiceParsingService;
import com.zhaofeng.einvoice.core.service.InvoiceValidationService;
import com.zhaofeng.einvoice.core.service.ValidationEngine;
import com.zhaofeng.einvoice.core.spec.SpecCatalog;

@Configuration
public class CoreServiceConfiguration {

    @Bean
    public SpecCatalog specCatalog() {
        return new SpecCatalog();
    }

    @Bean
    public CompletenessAnalyzer completenessAnalyzer(SpecCatalog specCatalog) {
        return new CompletenessAnalyzer(specCatalog);
    }

    @Bean
    public ValidationEngine validationEngine(SpecCatalog specCatalog) {
        return new ValidationEngine(specCatalog);
    }

    @Bean
    public InvoiceValidationService invoiceValidationService(ValidationEngine validationEngine) {
        return new InvoiceValidationService(validationEngine);
    }

    @Bean
    public InvoiceParsingService invoiceParsingService(SpecCatalog specCatalog, CompletenessAnalyzer completenessAnalyzer,
            InvoiceValidationService invoiceValidationService) {
        return new InvoiceParsingService(specCatalog, completenessAnalyzer, invoiceValidationService);
    }
}

