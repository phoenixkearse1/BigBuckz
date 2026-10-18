package com.bigbuckz.controller;

import com.bigbuckz.config.SecurityConfig;
import com.bigbuckz.exception.AuthenticationFailureException;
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
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.web.context.HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({AccountController.class, AuthController.class})
@Import({SecurityConfig.class, SessionAuthenticationFilter.class})
class SessionPermissionsTest {
    @Autowired MockMvc mvc;
    @MockitoBean UserRepository users;
    @MockitoBean AccountService accounts;
    @MockitoBean AuthenticationService authentication;
    @MockitoBean PasswordRecoveryService recovery;
    private User user;

    @BeforeEach
    void currentUser() {
        user = new User();
        user.setId(7L);
        user.setUsername("alice");
        user.setFirstName("Alice");
        user.setLastName("Tester");
        user.setRole(new Role("ADMIN"));
        user.setAccountStatus("ACTIVE");
        when(users.findByUsername("alice")).thenAnswer(call -> Optional.of(user));
    }

    private MockHttpSession session(String role) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("userId", 7L);
        session.setAttribute("username", "alice");
        session.setAttribute("role", role);
        return session;
    }

    static Stream<Object[]> demotionRoutes() {
        return Stream.of("MANAGER", "ACCOUNTANT").flatMap(role -> Stream.of(
            "POST /api/accounts", "PUT /api/accounts/1",
            "PUT /api/accounts/1/deactivate", "PUT /api/accounts/1/reactivate"
        ).map(route -> new Object[]{role, route}));
    }

    @ParameterizedTest
    @MethodSource("demotionRoutes")
    void demotionImmediatelyRemovesWritePermissionsFromSameSession(String role, String route) throws Exception {
        MockHttpSession session = session("ADMIN");
        mvc.perform(get("/api/accounts").session(session)).andExpect(status().isOk());
        clearInvocations(accounts);
        user.setRole(new Role(role));
        String[] parts = route.split(" ", 2);
        mvc.perform(request(HttpMethod.valueOf(parts[0]), parts[1]).with(csrf()).session(session)
            .contentType("application/json").content("{\"accountNumber\":1000}"))
            .andExpect(status().isForbidden());
        verifyNoInteractions(accounts);
        assertThat(session.getAttribute("role")).isEqualTo(role);
        assertThat(session.isInvalid()).isFalse();
        mvc.perform(get("/api/accounts").session(session)).andExpect(status().isOk());
    }

    @Test
    void promotionTakesEffectWithoutLoggingInAgain() throws Exception {
        user.setRole(new Role("MANAGER"));
        MockHttpSession session = session("MANAGER");
        mvc.perform(post("/api/accounts").with(csrf()).session(session).contentType("application/json").content("{}"))
            .andExpect(status().isForbidden());
        user.setRole(new Role("ADMIN"));
        mvc.perform(post("/api/accounts").with(csrf()).session(session).contentType("application/json").content("{}"))
            .andExpect(status().isOk());
        assertThat(session.getAttribute("role")).isEqualTo("ADMIN");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"INACTIVE", "SUSPENDED", "PENDING", "UNKNOWN"})
    void currentStatusRevokesExistingSession(String status) throws Exception {
        MockHttpSession session = session("ADMIN");
        mvc.perform(get("/api/accounts").session(session)).andExpect(status().isOk());
        clearInvocations(accounts);
        user.setAccountStatus(status);
        mvc.perform(get("/api/accounts").session(session)).andExpect(status().isForbidden());
        assertThat(session.isInvalid()).isTrue();
        verifyNoInteractions(accounts);
        verify(users, never()).save(any());
    }

    @Test
    void deletedUserCannotContinueUsingSession() throws Exception {
        MockHttpSession session = session("ADMIN");
        when(users.findByUsername("alice")).thenReturn(Optional.empty());
        mvc.perform(get("/api/accounts").session(session)).andExpect(status().isForbidden());
        assertThat(session.isInvalid()).isTrue();
        verifyNoInteractions(accounts);
    }

    @Test
    void reusedUsernameWithDifferentUserIdCannotInheritSession() throws Exception {
        user.setId(8L);
        MockHttpSession session = session("ADMIN");
        mvc.perform(get("/api/accounts").session(session)).andExpect(status().isForbidden());
        assertThat(session.isInvalid()).isTrue();
        verifyNoInteractions(accounts);
    }

    @Test
    void preexistingSecurityContextCannotPreserveOldAdministratorAuthority() throws Exception {
        MockHttpSession session = session("ADMIN");
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new TestingAuthenticationToken("alice", null, "ROLE_ADMIN"));
        session.setAttribute(SPRING_SECURITY_CONTEXT_KEY, context);
        user.setRole(new Role("MANAGER"));
        mvc.perform(post("/api/accounts").with(csrf()).session(session).contentType("application/json").content("{}"))
            .andExpect(status().isForbidden());
        verifyNoInteractions(accounts);
    }

    @Test
    void preexistingSecurityContextCannotBypassSuspension() throws Exception {
        MockHttpSession session = session("ADMIN");
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new TestingAuthenticationToken("alice", null, "ROLE_ADMIN"));
        session.setAttribute(SPRING_SECURITY_CONTEXT_KEY, context);
        user.setAccountStatus("SUSPENDED");
        mvc.perform(get("/api/accounts").session(session)).andExpect(status().isForbidden());
        assertThat(session.isInvalid()).isTrue();
        verifyNoInteractions(accounts);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "MANAGER", "ACCOUNTANT"})
    void activeUsersRetainReadAccessAndSessionIdentity(String role) throws Exception {
        user.setRole(new Role(role));
        MockHttpSession session = session(role);
        String id = session.getId();
        for (int request = 0; request < 2; request++) {
            mvc.perform(get("/api/accounts").session(session)).andExpect(status().isOk());
        }
        assertThat(session.getId()).isEqualTo(id);
        assertThat(session.getAttribute("username")).isEqualTo("alice");
        assertThat(session.getAttribute("userId")).isEqualTo(7L);
        verify(users, times(2)).findByUsername("alice");
        verify(users, never()).save(any());
    }

    @Test
    void passwordExpiryRevokesSessionConsistentlyWithLogin() throws Exception {
        user.setPasswordExpiresAt(OffsetDateTime.now().minusDays(1));
        MockHttpSession session = session("ADMIN");
        mvc.perform(get("/api/accounts").session(session)).andExpect(status().isForbidden());
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void scheduledSuspensionStartsApplyingOnNextRequest() throws Exception {
        user.setAccountStatus("SUSPENDED");
        user.setSuspensionStart(OffsetDateTime.now().plusDays(1));
        user.setSuspensionEnd(OffsetDateTime.now().plusDays(2));
        MockHttpSession session = session("ADMIN");
        mvc.perform(get("/api/accounts").session(session)).andExpect(status().isOk());
        user.setSuspensionStart(OffsetDateTime.now().minusDays(1));
        mvc.perform(get("/api/accounts").session(session)).andExpect(status().isForbidden());
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void endedSuspensionAllowsAccessWithoutDatabaseWrites() throws Exception {
        user.setAccountStatus("SUSPENDED");
        user.setSuspensionStart(OffsetDateTime.now().minusDays(2));
        user.setSuspensionEnd(OffsetDateTime.now().minusDays(1));
        mvc.perform(get("/api/accounts").session(session("ADMIN"))).andExpect(status().isOk());
        assertThat(user.getAccountStatus()).isEqualTo("SUSPENDED");
        verify(users, never()).save(any());
    }

    @Test
    void databaseOutageFailsClosedWithoutDiscardingSessionOrExposingDetails() throws Exception {
        when(users.findByUsername("alice"))
            .thenThrow(new DataAccessResourceFailureException("private connection details"));
        MockHttpSession session = session("ADMIN");
        mvc.perform(get("/api/accounts").session(session)).andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.error").value("Unable to validate your session. Please try again."));
        assertThat(session.isInvalid()).isFalse();
        verifyNoInteractions(accounts);
        doReturn(Optional.of(user)).when(users).findByUsername("alice");
        mvc.perform(get("/api/accounts").session(session)).andExpect(status().isOk());
    }

    @Test
    void loginStillRotatesSessionAndLogoutInvalidatesIt() throws Exception {
        when(authentication.authenticate("alice", "fixture-password")).thenReturn(user);
        MockHttpSession session = new MockHttpSession();
        String previousId = session.getId();
        mvc.perform(post("/api/auth/login").session(session).contentType("application/json")
            .content("{\"username\":\"alice\",\"password\":\"fixture-password\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("ADMIN"));
        assertThat(session.getId()).isNotEqualTo(previousId);
        assertThat(session.getAttribute("userId")).isEqualTo(7L);
        assertThat(session.getAttribute("username")).isEqualTo("alice");
        assertThat(session.getAttribute("role")).isEqualTo("ADMIN");
        mvc.perform(get("/api/accounts").session(session)).andExpect(status().isOk());
        mvc.perform(post("/api/auth/logout").session(session)).andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("Logged out successfully."));
        assertThat(session.isInvalid()).isTrue();
        clearInvocations(accounts);
        mvc.perform(get("/api/accounts")).andExpect(status().isForbidden());
        verifyNoInteractions(accounts);
    }

    @Test
    void failedLoginDoesNotCreateAuthenticatedSession() throws Exception {
        when(authentication.authenticate(anyString(), anyString())).thenThrow(
            new AuthenticationFailureException(HttpStatus.UNAUTHORIZED, "Invalid username or password."));
        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/api/auth/login").session(session).contentType("application/json")
            .content("{\"username\":\"alice\",\"password\":\"fixture-password\"}"))
            .andExpect(status().isUnauthorized());
        assertThat(session.getAttribute("username")).isNull();
        mvc.perform(get("/api/accounts").session(session)).andExpect(status().isForbidden());
        verifyNoInteractions(accounts, users);
    }

    @Test
    void invalidatedSessionCannotRegainAccessAfterAccountReactivation() throws Exception {
        user.setAccountStatus("INACTIVE");
        MockHttpSession session = session("ADMIN");
        mvc.perform(get("/api/accounts").session(session)).andExpect(status().isForbidden());
        assertThat(session.isInvalid()).isTrue();
        user.setAccountStatus("ACTIVE");
        mvc.perform(get("/api/accounts")).andExpect(status().isForbidden());
        verifyNoInteractions(accounts);
        when(authentication.authenticate("alice", "fixture-password")).thenReturn(user);
        MockHttpSession freshSession = new MockHttpSession();
        mvc.perform(post("/api/auth/login").session(freshSession).contentType("application/json")
            .content("{\"username\":\"alice\",\"password\":\"fixture-password\"}"))
            .andExpect(status().isOk());
        mvc.perform(get("/api/accounts").session(freshSession)).andExpect(status().isOk());
    }

    @Test
    void savedSecurityContextWithoutLoginIdentityCannotAuthenticate() throws Exception {
        MockHttpSession session = new MockHttpSession();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new TestingAuthenticationToken("alice", null, "ROLE_ADMIN"));
        session.setAttribute(SPRING_SECURITY_CONTEXT_KEY, context);
        mvc.perform(get("/api/accounts").session(session)).andExpect(status().isForbidden());
        verifyNoInteractions(accounts, users);
    }

    @Test
    void absentCachedRoleIsRebuiltFromCurrentDatabaseRole() throws Exception {
        MockHttpSession session = session("ADMIN");
        session.removeAttribute("role");
        mvc.perform(get("/api/accounts").session(session)).andExpect(status().isOk());
        assertThat(session.getAttribute("role")).isEqualTo("ADMIN");
    }

    @Test
    void suspensionAlsoRevokesSharedAdministratorEndpoints() throws Exception {
        user.setAccountStatus("SUSPENDED");
        MockHttpSession session = session("ADMIN");
        mvc.perform(get("/api/admin/users").session(session)).andExpect(status().isForbidden());
        assertThat(session.isInvalid()).isTrue();
        verifyNoInteractions(accounts);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"UNKNOWN", ""})
    void invalidCurrentRoleCannotUseCachedAdministratorRole(String role) throws Exception {
        user.setRole(role == null ? null : new Role(role));
        MockHttpSession session = session("ADMIN");
        mvc.perform(get("/api/accounts").session(session)).andExpect(status().isForbidden());
        assertThat(session.isInvalid()).isTrue();
        verifyNoInteractions(accounts);
    }
}
