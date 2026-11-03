package com.bigbuckz.controller;

import com.bigbuckz.config.SecurityConfig;
import com.bigbuckz.model.Role;
import com.bigbuckz.model.User;
import com.bigbuckz.repository.UserRepository;
import com.bigbuckz.security.SessionAuthenticationFilter;
import com.bigbuckz.service.AccountService;
import com.bigbuckz.service.AuthenticationService;
import com.bigbuckz.service.PasswordRecoveryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Uses real HTTP token bootstrap and production CSRF configuration, never the csrf() test helper. */
@WebMvcTest({AccountController.class, AuthController.class, CsrfController.class})
@Import({SecurityConfig.class, SessionAuthenticationFilter.class})
class AccountCsrfTest {
    @Autowired MockMvc mvc;
    @MockitoBean UserRepository users;
    @MockitoBean AccountService accounts;
    @MockitoBean AuthenticationService authentication;
    @MockitoBean PasswordRecoveryService recovery;
    private User user;
    private static final List<String> WRITES = List.of("POST /api/accounts", "PUT /api/accounts/1",
        "PUT /api/accounts/1/deactivate", "PUT /api/accounts/1/reactivate");
    private static final String ERROR = "Unable to verify this account request. Refresh the page and try again.";

    @BeforeEach
    void currentUser() {
        user = new User();
        user.setId(7L);
        user.setUsername("admin");
        user.setAccountStatus("ACTIVE");
        user.setRole(new Role("ADMIN"));
        when(users.findByUsername("admin")).thenAnswer(call -> Optional.of(user));
    }

