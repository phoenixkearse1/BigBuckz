package com.bigbuckz.repository;

import com.bigbuckz.dto.Sprint4FinancialReportDtos.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.time.LocalDate;
import java.util.List;

/** Phoenix-owned database-to-backend layer for Sprint 4.
 * Jaymin may add services/controllers/permissions/email/export over this contract.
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

    /** Dedicated adjustments register, distinct from regular Sprint 3 journals. */
    public List<AdjustingJournalRow> adjustingJournals(String status,LocalDate from,LocalDate to,int limit) {
        if (limit < 1 || limit > 500) throw new IllegalArgumentException("limit must be 1..500");
        return jdbc.query("""
            SELECT journal_entry_id,entry_date,description,status,created_by_user_id,
                   line_count,total_debits,total_credits,is_balanced
            FROM public.v_bb_s4_adjusting_journals
            WHERE (CAST(? AS text) IS NULL OR status=?)
              AND (CAST(? AS date) IS NULL OR entry_date>=?)
              AND (CAST(? AS date) IS NULL OR entry_date<=?)
            ORDER BY entry_date DESC,journal_entry_id DESC LIMIT ?
            """,(rs,n) -> new AdjustingJournalRow(rs.getLong("journal_entry_id"),
                rs.getObject("entry_date",LocalDate.class),rs.getString("description"),
                rs.getString("status"),rs.getLong("created_by_user_id"),
                rs.getLong("line_count"),rs.getBigDecimal("total_debits"),
                rs.getBigDecimal("total_credits"),rs.getBoolean("is_balanced")),
                status,status,from,from,to,to,limit);
    }

    /** New adjusting entries must be created with entry_kind=ADJUSTING at INSERT time,
     * since this protects the distinction after submission. Transaction boundary belongs
     * to Jaymin's service. Existing JournalRepository.createDraft() still creates STANDARD.
     */
    public long createAdjustingDraft(LocalDate entryDate,String description,long creatorUserId) {
        Long id = jdbc.queryForObject("""
            INSERT INTO public.journal_entries(entry_date,description,created_by_user_id,entry_kind)
            VALUES(COALESCE(?,CURRENT_DATE),?,?, 'ADJUSTING') RETURNING id
            """,Long.class,entryDate,description,creatorUserId);
        return java.util.Objects.requireNonNull(id);
    }
}
