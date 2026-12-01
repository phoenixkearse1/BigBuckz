package com.bigbuckz.controller;

import com.bigbuckz.config.SecurityConfig;
import com.bigbuckz.dto.JournalAttachmentResponse;
import com.bigbuckz.model.*;
import com.bigbuckz.repository.*;
import com.bigbuckz.security.SessionAuthenticationFilter;
import com.bigbuckz.service.JournalAttachmentService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.util.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(JournalAttachmentController.class)
@Import({SecurityConfig.class,SessionAuthenticationFilter.class})
class JournalAttachmentControllerSecurityTest {
    @Autowired MockMvc mvc;
    @MockitoBean JournalAttachmentService service;
    @MockitoBean UserRepository users;
    @MockitoBean JournalErrorRepository errors;
    MockMultipartFile file = new MockMultipartFile("file","receipt.csv","text/csv",new byte[]{65,44,66});

    private MockHttpSession session(String role) {
        User user = new User(); user.setId(7L); user.setRole(new Role(role)); user.setAccountStatus("ACTIVE");
        when(users.findByUsername("tester")).thenReturn(Optional.of(user));
        var session = new MockHttpSession(); session.setAttribute("username","tester"); return session;
    }

    @ParameterizedTest @ValueSource(strings={"ADMIN","MANAGER","ACCOUNTANT"})
    void readsFollowJournalPermissionsAndDownloadsArePrivate(String role) throws Exception {
        var metadata = new JournalAttachmentResponse(11L,1L,"receipt.csv","text/csv",3L,7L,null);
        when(service.list("tester",1)).thenReturn(List.of(metadata));
        when(service.download("tester",1,11)).thenReturn(new JournalAttachmentService.Download(metadata,new byte[]{65,44,66}));
        mvc.perform(get("/api/journals/1/attachments").session(session(role))).andExpect(status().isOk())
            .andExpect(jsonPath("$[0].storageObjectPath").doesNotExist()).andExpect(jsonPath("$[0].bucket").doesNotExist());
        mvc.perform(get("/api/journals/1/attachments/11/download").session(session(role)))
            .andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"))
            .andExpect(header().string("X-Content-Type-Options","nosniff"))
            .andExpect(header().string("Content-Disposition",org.hamcrest.Matchers.startsWith("attachment;")))
            .andExpect(content().bytes(new byte[]{65,44,66}));
    }

    @ParameterizedTest @ValueSource(strings={"MANAGER","ACCOUNTANT"})
    void uploadsUseSessionIdentity(String role) throws Exception {
        mvc.perform(multipart("/api/journals/1/attachments").file(file).param("uploadedByUserId","99")
            .session(session(role)).with(csrf())).andExpect(status().isCreated());
        verify(service).upload(eq("tester"),eq(1L),any());
    }

    @ParameterizedTest @ValueSource(strings={"MANAGER","ACCOUNTANT"})
    void removeRequiresSessionAndCsrf(String role) throws Exception {
        mvc.perform(delete("/api/journals/1/attachments/11").session(session(role)).with(csrf())).andExpect(status().isNoContent());
        verify(service).delete("tester",1,11);
    }
    @Test void adminCannotRemoveAttachment() throws Exception {
        mvc.perform(delete("/api/journals/1/attachments/11").session(session("ADMIN")).with(csrf())).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }
    @Test void removalWithoutCsrfIsDenied() throws Exception {
        mvc.perform(delete("/api/journals/1/attachments/11").session(session("ACCOUNTANT"))).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }
    @Test void adminCannotUpload() throws Exception {
        mvc.perform(multipart("/api/journals/1/attachments").file(file).session(session("ADMIN")).with(csrf()))
            .andExpect(status().isForbidden()); verifyNoInteractions(service);
    }

    @Test void csrfRequired() throws Exception {
        mvc.perform(multipart("/api/journals/1/attachments").file(file).session(session("ACCOUNTANT")))
            .andExpect(status().isForbidden()); verifyNoInteractions(service);
    }

    @Test void anonymousCannotAccessDocuments() throws Exception {
        mvc.perform(get("/api/journals/1/attachments")).andExpect(status().isForbidden());
        mvc.perform(get("/api/journals/1/attachments/11/download")).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test void missingFileReturnsSafe400() throws Exception {
        mvc.perform(multipart("/api/journals/1/attachments").session(session("ACCOUNTANT")).with(csrf()))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").exists());
        verifyNoInteractions(service);
    }
}
