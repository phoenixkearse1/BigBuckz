package com.bigbuckz.service;

import com.bigbuckz.dto.Sprint4FinancialReportDtos.*;
import com.bigbuckz.report.FinancialReportFormatter;
import com.bigbuckz.exception.JournalOperationException;
import com.bigbuckz.repository.Sprint4FinancialReportRepository;
import com.bigbuckz.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.util.List;

/** Phoenix's secured, read-only integration for the SQL report projections.
 * Export/email/report presentation remain Jaymin's responsibility.
 */
@Service
@Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
public class Sprint4FinancialReportService {
    private final Sprint4FinancialReportRepository reports;
    private final UserRepository users;
    private final FinancialReportFormatter formatter = new FinancialReportFormatter();

    public Sprint4FinancialReportService(Sprint4FinancialReportRepository reports,UserRepository users) {
        this.reports=reports;
        this.users=users;
    }

    private void manager(String username) {
        var user=username==null?null:users.findByUsername(username).orElse(null);
        if (user==null || user.getRole()==null
                || !"MANAGER".equalsIgnoreCase(user.getRole().getName())
                || !"ACTIVE".equalsIgnoreCase(user.getAccountStatus()))
            throw new JournalOperationException(HttpStatus.FORBIDDEN,"FORBIDDEN");
    }

    private void asOf(LocalDate date) {
        if (date==null) throw new JournalOperationException(HttpStatus.BAD_REQUEST,"S4R001");
    }

    private void period(LocalDate from,LocalDate to) {
        if (from==null || to==null || from.isAfter(to))
            throw new JournalOperationException(HttpStatus.BAD_REQUEST,"S4R001");
    }

    public List<TrialBalanceLine> trialBalance(String username,LocalDate asOf) {
        manager(username);asOf(asOf);return reports.trialBalance(asOf);
    }

    public static String validateTrialStage(String stage) {
        if (stage == null || stage.isBlank() || "adjusted".equalsIgnoreCase(stage))
            return "adjusted";
        if ("post-closing".equalsIgnoreCase(stage)) return "post-closing";
        throw new JournalOperationException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    public List<TrialBalanceLine> trialBalance(String username, LocalDate asOf, String stage) {
        manager(username);
        asOf(asOf);
        return reports.trialBalanceStage(asOf, validateTrialStage(stage));
    }

    public List<IncomeStatementLine> incomeStatement(String username,LocalDate from,LocalDate to) {
        manager(username);period(from,to);return reports.incomeStatement(from,to);
    }

    public List<BalanceSheetLine> balanceSheet(String username,LocalDate asOf) {
        manager(username);asOf(asOf);return reports.balanceSheet(asOf);
    }

    public RetainedEarnings retainedEarnings(String username,LocalDate from,LocalDate to) {
        manager(username);period(from,to);return reports.retainedEarnings(from,to);
    }

    public FinancialSummary summary(String username,LocalDate from,LocalDate to) {
        manager(username);period(from,to);return reports.summary(from,to);
    }

    // Each export reads rows and SQL-calculated totals in the same repeatable-read snapshot.
    public String trialBalanceHtml(String username, LocalDate asOf) {
        return trialBalanceHtml(username, asOf, "adjusted");
    }

    public String trialBalanceHtml(String username, LocalDate asOf, String stage) {
        var normalized = validateTrialStage(stage);
        var rows = trialBalance(username, asOf, normalized);
        var debits = rows.stream().map(TrialBalanceLine::debitBalance)
            .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
        var credits = rows.stream().map(TrialBalanceLine::creditBalance)
            .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
        String title = "adjusted".equals(normalized)
            ? "Adjusted Trial Balance (Pre-closing)" : "Post-closing Trial Balance";
        return formatter.trialBalance(asOf, rows, debits, credits, title);
    }

    public String incomeStatementHtml(String username, LocalDate from, LocalDate to) {
        var rows = incomeStatement(username, from, to);
        var totals = reports.summary(from, to);
        return formatter.incomeStatement(from, to, rows, totals.revenue(), totals.expenses(), totals.netIncome());
    }

    public String balanceSheetHtml(String username, LocalDate asOf) {
        var rows = balanceSheet(username, asOf);
        var totals = reports.summary(asOf, asOf);
        return formatter.balanceSheet(asOf, rows, totals.assets(), totals.liabilities(), totals.equity());
    }

    public String retainedEarningsHtml(String username, LocalDate from, LocalDate to) {
        return formatter.retainedEarnings(from, to, retainedEarnings(username, from, to));
    }

}