    private MockHttpSession signedIn() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("username", "admin");
        session.setAttribute("role", "ADMIN");
        session.setAttribute("userId", 7L);
        return session;
    }

    private record Token(String value, String header) { }

    private Token bootstrap(MockHttpSession session) throws Exception {
        var response = mvc.perform(get("/api/auth/csrf").session(session))
            .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.headerName").value("X-CSRF-TOKEN"))
            .andExpect(jsonPath("$.token").isNotEmpty()).andReturn().getResponse();
        var json = JsonMapper.builder().build().readTree(response.getContentAsString());
        return new Token(json.get("token").asString(), json.get("headerName").asString());
    }

    private MockHttpServletRequestBuilder route(String route, MockHttpSession session) {
        String[] parts = route.split(" ", 2);
        return request(HttpMethod.valueOf(parts[0]), parts[1]).session(session)
            .contentType("application/json").content("{\"accountNumber\":1000000000}");
    }

    static Stream<String> writes() { return WRITES.stream(); }

    @Test
    void anonymousBootstrapCreatesSessionButDoesNotAuthenticate() throws Exception {
        var result = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.token").isNotEmpty()).andReturn();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(session).isNotNull();
        assertThat(session.getAttribute("username")).isNull();
        Token token = bootstrap(session);
        mvc.perform(route("POST /api/accounts", session).header(token.header(), token.value()))
            .andExpect(status().isForbidden());
        verifyNoInteractions(accounts, users);
    }

    @ParameterizedTest
    @MethodSource("writes")
    void missingTokenRejectsEveryAccountMutation(String route) throws Exception {
        mvc.perform(route(route, signedIn())).andExpect(status().isForbidden())
            .andExpect(jsonPath("$.error").value(ERROR)).andExpect(jsonPath("$.length()").value(1));
        verifyNoInteractions(accounts);
    }

    @ParameterizedTest
    @MethodSource("writes")
    void incorrectTokenRejectsEveryAccountMutation(String route) throws Exception {
        MockHttpSession session = signedIn();
        bootstrap(session);
        mvc.perform(route(route, session).header("X-CSRF-TOKEN", "wrong-token"))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.error").value(ERROR));
        verifyNoInteractions(accounts);
    }

    @ParameterizedTest
    @MethodSource("writes")
    void realBootstrapTokenAllowsAdministratorMutation(String route) throws Exception {
        MockHttpSession session = signedIn();
        Token token = bootstrap(session);
        mvc.perform(route(route, session).header(token.header(), token.value())).andExpect(status().isOk());
    }

    @Test
    void tokenCannotBeReusedInDifferentSessionEvenForSameUser() throws Exception {
        Token token = bootstrap(signedIn());
        mvc.perform(route("POST /api/accounts", signedIn()).header(token.header(), token.value()))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.error").value(ERROR));
        verifyNoInteractions(accounts);
    }

    @ParameterizedTest
    @ValueSource(strings = {"MANAGER", "ACCOUNTANT"})
    void validTokenDoesNotGrantWritePermissionToReadOnlyRoles(String role) throws Exception {
        user.setRole(new Role(role));
        MockHttpSession session = signedIn();
        Token token = bootstrap(session);
        for (String route : WRITES) {
            mvc.perform(route(route, session).header(token.header(), token.value())).andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/accounts").session(session)).andExpect(status().isOk());
        verify(accounts, never()).createAccount(any(), anyString());
        verify(accounts, never()).updateAccount(anyLong(), any(), anyString());
        verify(accounts, never()).deactivateAccount(anyLong(), anyString());
        verify(accounts, never()).reactivateAccount(anyLong(), anyString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"SUSPENDED", "INACTIVE"})
    void validTokenCannotBypassSessionRevocation(String status) throws Exception {
        MockHttpSession session = signedIn();
        Token token = bootstrap(session);
        user.setAccountStatus(status);
        mvc.perform(route("POST /api/accounts", session).header(token.header(), token.value()))
            .andExpect(status().isForbidden());
        assertThat(session.isInvalid()).isTrue();
        verifyNoInteractions(accounts);
    }

    @Test
    void loginRotatesTokenAndLogoutDestroysIt() throws Exception {
        MockHttpSession session = new MockHttpSession();
        Token beforeLogin = bootstrap(session);
        String previousSessionId = session.getId();
        when(authentication.authenticate("admin", "fixture-password")).thenReturn(user);
        mvc.perform(post("/api/auth/login").session(session).contentType("application/json")
            .content("{\"username\":\"admin\",\"password\":\"fixture-password\"}"))
            .andExpect(status().isOk());
        assertThat(session.getId()).isNotEqualTo(previousSessionId);
        mvc.perform(route("POST /api/accounts", session).header(beforeLogin.header(), beforeLogin.value()))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.error").value(ERROR));
        Token afterLogin = bootstrap(session);
        mvc.perform(route("POST /api/accounts", session).header(afterLogin.header(), afterLogin.value()))
            .andExpect(status().isOk());
        mvc.perform(post("/api/auth/logout").session(session)).andExpect(status().isOk());
        assertThat(session.isInvalid()).isTrue();
        clearInvocations(accounts);
        MockHttpSession nextSession = signedIn();
        mvc.perform(route("POST /api/accounts", nextSession).header(afterLogin.header(), afterLogin.value()))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.error").value(ERROR));
        Token nextToken = bootstrap(nextSession);
        mvc.perform(route("POST /api/accounts", nextSession).header(nextToken.header(), nextToken.value()))
            .andExpect(status().isOk());
    }

    @Test
    void repeatedBootstrapDoesNotInvalidateAnEarlierTokenForSameSession() throws Exception {
        MockHttpSession session = signedIn();
        Token first = bootstrap(session);
        bootstrap(session);
        mvc.perform(route("POST /api/accounts", session).header(first.header(), first.value()))
            .andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:5500", "http://127.0.0.1:5500"})
    void configuredFrontendCanBootstrapAndSendTokenAcrossOrigins(String origin) throws Exception {
        MockHttpSession session = signedIn();
        mvc.perform(get("/api/auth/csrf").session(session).header("Origin", origin))
            .andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Origin", origin))
            .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
        Token token = bootstrap(session);
        mvc.perform(options("/api/accounts").header("Origin", origin)
            .header("Access-Control-Request-Method", "POST")
            .header("Access-Control-Request-Headers", token.header() + ", Content-Type"))
            .andExpect(status().isOk());
        mvc.perform(route("POST /api/accounts", session).header("Origin", origin)
            .header(token.header(), token.value())).andExpect(status().isOk());
    }

    @Test
    void untrustedOriginCannotReadBootstrapOrMutateWithValidToken() throws Exception {
        MockHttpSession session = signedIn();
        Token token = bootstrap(session);
        mvc.perform(get("/api/auth/csrf").session(session).header("Origin", "https://attacker.invalid"))
            .andExpect(status().isForbidden()).andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
        mvc.perform(route("POST /api/accounts", session).header("Origin", "https://attacker.invalid")
            .header(token.header(), token.value())).andExpect(status().isForbidden());
        verifyNoInteractions(accounts);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/accounts", "/api/accounts/1", "/api/accounts/1/events",
        "/api/accounts/categories", "/api/accounts/subcategories"})
    void accountReadsStillNeedNoToken(String path) throws Exception {
        mvc.perform(get(path).session(signedIn())).andExpect(status().isOk());
    }

    @Test
    void contextPathCannotBypassCsrfMatcher() throws Exception {
        mvc.perform(post("/app/api/accounts").contextPath("/app").session(signedIn())
            .contentType("application/json").content("{}"))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.error").value(ERROR));
    }
    @Test
    void demotionAfterBootstrapStillRemovesWritePermission() throws Exception {
        MockHttpSession session = signedIn();
        Token token = bootstrap(session);
        user.setRole(new Role("MANAGER"));
        mvc.perform(route("POST /api/accounts", session).header(token.header(), token.value()))
            .andExpect(status().isForbidden());
        assertThat(session.getAttribute("role")).isEqualTo("MANAGER");
        verifyNoInteractions(accounts);
    }

    @ParameterizedTest
    @ValueSource(strings = {"PATCH /api/accounts/1", "DELETE /api/accounts/1"})
    void unsupportedUnsafeMethodsCannotSkipTokenCheckOrGainAnEndpoint(String route) throws Exception {
        MockHttpSession session = signedIn();
        mvc.perform(route(route, session)).andExpect(status().isForbidden())
            .andExpect(jsonPath("$.error").value(ERROR));
        Token token = bootstrap(session);
        mvc.perform(route(route, session).header(token.header(), token.value()))
            .andExpect(status().isMethodNotAllowed());
        verifyNoInteractions(accounts);
    }

}
