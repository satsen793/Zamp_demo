package com.invoicedesk.web;

import org.springframework.http.HttpStatus;

/** An error whose message is meant for the person using the app. */
public class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final boolean canAcknowledge;

    public ApiException(HttpStatus status, String message) {
        this(status, message, false);
    }

    public ApiException(HttpStatus status, String message, boolean canAcknowledge) {
        super(message);
        this.status = status;
        this.canAcknowledge = canAcknowledge;
    }

    public HttpStatus status() {
        return status;
    }

    public boolean canAcknowledge() {
        return canAcknowledge;
    }
}
