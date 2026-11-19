package com.bigbuckz.exception;

import com.bigbuckz.repository.JournalErrorRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JournalExceptionHandlerTest {
    private final JournalErrorRepository catalog = mock(JournalErrorRepository.class);
    @SuppressWarnings("unchecked")
    private final ObjectProvider<JournalErrorRepository> provider = mock(ObjectProvider.class);
    private final JournalExceptionHandler handler = new JournalExceptionHandler(provider);

    JournalExceptionHandlerTest() { when(provider.getIfAvailable()).thenReturn(catalog); }

    @Test void usesCatalogTextAndPreservesStatusAndCode() {
        when(catalog.findMessage("SELF_APPROVAL")).thenReturn("Catalog: choose another manager.");
        var result = handler.operation(new JournalOperationException(HttpStatus.FORBIDDEN, "SELF_APPROVAL"));
        assertEquals(HttpStatus.FORBIDDEN, result.getStatusCode());
        assertEquals("SELF_APPROVAL", result.getBody().get("code"));
        assertEquals("Catalog: choose another manager.", result.getBody().get("error"));
    }

    @ParameterizedTest @NullAndEmptySource @ValueSource(strings = {" ", "\t\n"})
    void missingOrBlankCatalogTextUsesFallback(String message) {
        when(catalog.findMessage("SELF_APPROVAL")).thenReturn(message);
        var result = handler.operation(new JournalOperationException(HttpStatus.FORBIDDEN, "SELF_APPROVAL"));
        assertEquals("A manager cannot approve a journal they created.", result.getBody().get("error"));
    }

    @Test void unavailableCatalogDoesNotExposeConnectionDetails() {
        when(catalog.findMessage("UNAVAILABLE")).thenThrow(
            new DataAccessResourceFailureException("jdbc:postgresql://private-host/password=secret"));
        var result = handler.database(new DataAccessResourceFailureException("SQL SELECT sensitive_table"));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, result.getStatusCode());
        assertEquals("UNAVAILABLE", result.getBody().get("code"));
        assertEquals("Unable to process the journal request. Please try again.", result.getBody().get("error"));
    }

    @Test void absentCatalogBeanUsesFallback() {
        when(provider.getIfAvailable()).thenReturn(null);
        assertEquals("Journal or journal line not found.", handler.operation(
            new JournalOperationException(HttpStatus.NOT_FOUND, "NOT_FOUND")).getBody().get("error"));
    }

    @Test void databaseJournalCodeResolvesCatalogWithoutExposingSql() {
        when(catalog.findMessage("JRN002")).thenReturn("Debits and credits must balance.");
        var result = handler.database(new DataIntegrityViolationException("private SQL", new SQLException(
            "JRN002: internal trigger details and private SQL", "P0001")));
        assertEquals(HttpStatus.BAD_REQUEST, result.getStatusCode());
        assertEquals("JRN002", result.getBody().get("code"));
        assertEquals("Debits and credits must balance.", result.getBody().get("error"));
    }

    @Test void missingSourceDocumentSqlErrorReturnsFriendlyCode() {
        when(catalog.findMessage("JRN012")).thenReturn("Attach a source document before submitting.");
        var result=handler.database(new DataIntegrityViolationException("internal SQL",
            new SQLException("JRN012: Trigger validation", "P0001")));
        assertEquals(HttpStatus.BAD_REQUEST,result.getStatusCode());
        assertEquals("JRN012",result.getBody().get("code"));
        assertEquals("Attach a source document before submitting.",result.getBody().get("error"));
    }

    @ParameterizedTest @ValueSource(strings = {"23505", "23503", "23514", "08006"})
    void mapsSqlStatesToSafeResponses(String state) {
        var result = handler.database(new DataIntegrityViolationException("secret SQL", new SQLException("secret constraint", state)));
        String code = switch (state) {
            case "23505" -> "CONFLICT";
            case "23503" -> "JRN009";
            case "23514" -> "INVALID_REQUEST";
            default -> "UNAVAILABLE";
        };
        assertEquals(code, result.getBody().get("code"));
        assertFalse(result.getBody().get("error").contains("secret"));
        assertEquals(state.equals("23505") ? HttpStatus.CONFLICT : state.equals("08006")
            ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.BAD_REQUEST, result.getStatusCode());
    }
}
