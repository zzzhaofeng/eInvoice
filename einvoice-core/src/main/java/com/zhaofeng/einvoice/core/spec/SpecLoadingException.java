package com.zhaofeng.einvoice.core.spec;

public class SpecLoadingException extends RuntimeException {

    public SpecLoadingException(String message) {
        super(message);
    }

    public SpecLoadingException(String message, Throwable cause) {
        super(message, cause);
    }
}

