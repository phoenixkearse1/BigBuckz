package com.bigbuckz.controller;

import com.bigbuckz.config.SecurityConfig;
import com.bigbuckz.exception.JournalOperationException;
import com.bigbuckz.model.Role;
import com.bigbuckz.model.User;
import com.bigbuckz.repository.JournalErrorRepository;
import com.bigbuckz.repository.UserRepository;
import com.bigbuckz.security.SessionAuthenticationFilter;
import com.bigbuckz.service.JournalService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.sql.SQLException;
import java.util.Optional;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(JournalController.class)
@Import({SecurityConfig.class, SessionAuthenticationFilter.class})
class JournalControllerSecurityTest {
    @Autowired MockMvc mvc;
    @MockitoBean JournalService service;
    @MockitoBean UserRepository users;
    @MockitoBean JournalErrorRepository errors;

    private MockHttpSession session(String role) {
        User user = new User(); user.setId(7L); user.setUsername("tester");
        user.setAccountStatus("ACTIVE"); user.setRole(new Role(role));
        when(users.findByUsername("tester")).thenReturn(Optional.of(user));
        MockHttpSession session = new MockHttpSession(); session.setAttribute("username","tester");
        return session;
    }

    @ParameterizedTest @ValueSource(strings={"MANAGER","ACCOUNTANT"})
    void writersUseSessionActorEvenIfBodySuppliesAnotherId(String role) throws Exception {
        mvc.perform(post("/api/journals").session(session(role)).with(csrf())
            .contentType("application/json").content("{\"description\":\"Test\",\"createdByUserId\":99}"))
            .andExpect(status().isCreated());
        verify(service).create(eq("tester"), argThat(r -> r.description().equals("Test")));
    }

    @ParameterizedTest @ValueSource(strings={"{}", "{\"description\":null}"})
    void omittedOrNullDescriptionsReachCreate(String body) throws Exception {
        mvc.perform(post("/api/journals").session(session("ACCOUNTANT")).with(csrf())
            .contentType("application/json").content(body)).andExpect(status().isCreated());
        verify(service).create(eq("tester"),argThat(r -> r.description() == null));
    }

    @ParameterizedTest @ValueSource(strings={"ADMIN","MANAGER","ACCOUNTANT"})
    void allSupportedRolesCanRead(String role) throws Exception {
        mvc.perform(get("/api/journals").session(session(role))).andExpect(status().isOk());
        mvc.perform(get("/api/journals/1").session(session(role))).andExpect(status().isOk());
    }

    @Test void adminCannotCreate() throws Exception {
        mvc.perform(post("/api/journals").session(session("ADMIN")).with(csrf())
            .contentType("application/json").content("{\"description\":\"Test\"}"))
            .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @ParameterizedTest @ValueSource(strings={"MANAGER","ACCOUNTANT"})
    void authorizedWritersCanCreateClosingDraft(String role) throws Exception {
        mvc.perform(post("/api/journals/closing").session(session(role)).with(csrf())
            .contentType("application/json").content("{\"entryDate\":\"2010-04-30\",\"description\":\"Closing\"}"))
            .andExpect(status().isCreated());
        verify(service).createClosing(eq("tester"),any());
    }

    @Test void adminCannotCreateClosingDraft() throws Exception {
        mvc.perform(post("/api/journals/closing").session(session("ADMIN")).with(csrf())
            .contentType("application/json").content("{}"))
            .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test void anonymousCannotRead() throws Exception {
        mvc.perform(get("/api/journals")).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test void anonymousErrorUsesCatalog() throws Exception {
        when(errors.findMessage("AUTHENTICATION_REQUIRED")).thenReturn("Please sign in: \"required\".");
        mvc.perform(get("/api/journals")).andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"))
            .andExpect(jsonPath("$.error").value("Please sign in: \"required\"."));
    }

    @Test void csrfErrorUsesCatalog() throws Exception {
        when(errors.findMessage("CSRF_INVALID")).thenReturn("Refresh your token.");
        mvc.perform(post("/api/journals").session(session("ACCOUNTANT")))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.error").value("Refresh your token."));
        verifyNoInteractions(service);
    }

    @Test void roleDenialUsesCatalog() throws Exception {
        when(errors.findMessage("FORBIDDEN")).thenReturn("Role cannot perform this action.");
        mvc.perform(post("/api/journals").session(session("ADMIN")).with(csrf())
            .contentType("application/json").content("{}"))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.error").value("Role cannot perform this action."));
        verifyNoInteractions(service);
    }

    @Test void sessionLookupFailureUsesCatalog() throws Exception {
        var identity = session("ACCOUNTANT");
        when(users.findByUsername("tester")).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("secret"));
        when(errors.findMessage("SESSION_UNAVAILABLE")).thenReturn("Session check temporarily unavailable.");
        mvc.perform(get("/api/journals").session(identity)).andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.code").value("SESSION_UNAVAILABLE"))
            .andExpect(jsonPath("$.error").value("Session check temporarily unavailable."));
        verifyNoInteractions(service);
    }

    @Test void catalogOutageDuringSessionFailureUsesSafeFallback() throws Exception {
        var identity = session("ACCOUNTANT");
        when(users.findByUsername("tester")).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("secret"));
        when(errors.findMessage("SESSION_UNAVAILABLE")).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("password=secret"));
        mvc.perform(get("/api/journals").session(identity)).andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.error").value("Unable to validate your session. Please try again."));
    }

