package com.bigbuckz.repository;

import com.bigbuckz.dto.Sprint4FinancialReportDtos.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.time.LocalDate;
import java.util.List;

/** Phoenix-owned database-to-backend layer for Sprint 4.
 * JournalRepository owns adjustment creation/search; this repository only owns report queries.
 * Use manager authorization above this layer, not in these read-only SQL functions.
 */
@Repository
public class Sprint4FinancialReportRepository {
    private final JdbcTemplate jdbc;
    public Sprint4FinancialReportRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<TrialBalanceLine> trialBalance(LocalDate asOf) {
        return jdbc.query("SELECT * FROM public.bb_s4_trial_balance(?)",
            (rs,n) -> new TrialBalanceLine(rs.getLong("account_id"),rs.getLong("account_number"),
                rs.getString("account_name"),rs.getString("category"),rs.getString("statement"),
                rs.getBigDecimal("debit_balance"),rs.getBigDecimal("credit_balance")), asOf);
    }

    public List<TrialBalanceLine> postClosingTrialBalance(LocalDate asOf) {
        return jdbc.query("SELECT * FROM public.bb_s4_post_closing_trial_balance(?)",
            (rs,n) -> new TrialBalanceLine(rs.getLong("account_id"),rs.getLong("account_number"),
                rs.getString("account_name"),rs.getString("category"),rs.getString("statement"),
                rs.getBigDecimal("debit_balance"),rs.getBigDecimal("credit_balance")), asOf);
    }

    public boolean hasOpenTemporaryBalances(LocalDate asOf) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
            SELECT EXISTS (
                SELECT 1 FROM public.bb_s4_account_balances(?)
                WHERE (category IN ('Revenue','Expense') OR
                       (category='Equity' AND statement='RE' AND normal_side='DEBIT'))
                  AND debit_positive_balance <> 0
            )
            """,Boolean.class,asOf));
    }

    public List<IncomeStatementLine> incomeStatement(LocalDate from,LocalDate to) {
        return jdbc.query("SELECT * FROM public.bb_s4_income_statement(?,?)",
            (rs,n) -> new IncomeStatementLine(rs.getLong("account_id"),rs.getLong("account_number"),
                rs.getString("account_name"),rs.getString("category"),
                rs.getBigDecimal("period_amount")), from,to);
    }

    public List<BalanceSheetLine> balanceSheet(LocalDate asOf) {
        return jdbc.query("SELECT * FROM public.bb_s4_balance_sheet(?) ORDER BY section, account_number NULLS LAST",
            (rs,n) -> new BalanceSheetLine(rs.getString("section"),
                (Long)rs.getObject("account_id"),(Long)rs.getObject("account_number"),
                rs.getString("account_name"),rs.getBigDecimal("amount")), asOf);
    }

    public RetainedEarnings retainedEarnings(LocalDate from,LocalDate to) {
        return jdbc.queryForObject("SELECT * FROM public.bb_s4_retained_earnings(?,?)",
            (rs,n) -> new RetainedEarnings(rs.getBigDecimal("beginning_retained_earnings"),
                rs.getBigDecimal("period_revenue"),rs.getBigDecimal("period_expenses"),
                rs.getBigDecimal("net_income"),rs.getBigDecimal("period_dividends"),
                rs.getBigDecimal("direct_re_change"),rs.getBigDecimal("ending_retained_earnings")),from,to);
    }

    public FinancialSummary summary(LocalDate from,LocalDate to) {
        return jdbc.queryForObject("SELECT * FROM public.bb_s4_financial_summary(?,?)",
            (rs,n) -> new FinancialSummary(rs.getObject("report_from",LocalDate.class),
                rs.getObject("report_to",LocalDate.class),rs.getBigDecimal("trial_debits"),
                rs.getBigDecimal("trial_credits"),rs.getBigDecimal("trial_difference"),
                rs.getBigDecimal("revenue"),rs.getBigDecimal("expenses"),
                rs.getBigDecimal("net_income"),rs.getBigDecimal("beginning_retained_earnings"),
                rs.getBigDecimal("dividends"),rs.getBigDecimal("ending_retained_earnings"),
                rs.getBigDecimal("assets"),rs.getBigDecimal("liabilities"),
                rs.getBigDecimal("equity"),rs.getBigDecimal("balance_sheet_difference"),
                rs.getBoolean("is_trial_balanced"),rs.getBoolean("is_balance_sheet_balanced")),from,to);
    }

}
