package com.bigbuckz.controller;

import com.bigbuckz.config.SecurityConfig;
import com.bigbuckz.model.Role;
import com.bigbuckz.model.User;
import com.bigbuckz.repository.JournalErrorRepository;
import com.bigbuckz.repository.UserRepository;
import com.bigbuckz.security.SessionAuthenticationFilter;
import com.bigbuckz.service.JournalService;
import com.bigbuckz.service.Sprint4FinancialReportService;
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

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({JournalController.class,Sprint4FinancialReportController.class})
@Import({SecurityConfig.class,SessionAuthenticationFilter.class})
class Sprint4HttpSecurityTest {
    @Autowired MockMvc mvc;
    @MockitoBean JournalService journalService;
    @MockitoBean Sprint4FinancialReportService financialService;
    @MockitoBean UserRepository users;
    @MockitoBean JournalErrorRepository errors;

    private MockHttpSession session(String role) {
        var user=new User();user.setId(71L);user.setUsername("tester");
        user.setRole(new Role(role));user.setAccountStatus("ACTIVE");
        when(users.findByUsername("tester")).thenReturn(Optional.of(user));
        var session=new MockHttpSession();session.setAttribute("username","tester");
        return session;
    }

    @Test void anonymousCannotReadReportsOrAdjustments() throws Exception {
        mvc.perform(get("/api/reports/financial/summary?from=2026-01-01&to=2026-11-13"))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/journals/adjustments")).andExpect(status().isForbidden());
        verifyNoInteractions(financialService,journalService);
    }

    @ParameterizedTest @ValueSource(strings={"ADMIN","ACCOUNTANT"})
    void reportEndpointsAreManagerOnly(String role) throws Exception {
        mvc.perform(get("/api/reports/financial/summary?from=2026-01-01&to=2026-11-13")
            .session(session(role))).andExpect(status().isForbidden());
        verifyNoInteractions(financialService);
    }

    @Test void managerCanRequestFinancialReportWithoutCsrf() throws Exception {
        mvc.perform(get("/api/reports/financial/summary?from=2026-01-01&to=2026-11-13")
            .session(session("MANAGER"))).andExpect(status().isOk());
        verify(financialService).summary("tester",java.time.LocalDate.of(2026,1,1),
            java.time.LocalDate.of(2026,11,13));
    }

    @ParameterizedTest @ValueSource(strings={"MANAGER","ACCOUNTANT"})
    void adjustmentCreateRequiresCsrfButSupportsAuthorizedAuthors(String role) throws Exception {
        mvc.perform(post("/api/journals/adjustments").session(session(role))
            .contentType("application/json").content("{\"description\":\"Expense adjustment\"}"))
            .andExpect(status().isForbidden());
        verifyNoInteractions(journalService);

        mvc.perform(post("/api/journals/adjustments").session(session(role)).with(csrf())
            .contentType("application/json").content("{\"description\":\"Expense adjustment\",\"createdByUserId\":999}"))
            .andExpect(status().isCreated());
        verify(journalService).createAdjusting(eq("tester"),
            argThat(r -> r.description().equals("Expense adjustment")));
    }

    @Test void adminCannotCreateAdjustmentsButCanReadTheRegister() throws Exception {
        var session=session("ADMIN");
        mvc.perform(get("/api/journals/adjustments").session(session))
            .andExpect(status().isOk());
        mvc.perform(post("/api/journals/adjustments").session(session).with(csrf())
            .contentType("application/json").content("{}"))
            .andExpect(status().isForbidden());
        verify(journalService).searchAdjusting(eq("tester"),isNull(),isNull(),isNull(),isNull(),
            isNull(),eq(100),eq(0));
        verify(journalService,never()).createAdjusting(any(),any());
    }
}
