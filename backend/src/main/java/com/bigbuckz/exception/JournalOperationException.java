package com.bigbuckz.exception;

import org.springframework.http.HttpStatus;

/** Carries a safe message key; SQL and driver messages never become API responses. */
public class JournalOperationException extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    public JournalOperationException(HttpStatus status, String code) {
        super(code);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() { return status; }
    public String getCode() { return code; }
}
