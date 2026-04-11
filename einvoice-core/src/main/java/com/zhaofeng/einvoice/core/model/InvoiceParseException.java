package com.zhaofeng.einvoice.core.model;

public class InvoiceParseException extends RuntimeException {

    public InvoiceParseException(String message) {
        super(message);
    }

    public InvoiceParseException(String message, Throwable cause) {
        super(message, cause);
    }
}

