package com.bigbuckz.exception;

import com.bigbuckz.controller.JournalController;
import com.bigbuckz.controller.LedgerController;
import com.bigbuckz.controller.JournalAttachmentController;
import com.bigbuckz.controller.AccountEmailController;
import com.bigbuckz.controller.Sprint4FinancialReportController;
import com.bigbuckz.controller.FinancialReportEmailController;
import com.bigbuckz.repository.JournalErrorRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.sql.SQLException;
import java.util.Map;
import java.util.regex.Pattern;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = {JournalController.class, LedgerController.class, JournalAttachmentController.class, AccountEmailController.class, Sprint4FinancialReportController.class, FinancialReportEmailController.class})
public class JournalExceptionHandler {
    private static final Pattern JOURNAL_CODE = Pattern.compile("\\bJRN00[1-9]\\b|\\bJRN01[0-2]\\b");
    private final ObjectProvider<JournalErrorRepository> errors;

    // Resolve lazily: unrelated MVC controller slices also discover global advice beans.
    public JournalExceptionHandler(ObjectProvider<JournalErrorRepository> errors) { this.errors = errors; }

    @ExceptionHandler(JournalOperationException.class)
    public ResponseEntity<Map<String, String>> operation(JournalOperationException ex) {
        return response(ex.getStatus(), ex.getCode());
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
        MissingServletRequestPartException.class, org.springframework.web.bind.MissingServletRequestParameterException.class,
        org.springframework.web.multipart.MultipartException.class})
    public ResponseEntity<Map<String, String>> invalidRequest(Exception ex) {
        return response(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String,String>> oversizedUpload() {
        return response(HttpStatus.PAYLOAD_TOO_LARGE,"ATTACHMENT_SIZE");
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Map<String, String>> database(DataAccessException ex) {
        // Inspect only for known codes. Never return raw SQL, constraint names or driver text.
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql) {
                var match = JOURNAL_CODE.matcher(sql.getMessage() == null ? "" : sql.getMessage());
                if (match.find()) return response(HttpStatus.BAD_REQUEST, match.group());
                if ("23505".equals(sql.getSQLState())) return response(HttpStatus.CONFLICT, "CONFLICT");
                if ("23503".equals(sql.getSQLState())) return response(HttpStatus.BAD_REQUEST, "JRN009");
                if (sql.getSQLState() != null && sql.getSQLState().startsWith("23"))
                    return response(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
            }
        }
        return response(HttpStatus.SERVICE_UNAVAILABLE, "UNAVAILABLE");
    }

    @ExceptionHandler(org.springframework.web.HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<Map<String, String>> unsupportedMedia() {
        return response(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE");
    }

    @ExceptionHandler(org.springframework.web.HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Map<String, String>> unsupportedMethod(org.springframework.web.HttpRequestMethodNotSupportedException ex) {
        var result = response(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED");
        return ResponseEntity.status(result.getStatusCode()).headers(ex.getHeaders()).body(result.getBody());
    }

    public static boolean isSprint3(jakarta.servlet.http.HttpServletRequest request) {
        String path = request.getServletPath();
        if (path == null || path.isEmpty()) path = request.getRequestURI().substring(request.getContextPath().length());
        return path.startsWith("/api/reports/financial/") || path.equals("/api/journals") || path.startsWith("/api/journals/")
            || path.matches("/api/accounts/[^/]+/(ledger|email|email-recipients)");
    }

    public void write(jakarta.servlet.http.HttpServletResponse target, HttpStatus status, String code) throws java.io.IOException {
        target.setStatus(status.value());
        target.setCharacterEncoding("UTF-8");
        target.setContentType("application/json");
        target.getWriter().write(tools.jackson.databind.json.JsonMapper.builder().build()
            .writeValueAsString(response(status, code).getBody()));
    }

    private ResponseEntity<Map<String, String>> response(HttpStatus status, String code) {
        String message = null;
        try {
            JournalErrorRepository catalog = errors.getIfAvailable();
            if (catalog != null) message = catalog.findMessage(code);
        }
        catch (DataAccessException ignored) { /* Safe fallback when the catalog is unavailable. */ }
        if (message == null || message.isBlank()) {
            message = switch (code) {
                case "CSRF_INVALID" -> "Unable to verify this request. Refresh the page and try again.";
                case "AUTHENTICATION_REQUIRED" -> "Sign in to continue.";
                case "SESSION_UNAVAILABLE" -> "Unable to validate your session. Please try again.";
                case "UNSUPPORTED_MEDIA_TYPE" -> "Use the supported content type for this request.";
                case "METHOD_NOT_ALLOWED" -> "This request method is not supported.";
                case "FORBIDDEN" -> "You do not have permission to change this journal.";
                case "SELF_APPROVAL" -> "A manager cannot approve a journal they created.";
<<<<<<< HEAD
                case "POST_CLOSING_INCOMPLETE" -> "Post-closing trial balance is unavailable because temporary accounts still have balances. Complete and approve the closing entries for the selected date.";
=======
                case "CLOSING_BALANCE_CHANGED" -> "Closing lines must clear the selected temporary accounts using current posted balances. Reject this entry for correction if its amounts or accounts need changes.";
>>>>>>> origin/feature/closing-entries
                case "JRN012" -> "Attach at least one valid source document before submitting this journal.";
                case "ATTACHMENT_TYPE" -> "Provide a valid PDF, Word, Excel, UTF-8 CSV, JPG or PNG source document.";
                case "ATTACHMENT_SIZE" -> "Source documents must be no larger than 10 MiB.";
                case "STORAGE_UNAVAILABLE" -> "Unable to access the source document. Please try again.";
                case "EMAIL_RECIPIENT" -> "Select an active user with a valid email address.";
                case "EMAIL_UNAVAILABLE" -> "Unable to confirm email delivery. Check before retrying.";
                case "NOT_FOUND" -> "Journal or journal line not found.";
                case "CONFLICT" -> "The journal changed or the requested operation is no longer allowed.";
                case "UNAVAILABLE" -> "Unable to process the journal request. Please try again.";
                default -> "Invalid journal request. Check the supplied values.";
            };
        }
        return ResponseEntity.status(status).body(Map.of("code", code, "error", message));
    }
}
