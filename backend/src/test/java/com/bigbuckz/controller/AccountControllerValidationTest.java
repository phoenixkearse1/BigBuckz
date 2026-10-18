package com.bigbuckz.controller;

import com.bigbuckz.config.SecurityConfig;
import com.bigbuckz.model.User;
import com.bigbuckz.model.Role;
import com.bigbuckz.repository.UserRepository;
import com.bigbuckz.security.SessionAuthenticationFilter;
import com.bigbuckz.service.AccountService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AccountController.class)
@Import({SecurityConfig.class, SessionAuthenticationFilter.class, AccountService.class})
class AccountControllerValidationTest {
    @Autowired MockMvc mvc;
    @MockitoBean JdbcTemplate jdbc;
    @MockitoBean UserRepository users;

    @BeforeEach
    void actor() {
        User user = new User();
        user.setId(7L);
        user.setUsername("admin");
        user.setAccountStatus("ACTIVE");
        user.setRole(new Role("ADMIN"));
        when(users.findByUsername("admin")).thenReturn(Optional.of(user));
    }

    private MockHttpSession admin() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("username", "admin");
        session.setAttribute("role", "ADMIN");
        return session;
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "0", "-1", "0.5", "\"abc\"", "\"10abc\""})
    void invalidNumbersFailThroughRealServiceOrBinding(String value) throws Exception {
        mvc.perform(post("/api/accounts").with(csrf()).session(admin()).contentType("application/json")
            .content(body(value, "")))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").exists());
        verifyNoInteractions(jdbc);
    }

    @ParameterizedTest
    @ValueSource(strings = {"initialBalance", "debit", "credit", "balance"})
    void everyMoneyFieldRejectsRoundingAndOverflowBeforeDatabaseWrite(String field) throws Exception {
        for (String value : List.of("0.001", "10000000000000", "-10000000000000")) {
            mvc.perform(post("/api/accounts").with(csrf()).session(admin()).contentType("application/json")
                .content(body("1000", ",\"" + field + "\":" + value)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").exists());
        }
        verifyNoInteractions(jdbc);
    }

    @ParameterizedTest
    @ValueSource(strings = {"accountName", "accountNumber", "accountDescription", "categoryId", "subcategoryId", "displayOrder"})
    void missingOrNullRequiredFieldsAreRejectedBeforeDatabaseAccess(String field) throws Exception {
        var mapper = JsonMapper.builder().build();
        for (boolean explicitNull : List.of(false, true)) {
            Map<String, Object> request = new LinkedHashMap<>();
            request.put("accountName", "Cash");
            request.put("accountNumber", 1000);
            request.put("accountDescription", "Cash account");
            request.put("categoryId", 1);
            request.put("subcategoryId", 1);
            request.put("displayOrder", 1);
            if (explicitNull) {
                request.put(field, null);
            } else {
                request.remove(field);
            }
            mvc.perform(post("/api/accounts").with(csrf()).session(admin()).contentType("application/json")
                .content(mapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").exists());
        }
        verifyNoInteractions(jdbc);
    }

    private String body(String number, String extra) {
        return """
            {"accountName":"Cash","accountDescription":"Cash account","accountNumber":%s,
             "categoryId":1,"subcategoryId":1,"displayOrder":1%s}
            """.formatted(number, extra);
    }
}