    @Test void unsupportedContentTypeUsesCatalog() throws Exception {
        when(errors.findMessage("UNSUPPORTED_MEDIA_TYPE")).thenReturn("Send JSON.");
        mvc.perform(post("/api/journals").session(session("ACCOUNTANT")).with(csrf())
            .contentType("text/plain").content("test"))
            .andExpect(status().isUnsupportedMediaType()).andExpect(jsonPath("$.error").value("Send JSON."));
        verifyNoInteractions(service);
    }

    @Test void unsupportedMethodUsesCatalogAndPreservesAllowHeader() throws Exception {
        when(errors.findMessage("METHOD_NOT_ALLOWED")).thenReturn("Unsupported action.");
        mvc.perform(patch("/api/journals/1").session(session("ACCOUNTANT")).with(csrf()))
            .andExpect(status().isMethodNotAllowed()).andExpect(header().exists("Allow"))
            .andExpect(jsonPath("$.error").value("Unsupported action."));
    }

    @Test void journalPaginationPreservesArrayResponseAndForwardsOffset() throws Exception {
        when(service.search("tester","PENDING",null,null,null,null,500,500)).thenReturn(java.util.List.of());
        mvc.perform(get("/api/journals?status=PENDING&limit=500&offset=500").session(session("MANAGER")))
            .andExpect(status().isOk()).andExpect(content().json("[]"));
        verify(service).search("tester","PENDING",null,null,null,null,500,500);
    }

    @Test void malformedPaginationReturns400BeforeService() throws Exception {
        mvc.perform(get("/api/journals?offset=bad").session(session("MANAGER")))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").exists());
        verifyNoInteractions(service);
    }

    @ParameterizedTest @ValueSource(strings={"POST /api/journals","PUT /api/journals/1",
        "POST /api/journals/1/lines","PUT /api/journals/1/lines/2",
        "DELETE /api/journals/1/lines/2","PUT /api/journals/1/reset","PUT /api/journals/1/submit",
        "PUT /api/journals/1/approve","PUT /api/journals/1/reject"})
    void everyMutationRequiresCsrf(String route) throws Exception {
        var parts = route.split(" ",2);
        mvc.perform(request(org.springframework.http.HttpMethod.valueOf(parts[0]),parts[1])
            .session(session("ACCOUNTANT")).contentType("application/json").content("{}"))
            .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test void ownershipFailureKeepsSafeErrorShape() throws Exception {
        when(service.reset("tester",1)).thenThrow(new JournalOperationException(HttpStatus.FORBIDDEN,"FORBIDDEN"));
        mvc.perform(put("/api/journals/1/reset").session(session("ACCOUNTANT")).with(csrf()))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"))
            .andExpect(jsonPath("$.error").exists());
    }

    @Test void unbalancedDatabaseFailureUsesCatalogWithoutLeakingSql() throws Exception {
        when(service.submit("tester",1)).thenThrow(new DataIntegrityViolationException("secret SQL",
            new SQLException("JRN002: secret SQL and connection details", "P0001")));
        when(errors.findMessage("JRN002")).thenReturn("Total debits must equal total credits.");
        mvc.perform(put("/api/journals/1/submit").session(session("ACCOUNTANT")).with(csrf()))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("JRN002"))
            .andExpect(jsonPath("$.error").value("Total debits must equal total credits."));
    }

    @Test void malformedAmountReturns400BeforeService() throws Exception {
        mvc.perform(post("/api/journals/1/lines").session(session("ACCOUNTANT")).with(csrf())
            .contentType("application/json").content("{\"amount\":\"bad\"}"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").exists());
        verifyNoInteractions(service);
    }

    @ParameterizedTest @ValueSource(strings={"ADMIN","MANAGER","ACCOUNTANT"})
    void onlyManagerCanReviewAndActorComesFromSession(String role) throws Exception {
        mvc.perform(put("/api/journals/1/approve").session(session(role)).with(csrf()))
            .andExpect(role.equals("MANAGER") ? status().isOk() : status().isForbidden());
        mvc.perform(put("/api/journals/1/reject").session(session(role)).with(csrf())
            .contentType("application/json").content("{\"rejectionComment\":\"Fix\",\"reviewedByUserId\":99}"))
            .andExpect(role.equals("MANAGER") ? status().isOk() : status().isForbidden());
        if (role.equals("MANAGER")) {
            verify(service).approve("tester",1);
            verify(service).reject(eq("tester"),eq(1L),argThat(r -> r.rejectionComment().equals("Fix")));
        } else verifyNoInteractions(service);
    }

    @ParameterizedTest @ValueSource(strings={"approve","reject"})
    void managerReviewsRequireCsrf(String action) throws Exception {
        mvc.perform(put("/api/journals/1/" + action).session(session("MANAGER"))
            .contentType("application/json").content("{\"rejectionComment\":\"Fix\"}"))
            .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }
}
