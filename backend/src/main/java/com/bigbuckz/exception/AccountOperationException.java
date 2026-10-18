package com.bigbuckz.exception;

import org.springframework.http.HttpStatus;

/** An account failure with a client-safe message and an explicit HTTP status. */
public class AccountOperationException extends RuntimeException {

    private final HttpStatus status;

    public AccountOperationException(HttpStatus status, String message) {
        this(status, message, null);
    }

    public AccountOperationException(HttpStatus status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
