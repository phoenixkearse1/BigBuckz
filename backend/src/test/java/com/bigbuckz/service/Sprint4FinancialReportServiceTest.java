package com.bigbuckz.service;

import com.bigbuckz.exception.JournalOperationException;
import com.bigbuckz.model.Role;
import com.bigbuckz.model.User;
import com.bigbuckz.repository.Sprint4FinancialReportRepository;
import com.bigbuckz.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.time.LocalDate;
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

    @Test void selectableStageRequiresManagerAndRoutesToNewReportProjection() {
        var dec31 = LocalDate.of(2010,12,31);
        service.trialBalance("manager",dec31,"adjusted");
        service.trialBalance("manager",dec31,"post-closing");
        verify(reports).trialBalanceStage(dec31,"adjusted");
        verify(reports).trialBalanceStage(dec31,"post-closing");

        assertEquals("INVALID_REQUEST", assertThrows(JournalOperationException.class,
            () -> service.trialBalance("manager",dec31,"unknown")).getCode());
        verify(reports,never()).trialBalanceStage(dec31,"unknown");
        assertThrows(JournalOperationException.class,
            () -> service.trialBalance("missing",dec31,"adjusted"));
    }

    @Test void stageSpecificExportTotalsComeFromStageSpecificLines() {
        var dec31 = LocalDate.of(2010,12,31);
        var rows = java.util.List.of(
            new com.bigbuckz.dto.Sprint4FinancialReportDtos.TrialBalanceLine(
                1L,1000000000L,"Cash","Asset","BS",
                new java.math.BigDecimal("27295.00"),java.math.BigDecimal.ZERO),
            new com.bigbuckz.dto.Sprint4FinancialReportDtos.TrialBalanceLine(
                2L,3010000000L,"Capital","Equity","BS",
                java.math.BigDecimal.ZERO,new java.math.BigDecimal("27295.00")));
        when(reports.trialBalanceStage(dec31,"post-closing")).thenReturn(rows);
        String html = service.trialBalanceHtml("manager",dec31,"post-closing");
        assertTrue(html.contains("Post-closing Trial Balance"));
        assertTrue(html.contains("27,295.00"));
        verify(reports,never()).summary(any(),any());
    }

    @Test void unknownIdentityCannotAccessFinancialData() {
        assertThrows(JournalOperationException.class,()->service.summary("missing",start,end));
        verifyNoInteractions(reports);
    }
}
