package com.bigbuckz.controller;

import com.bigbuckz.dto.Sprint4FinancialReportDtos.*;
import com.bigbuckz.service.Sprint4FinancialReportService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.List;

/** Read-only Sprint 4 reporting API. Manager-only authorization is enforced by SecurityConfig AND service. */
@RestController
@RequestMapping("/api/reports/financial")
public class Sprint4FinancialReportController {
    private final Sprint4FinancialReportService service;
    public Sprint4FinancialReportController(Sprint4FinancialReportService service) {
        this.service=service;
    }

    @GetMapping("/trial-balance")
    public List<TrialBalanceLine> trialBalance(Authentication auth,@RequestParam LocalDate asOf) {
        return service.trialBalance(auth.getName(),asOf);
    }

    @GetMapping("/income-statement")
    public List<IncomeStatementLine> incomeStatement(Authentication auth,
            @RequestParam LocalDate from,@RequestParam LocalDate to) {
        return service.incomeStatement(auth.getName(),from,to);
    }

    @GetMapping("/balance-sheet")
    public List<BalanceSheetLine> balanceSheet(Authentication auth,@RequestParam LocalDate asOf) {
        return service.balanceSheet(auth.getName(),asOf);
    }

    @GetMapping("/retained-earnings")
    public RetainedEarnings retainedEarnings(Authentication auth,
            @RequestParam LocalDate from,@RequestParam LocalDate to) {
        return service.retainedEarnings(auth.getName(),from,to);
    }

    @GetMapping("/summary")
    public FinancialSummary summary(Authentication auth,
            @RequestParam LocalDate from,@RequestParam LocalDate to) {
        return service.summary(auth.getName(),from,to);
    }
}
