package com.bigbuckz.controller;

import com.bigbuckz.config.SecurityConfig;
import com.bigbuckz.model.*;
import com.bigbuckz.repository.*;
import com.bigbuckz.security.SessionAuthenticationFilter;
import com.bigbuckz.service.AccountEmailService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.util.Optional;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AccountEmailController.class)
@Import({SecurityConfig.class,SessionAuthenticationFilter.class})
class AccountEmailControllerSecurityTest {
    @Autowired MockMvc mvc;
    @MockitoBean AccountEmailService service;
    @MockitoBean UserRepository users;
    @MockitoBean JournalErrorRepository errors;
    String body = "{\"recipientUserId\":8,\"subject\":\"Question\",\"message\":\"Please review\",\"senderUserId\":99}";

    private MockHttpSession session(String role) {
        User user = new User(); user.setId(7L); user.setAccountStatus("ACTIVE"); user.setRole(new Role(role));
        when(users.findByUsername("tester")).thenReturn(Optional.of(user));
        var session = new MockHttpSession(); session.setAttribute("username","tester"); return session;
    }

    @ParameterizedTest @ValueSource(strings={"ADMIN","ACCOUNTANT"})
    void requiredRolesCanUseEmailAndActorIsFromSession(String role) throws Exception {
        mvc.perform(get("/api/accounts/1/email-recipients").session(session(role))).andExpect(status().isOk());
        mvc.perform(post("/api/accounts/1/email").session(session(role)).with(csrf())
            .contentType("application/json").content(body)).andExpect(status().isOk());
        verify(service).send(eq("tester"),eq(1L),argThat(r -> r.recipientUserId()==8L));
    }

    @Test void managerCannotUseEmailActions() throws Exception {
        mvc.perform(get("/api/accounts/1/email-recipients").session(session("MANAGER"))).andExpect(status().isForbidden());
        mvc.perform(post("/api/accounts/1/email").session(session("MANAGER")).with(csrf())
            .contentType("application/json").content(body)).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test void csrfIsRequiredForAccountantEmail() throws Exception {
        mvc.perform(post("/api/accounts/1/email").session(session("ACCOUNTANT"))
            .contentType("application/json").content(body)).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test void anonymousCannotReadOrSend() throws Exception {
        mvc.perform(get("/api/accounts/1/email-recipients")).andExpect(status().isForbidden());
        mvc.perform(post("/api/accounts/1/email").with(csrf()).contentType("application/json").content(body))
            .andExpect(status().isForbidden()); verifyNoInteractions(service);
    }

    @Test void malformedRecipientReturnsSafe400() throws Exception {
        mvc.perform(post("/api/accounts/1/email").session(session("ADMIN")).with(csrf()).contentType("application/json")
            .content("{\"recipientUserId\":\"bad\"}")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").exists());
        verifyNoInteractions(service);
    }
}
