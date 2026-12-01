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
import java.math.BigDecimal;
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

    public PostClosingTrialBalance postClosingTrialBalance(String username, LocalDate asOf) {
        manager(username); asOf(asOf);
        if (reports.hasOpenTemporaryBalances(asOf))
            throw new JournalOperationException(HttpStatus.CONFLICT,"POST_CLOSING_INCOMPLETE");
        var rows = reports.postClosingTrialBalance(asOf);
        BigDecimal debits = rows.stream().map(TrialBalanceLine::debitBalance).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal credits = rows.stream().map(TrialBalanceLine::creditBalance).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal difference = debits.subtract(credits);
        return new PostClosingTrialBalance(rows, debits, credits, difference, difference.signum() == 0);
    }

    public String postClosingTrialBalanceHtml(String username, LocalDate asOf) {
        var report = postClosingTrialBalance(username, asOf);
        return formatter.postClosingTrialBalance(asOf, report.rows(), report.totalDebits(), report.totalCredits());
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
        var rows = trialBalance(username, asOf);
        var totals = reports.summary(asOf, asOf);
        return formatter.trialBalance(asOf, rows, totals.trialDebits(), totals.trialCredits());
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
