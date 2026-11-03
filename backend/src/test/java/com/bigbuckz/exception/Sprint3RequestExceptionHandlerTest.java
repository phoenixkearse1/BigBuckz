package com.bigbuckz.exception;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.HttpRequestMethodNotSupportedException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class Sprint3RequestExceptionHandlerTest {
    @ParameterizedTest
    @ValueSource(strings={"/api/journals","/api/journals/1/attachments","/api/accounts/1/ledger",
        "/api/accounts/1/email","/api/accounts/1/email-recipients"})
    void matchesOnlySprint3RoutesWithContextPath(String path) {
        var request = new MockHttpServletRequest("GET","/bigbuckz" + path);
        request.setContextPath("/bigbuckz");
        assertTrue(JournalExceptionHandler.isSprint3(request));
    }

    @ParameterizedTest
    @ValueSource(strings={"/api/accounts","/api/accounts/1","/api/admin/users","/api/auth/login",
        "/api/journals-other","/api/accounts/1/ledger/other"})
    void leavesEarlierAndUnrelatedRoutesAlone(String path) throws Exception {
        var errors = mock(JournalExceptionHandler.class);
        var handler = new Sprint3RequestExceptionHandler(errors);
        var request = new MockHttpServletRequest("PATCH",path);
        var exception = new HttpRequestMethodNotSupportedException("PATCH");
        assertFalse(JournalExceptionHandler.isSprint3(request));
        assertSame(exception,assertThrows(HttpRequestMethodNotSupportedException.class,
            () -> handler.unsupportedMethod(exception,request)));
        verifyNoInteractions(errors);
    }

    @Test void usesServletPathWhenAvailable() {
        var request = new MockHttpServletRequest();
        request.setServletPath("/api/journals/1");
        assertTrue(JournalExceptionHandler.isSprint3(request));
    }
}
