package com.bigbuckz.controller;

import com.bigbuckz.config.SecurityConfig;
import com.bigbuckz.dto.AccountRequest;
import com.bigbuckz.exception.AccountOperationException;
import com.bigbuckz.model.User;
import com.bigbuckz.model.Role;
import com.bigbuckz.repository.UserRepository;
import com.bigbuckz.security.SessionAuthenticationFilter;
import com.bigbuckz.service.AccountService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AccountController.class)
@Import({SecurityConfig.class, SessionAuthenticationFilter.class})
class AccountControllerSecurityTest {
    @Autowired MockMvc mvc;
    @MockitoBean AccountService service;
    @MockitoBean UserRepository users;

    private static final List<String> READS = List.of("/api/accounts", "/api/accounts/1",
        "/api/accounts/categories", "/api/accounts/subcategories", "/api/accounts/1/events");
    private static final List<String> WRITES = List.of("POST /api/accounts", "PUT /api/accounts/1",
        "PUT /api/accounts/1/deactivate", "PUT /api/accounts/1/reactivate");

    static Stream<Object[]> roleReads() {
        return Stream.of("ADMIN", "MANAGER", "ACCOUNTANT")
            .flatMap(role -> READS.stream().map(path -> new Object[]{role, path}));
    }

    static Stream<Object[]> roleWrites() {
        return Stream.of("ADMIN", "MANAGER", "ACCOUNTANT")
            .flatMap(role -> WRITES.stream().map(route -> new Object[]{role, route}));
    }

    static Stream<String> allRoutes() {
        return Stream.concat(READS.stream().map(path -> "GET " + path), WRITES.stream());
    }

    private MockHttpSession session(String role) {
        User user = new User();
        user.setId(7L);
        user.setUsername("tester");
        user.setAccountStatus("ACTIVE");
        user.setRole(new Role(role));
        when(users.findByUsername("tester")).thenReturn(Optional.of(user));
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("username", "tester");
        session.setAttribute("role", role);
        return session;
    }

    private MockHttpServletRequestBuilder route(String route) {
        String[] parts = route.split(" ", 2);
        return request(HttpMethod.valueOf(parts[0]), parts[1]).with(csrf())
            .contentType("application/json").content("{\"accountNumber\":1000000000}");
    }

    @ParameterizedTest
    @MethodSource("roleReads")
    void supportedRolesCanReadEveryAccountRoute(String role, String path) throws Exception {
        mvc.perform(get(path).session(session(role))).andExpect(status().isOk());
    }

    @ParameterizedTest
    @MethodSource("roleWrites")
    void onlyAdministratorCanMutateAccounts(String role, String route) throws Exception {
        mvc.perform(route(route).session(session(role)))
            .andExpect(role.equals("ADMIN") ? status().isOk() : status().isForbidden());
        if (!role.equals("ADMIN")) {
            verifyNoInteractions(service);
        }
    }

