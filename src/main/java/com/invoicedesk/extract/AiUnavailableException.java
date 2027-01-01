package com.invoicedesk.extract;

public class AiUnavailableException extends RuntimeException {
    private final boolean retryable;

    public AiUnavailableException(String message, boolean retryable) {
        super(message);
        this.retryable = retryable;
    }

    public boolean retryable() {
        return retryable;
    }
}
