package com.bigbuckz.service;

import com.bigbuckz.exception.JournalOperationException;
import com.bigbuckz.dto.Sprint4FinancialReportDtos.TrialBalanceLine;
import com.bigbuckz.model.Role;
import com.bigbuckz.model.User;
import com.bigbuckz.repository.Sprint4FinancialReportRepository;
import com.bigbuckz.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class Sprint4FinancialReportServiceTest {
    private final Sprint4FinancialReportRepository reports=mock(Sprint4FinancialReportRepository.class);
    private final UserRepository users=mock(UserRepository.class);
    private final Sprint4FinancialReportService service=new Sprint4FinancialReportService(reports,users);
    private final LocalDate start=LocalDate.of(2026,1,1);
    private final LocalDate end=LocalDate.of(2026,11,13);

    @BeforeEach void setup() {
        var manager=new User();manager.setId(7L);manager.setRole(new Role("MANAGER"));
        manager.setAccountStatus("ACTIVE");
        when(users.findByUsername("manager")).thenReturn(Optional.of(manager));
    }

    @Test void everyReportDelegatesOnlyAfterAuthorizationAndValidation() {
        service.trialBalance("manager",end);
        service.incomeStatement("manager",start,end);
        service.balanceSheet("manager",end);
        service.retainedEarnings("manager",start,end);
        service.summary("manager",start,end);
        verify(reports).trialBalance(end);
        verify(reports).incomeStatement(start,end);
        verify(reports).balanceSheet(end);
        verify(reports).retainedEarnings(start,end);
        verify(reports).summary(start,end);
    }

    @ParameterizedTest @ValueSource(strings={"ADMIN","ACCOUNTANT"})
    void onlyManagersMayAccessFinanceReports(String role) {
        var user=new User();user.setRole(new Role(role));user.setAccountStatus("ACTIVE");
        when(users.findByUsername("notmanager")).thenReturn(Optional.of(user));
        var ex=assertThrows(JournalOperationException.class,
            ()->service.summary("notmanager",start,end));
        assertEquals(403,ex.getStatus().value());
        verifyNoInteractions(reports);
    }

    @Test void inactiveManagerCannotAccessReports() {
        var manager=new User();manager.setRole(new Role("MANAGER"));
        manager.setAccountStatus("INACTIVE");
        when(users.findByUsername("inactive")).thenReturn(Optional.of(manager));
        assertThrows(JournalOperationException.class,()->service.trialBalance("inactive",end));
        verifyNoInteractions(reports);
    }

    @Test void missingOrReversedDatesCannotReachDatabase() {
        var a=assertThrows(JournalOperationException.class,
            ()->service.incomeStatement("manager",end,start));
        assertEquals("S4R001",a.getCode());
        assertThrows(JournalOperationException.class,()->service.summary("manager",null,end));
        assertThrows(JournalOperationException.class,()->service.retainedEarnings("manager",start,null));
        assertThrows(JournalOperationException.class,()->service.balanceSheet("manager",null));
        assertThrows(JournalOperationException.class,()->service.trialBalance("manager",null));
        verifyNoInteractions(reports);
    }

    @Test void unknownIdentityCannotAccessFinancialData() {
        assertThrows(JournalOperationException.class,()->service.summary("missing",start,end));
        verifyNoInteractions(reports);
    }

    @Test void postClosingReportTotalsOnlyThePostClosingRows() {
        when(reports.postClosingTrialBalance(end)).thenReturn(List.of(
            new TrialBalanceLine(1,1000000000L,"Cash","Asset","BS",new BigDecimal("100.00"),BigDecimal.ZERO),
            new TrialBalanceLine(2,2000000000L,"Payable","Liability","BS",BigDecimal.ZERO,new BigDecimal("90.00"))));
        var report = service.postClosingTrialBalance("manager",end);
        assertEquals(new BigDecimal("100.00"),report.totalDebits());
        assertEquals(new BigDecimal("90.00"),report.totalCredits());
        assertEquals(new BigDecimal("10.00"),report.difference());
        assertFalse(report.balanced());
        verify(reports,never()).trialBalance(any());
        verify(reports,never()).summary(any(),any());
    }

    @Test void postClosingReportRequiresManagerAndDate() {
        assertThrows(JournalOperationException.class, () -> service.postClosingTrialBalance("missing",end));
        assertThrows(JournalOperationException.class, () -> service.postClosingTrialBalance("manager",null));
        verifyNoInteractions(reports);
    }

    @Test void postClosingReportAndExportRejectOpenTemporaryBalances() {
        when(reports.hasOpenTemporaryBalances(end)).thenReturn(true);
        var error = assertThrows(JournalOperationException.class, () -> service.postClosingTrialBalance("manager",end));
        assertEquals(409,error.getStatus().value());
        assertEquals("POST_CLOSING_INCOMPLETE",error.getCode());
        assertThrows(JournalOperationException.class, () -> service.postClosingTrialBalanceHtml("manager",end));
        verify(reports,never()).postClosingTrialBalance(any());
    }

    @Test void postClosingReportIsAvailableWhenNoTemporaryBalanceRemains() {
        when(reports.hasOpenTemporaryBalances(end)).thenReturn(false);
        when(reports.postClosingTrialBalance(end)).thenReturn(List.of());
        var report = service.postClosingTrialBalance("manager",end);
        assertTrue(report.balanced());
        assertEquals(0,report.totalDebits().signum());
        verify(reports).postClosingTrialBalance(end);
    }
}