    @ParameterizedTest
    @MethodSource("allRoutes")
    void anonymousRequestsCannotReadOrWrite(String route) throws Exception {
        mvc.perform(route(route)).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1000.5", "1000.0", "1e3", "\"abc\"", "\"12abc\"",
        "\"1000.5\"", "9223372036854775808", "true", "[]", "{}"})
    void invalidNumberFormatsAreRejectedOnCreateAndUpdate(String value) throws Exception {
        for (String route : List.of("POST /api/accounts", "PUT /api/accounts/1")) {
            mvc.perform(route(route).session(session("ADMIN"))
                .content("{\"accountNumber\":" + value + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("whole numbers")));
        }
        verifyNoInteractions(service);
    }

    @Test
    void digitStringsRemainCompatibleAndActorComesFromSession() throws Exception {
        mvc.perform(post("/api/accounts").with(csrf()).session(session("ADMIN"))
            .contentType("application/json").content("{\"accountNumber\":\"1000000000\"}"))
            .andExpect(status().isOk());
        verify(service).createAccount(argThat(r -> r.getAccountNumber() == 1000000000L), eq("tester"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{", "{\"balance\":\"invalid\"}", "{\"debit\":{}}"})
    void malformedBodiesReturnSafeErrors(String body) throws Exception {
        mvc.perform(post("/api/accounts").with(csrf()).session(session("ADMIN"))
            .contentType("application/json").content(body))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").exists());
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/accounts/not-a-number", "/api/accounts?minBalance=invalid",
        "/api/accounts?active=invalid", "/api/accounts/subcategories?categoryId=invalid"})
    void malformedIdentifiersAndFiltersReturnSafeErrors(String path) throws Exception {
        mvc.perform(get(path).session(session("ADMIN")))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").exists());
        verifyNoInteractions(service);
    }

    @Test
    void serviceValidationKeepsExistingErrorShape() throws Exception {
        when(service.createAccount(any(AccountRequest.class), anyString()))
            .thenThrow(new IllegalArgumentException("Debit cannot be negative."));
        mvc.perform(route("POST /api/accounts").session(session("ADMIN")))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("Debit cannot be negative."));
    }

    @Test
    void readDatabaseFailuresDoNotExposeSql() throws Exception {
        when(service.getAccounts(any(), any(), any(), any(), any(), any()))
            .thenThrow(new DataAccessResourceFailureException("private SQL details"));
        mvc.perform(get("/api/accounts").session(session("ADMIN")))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.error").value("Unable to process the account request."));
    }
    @ParameterizedTest
    @ValueSource(strings = {"GET /api/accounts/999", "GET /api/accounts/999/events",
        "PUT /api/accounts/999", "PUT /api/accounts/999/deactivate", "PUT /api/accounts/999/reactivate"})
    void missingAccountsReturn404AcrossAllApplicableRoutes(String route) throws Exception {
        AccountOperationException failure = new AccountOperationException(HttpStatus.NOT_FOUND, "Account not found.");
        when(service.getAccountById(999L)).thenThrow(failure);
        when(service.getAccountEvents(999L)).thenThrow(failure);
        when(service.updateAccount(eq(999L), any(), anyString())).thenThrow(failure);
        when(service.deactivateAccount(eq(999L), anyString())).thenThrow(failure);
        when(service.reactivateAccount(eq(999L), anyString())).thenThrow(failure);
        mvc.perform(route(route).session(session("ADMIN")))
            .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("Account not found."))
            .andExpect(jsonPath("$.length()").value(1));
    }

    @ParameterizedTest
    @ValueSource(strings = {"name", "number"})
    void duplicateNamesAndNumbersReturn409OnCreateAndUpdate(String field) throws Exception {
        String message = "An account with this account " + field + " already exists.";
        AccountOperationException failure = new AccountOperationException(HttpStatus.CONFLICT, message);
        when(service.createAccount(any(), anyString())).thenThrow(failure);
        when(service.updateAccount(eq(1L), any(), anyString())).thenThrow(failure);
        for (String route : List.of("POST /api/accounts", "PUT /api/accounts/1")) {
            mvc.perform(route(route).session(session("ADMIN")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value(message))
                .andExpect(jsonPath("$.length()").value(1));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST /api/accounts", "PUT /api/accounts/1",
        "PUT /api/accounts/1/deactivate", "PUT /api/accounts/1/reactivate"})
    void unexpectedSaveFailuresReturn500WithOnlySafeMessage(String route) throws Exception {
        AccountOperationException failure = new AccountOperationException(HttpStatus.INTERNAL_SERVER_ERROR,
            "Unable to save the account.", new DataAccessResourceFailureException("private SQL details"));
        when(service.createAccount(any(), anyString())).thenThrow(failure);
        when(service.updateAccount(eq(1L), any(), anyString())).thenThrow(failure);
        when(service.deactivateAccount(eq(1L), anyString())).thenThrow(failure);
        when(service.reactivateAccount(eq(1L), anyString())).thenThrow(failure);
        mvc.perform(route(route).session(session("ADMIN")))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.error").value("Unable to save the account."))
            .andExpect(jsonPath("$.length()").value(1));
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://attacker.invalid", "http://localhost:5501", "null"})
    void disallowedOriginsCannotReadOrMutateEvenWithAdministratorSession(String origin) throws Exception {
        mvc.perform(get("/api/accounts").session(session("ADMIN")).header("Origin", origin))
            .andExpect(status().isForbidden())
            .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
        mvc.perform(put("/api/accounts/1/deactivate").with(csrf()).session(session("ADMIN")).header("Origin", origin))
            .andExpect(status().isForbidden());
        verifyNoInteractions(service, users);
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:5500", "http://127.0.0.1:5500"})
    void configuredFrontendOriginsCanReadWithCredentials(String origin) throws Exception {
        mvc.perform(get("/api/accounts").session(session("ADMIN")).header("Origin", origin))
            .andExpect(status().isOk())
            .andExpect(header().string("Access-Control-Allow-Origin", origin))
            .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:5500", "http://127.0.0.1:5500"})
    void frontendPreflightWorksWithoutCreatingAuthentication(String origin) throws Exception {
        mvc.perform(options("/api/accounts/1").header("Origin", origin)
            .header("Access-Control-Request-Method", "PUT")
            .header("Access-Control-Request-Headers", "Content-Type"))
            .andExpect(status().isOk())
            .andExpect(header().string("Access-Control-Allow-Origin", origin))
            .andExpect(header().string("Access-Control-Allow-Credentials", "true"))
            .andExpect(header().string("Access-Control-Allow-Methods", org.hamcrest.Matchers.containsString("PUT")));
        verifyNoInteractions(service, users);
    }

}
