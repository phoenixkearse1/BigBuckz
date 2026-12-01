package com.bigbuckz.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** S4 JDBC projection contract. No business calculations in controllers or frontend. */
public final class Sprint4FinancialReportDtos {
    private Sprint4FinancialReportDtos() {}

    public record TrialBalanceLine(long accountId, long accountNumber, String accountName,
                                   String category, String statement,
                                   BigDecimal debitBalance, BigDecimal creditBalance) {}
    public record PostClosingTrialBalance(List<TrialBalanceLine> rows, BigDecimal totalDebits,
                                          BigDecimal totalCredits, BigDecimal difference, boolean balanced) {}
    public record IncomeStatementLine(long accountId, long accountNumber, String accountName,
                                      String category, BigDecimal periodAmount) {}
    public record BalanceSheetLine(String section, Long accountId, Long accountNumber,
                                   String accountName, BigDecimal amount) {}
    public record RetainedEarnings(BigDecimal beginningRetainedEarnings, BigDecimal periodRevenue,
                                   BigDecimal periodExpenses, BigDecimal netIncome,
                                   BigDecimal periodDividends, BigDecimal directReChange,
                                   BigDecimal endingRetainedEarnings) {}
    public record FinancialSummary(LocalDate reportFrom, LocalDate reportTo,
                                   BigDecimal trialDebits, BigDecimal trialCredits,
                                   BigDecimal trialDifference, BigDecimal revenue,
                                   BigDecimal expenses, BigDecimal netIncome,
                                   BigDecimal beginningRetainedEarnings, BigDecimal dividends,
                                   BigDecimal endingRetainedEarnings, BigDecimal assets,
                                   BigDecimal liabilities, BigDecimal equity,
                                   BigDecimal balanceSheetDifference,
                                   boolean trialBalanced, boolean balanceSheetBalanced) {}
    public record AdjustingJournalRow(long journalEntryId, LocalDate entryDate,
                                      String description, String status, long createdByUserId,
                                      long lineCount, BigDecimal totalDebits,
                                      BigDecimal totalCredits, boolean balanced) {}
}
