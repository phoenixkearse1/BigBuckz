package com.bigbuckz.exception;

import org.springframework.http.HttpStatus;

public class AuthenticationFailureException extends RuntimeException {

    private final HttpStatus status;

    public AuthenticationFailureException(
        HttpStatus status,
        String message
    ) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
