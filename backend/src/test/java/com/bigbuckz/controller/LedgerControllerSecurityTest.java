package com.bigbuckz.controller;

import com.bigbuckz.config.SecurityConfig;
import com.bigbuckz.model.Role;
import com.bigbuckz.model.User;
import com.bigbuckz.repository.JournalErrorRepository;
import com.bigbuckz.repository.UserRepository;
import com.bigbuckz.security.SessionAuthenticationFilter;
import com.bigbuckz.service.LedgerService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.math.BigDecimal;
import java.util.Optional;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(LedgerController.class)
@Import({SecurityConfig.class,SessionAuthenticationFilter.class})
class LedgerControllerSecurityTest {
    @Autowired MockMvc mvc;
    @MockitoBean LedgerService service;
    @MockitoBean UserRepository users;
    @MockitoBean JournalErrorRepository errors;

    private MockHttpSession session(String role) {
        User user = new User(); user.setId(7L); user.setRole(new Role(role)); user.setAccountStatus("ACTIVE");
        when(users.findByUsername("tester")).thenReturn(Optional.of(user));
        var session = new MockHttpSession(); session.setAttribute("username","tester"); return session;
    }

    @ParameterizedTest @ValueSource(strings={"ADMIN","MANAGER","ACCOUNTANT"})
    void supportedRolesCanReadLedger(String role) throws Exception {
        mvc.perform(get("/api/accounts/1/ledger").session(session(role)))
            .andExpect(status().isOk());
        verify(service).get("tester",1,null,null,null,null,100,0);
    }

    @Test void anonymousCannotRead() throws Exception {
        mvc.perform(get("/api/accounts/1/ledger")).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test void forwardsSearchAndPaginationWithSessionActor() throws Exception {
        mvc.perform(get("/api/accounts/1/ledger?accountName=Cash&amount=10.25&limit=5&offset=10")
            .session(session("ACCOUNTANT"))).andExpect(status().isOk());
        verify(service).get("tester",1,null,null,"Cash",new BigDecimal("10.25"),5,10);
    }

    @ParameterizedTest @ValueSource(strings={"/api/accounts/bad/ledger","/api/accounts/1/ledger?from=bad",
        "/api/accounts/1/ledger?amount=bad","/api/accounts/1/ledger?offset=bad"})
    void malformedIdentifiersAndFiltersReturnSafe400(String path) throws Exception {
        mvc.perform(get(path).session(session("ACCOUNTANT"))).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").exists());
        verifyNoInteractions(service);
    }
}
