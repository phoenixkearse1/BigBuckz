package com.bigbuckz.exception;

import com.bigbuckz.controller.AccountController;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.Map;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = AccountController.class)
public class AccountExceptionHandler {

    private static final Logger logger = LoggerFactory.getLogger(AccountExceptionHandler.class);

    @ExceptionHandler(AccountOperationException.class)
    public ResponseEntity<Map<String, String>> handleAccountOperation(AccountOperationException ex) {
        return ResponseEntity.status(ex.getStatus()).body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handleUnreadableBody() {
        return ResponseEntity.badRequest().body(Map.of(
            "error", "Invalid account request. Account numbers must be positive whole numbers; monetary values must be numeric."
        ));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, String>> handleInvalidParameter() {
        return ResponseEntity.badRequest().body(Map.of("error", "Invalid account identifier or filter value."));
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Map<String, String>> handleDatabaseFailure(DataAccessException ex) {
        // Log the exception class only: driver messages may contain SQL and user data.
        logger.error("Account database operation failed ({})", ex.getClass().getSimpleName());
        return ResponseEntity.internalServerError().body(Map.of("error", "Unable to process the account request."));
    }
}
