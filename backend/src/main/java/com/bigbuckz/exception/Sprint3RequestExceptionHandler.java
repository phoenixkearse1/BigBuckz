package com.bigbuckz.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

/** Method routing can fail before Spring selects a controller for scoped advice. */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class Sprint3RequestExceptionHandler {
    private final JournalExceptionHandler errors;

    public Sprint3RequestExceptionHandler(JournalExceptionHandler errors) { this.errors = errors; }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Map<String, String>> unsupportedMethod(HttpRequestMethodNotSupportedException ex,
                                                                HttpServletRequest request) throws HttpRequestMethodNotSupportedException {
        if (!JournalExceptionHandler.isSprint3(request)) throw ex;
        return errors.unsupportedMethod(ex);
    }
}
