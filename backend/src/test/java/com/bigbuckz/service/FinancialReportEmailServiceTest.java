package com.bigbuckz.service;

import com.bigbuckz.exception.JournalOperationException;
import com.bigbuckz.model.Role;
import com.bigbuckz.model.User;
import com.bigbuckz.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import java.time.LocalDate;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FinancialReportEmailServiceTest {
    final Sprint4FinancialReportService reports=mock(Sprint4FinancialReportService.class);
    final UserRepository users=mock(UserRepository.class);
    final EmailService mail=mock(EmailService.class);
    final FinancialReportEmailService service=new FinancialReportEmailService(reports,users,mail);
    final LocalDate date=LocalDate.of(2026,11,13);
    final User manager=new User();

    @BeforeEach void setup() {
        manager.setId(8L); manager.setUsername("manager");
        manager.setRole(new Role("MANAGER"));manager.setAccountStatus("ACTIVE");
        manager.setEmail("manager@example.com");
        when(users.findByUsername("manager")).thenReturn(Optional.of(manager));
    }

    @Test void sendsHtmlReportToAuthenticatedManagerByDefault() {
        when(reports.trialBalanceHtml("manager",date)).thenReturn("<h1>Trial Balance</h1>");
        service.send("manager","trial-balance",date,null,null);
        verify(mail).sendHtmlEmail(eq(manager),eq("FINANCIAL_REPORT"),eq("manager@example.com"),
            contains("Trial Balance"),eq("<h1>Trial Balance</h1>"));
    }

    @Test void incompleteClosingNeverSendsAnEmail() {
        when(reports.postClosingTrialBalanceHtml("manager",date))
            .thenThrow(new JournalOperationException(HttpStatus.CONFLICT,"POST_CLOSING_INCOMPLETE"));
        var error=assertThrows(JournalOperationException.class, () ->
            service.send("manager","post-closing-trial-balance",date,null,null));
        assertEquals("POST_CLOSING_INCOMPLETE",error.getCode());
        verifyNoInteractions(mail);
    }

    @Test void explicitRecipientMustBeValid() {
        var ex=assertThrows(JournalOperationException.class,()->
            service.send("manager","trial-balance",date,null,null,"foo@example.com\r\nBcc:other@example.com"));
        assertEquals(400,ex.getStatus().value());
        verifyNoInteractions(mail,reports);
    }

    @Test void nonManagerCannotEmailReports() {
        var user=new User();user.setRole(new Role("ACCOUNTANT"));user.setAccountStatus("ACTIVE");
        when(users.findByUsername("accountant")).thenReturn(Optional.of(user));
        assertEquals(403,assertThrows(JournalOperationException.class,()->
            service.send("accountant","trial-balance",date,null,null)).getStatus().value());
        verifyNoInteractions(mail,reports);
    }

    @Test void unsupportedReportCannotSendEmail() {
        assertEquals(400,assertThrows(JournalOperationException.class,()->
            service.send("manager","unknown",date,null,null)).getStatus().value());
        verifyNoInteractions(mail);
    }

    @Test void deliveryFailureReturnsSafeUnavailableWithoutRetry() {
        when(reports.trialBalanceHtml("manager",date)).thenReturn("<h1>Test</h1>");
        doThrow(new IllegalStateException("provider secret")).when(mail)
            .sendHtmlEmail(any(),anyString(),anyString(),anyString(),anyString());
        var failure=assertThrows(JournalOperationException.class,()->
            service.send("manager","trial-balance",date,null,null));
        assertEquals(503,failure.getStatus().value());
        assertEquals("EMAIL_UNAVAILABLE",failure.getCode());
        verify(mail,times(1)).sendHtmlEmail(any(),anyString(),anyString(),anyString(),anyString());
    }
}
