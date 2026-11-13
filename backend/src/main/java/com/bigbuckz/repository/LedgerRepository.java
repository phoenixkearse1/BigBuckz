package com.bigbuckz.repository;

import com.bigbuckz.dto.LedgerEntryResponse;
import com.bigbuckz.dto.LedgerAccountResponse;
import java.math.BigDecimal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

@Repository
public class LedgerRepository {
    private final JdbcTemplate jdbc;
    public LedgerRepository(JdbcTemplate jdbc){this.jdbc=jdbc;}

    private static LedgerEntryResponse map(ResultSet rs,int n) throws SQLException {
        return new LedgerEntryResponse(
            rs.getLong("ledger_entry_id"),rs.getLong("account_id"),
            rs.getLong("account_number"),rs.getString("account_name"),
            rs.getLong("post_reference"),rs.getLong("journal_entry_line_id"),
            rs.getObject("transaction_date",LocalDate.class),
            rs.getString("description"),rs.getBigDecimal("debit"),
            rs.getBigDecimal("credit"),rs.getObject("posted_at",OffsetDateTime.class),
            rs.getBigDecimal("posted_running_balance"));
    }

    /** The view computes running balances before the outer date filter. */
    public List<LedgerEntryResponse> findAccountLedger(
            long accountId,LocalDate from,LocalDate to,int limit) {
        return jdbc.query("""
            SELECT * FROM public.v_bb_s3_ledger
            WHERE account_id=? AND (? IS NULL OR transaction_date>=?)
              AND (? IS NULL OR transaction_date<=?)
            ORDER BY transaction_date,post_reference,ledger_entry_id LIMIT ?
            """,LedgerRepository::map,accountId,from,from,to,to,Math.max(1,Math.min(limit,1000)));
    }

    public List<LedgerEntryResponse> findByJournal(long journalId) {
        return jdbc.query("""
            SELECT * FROM public.v_bb_s3_ledger
            WHERE post_reference=? ORDER BY ledger_entry_id
            """,LedgerRepository::map,journalId);
    }

    public LedgerAccountResponse findAccount(long accountId) {
        var rows = jdbc.query("""
            SELECT id,account_number,account_name,normal_side,initial_balance
            FROM public.accounts WHERE id=?
            """, (rs, n) -> new LedgerAccountResponse(rs.getLong("id"),rs.getLong("account_number"),
                rs.getString("account_name"),rs.getString("normal_side"),rs.getBigDecimal("initial_balance")),accountId);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    /** The view calculates movement over all postings before search, date filtering and pagination. */
    public List<LedgerEntryResponse> searchAccountLedger(long accountId, LocalDate from, LocalDate to,
            String accountName, BigDecimal amount, int limit, int offset) {
        return jdbc.query("""
            SELECT * FROM public.v_bb_s3_ledger
            WHERE account_id=? AND (CAST(? AS date) IS NULL OR transaction_date>=?)
              AND (CAST(? AS date) IS NULL OR transaction_date<=?)
              AND (CAST(? AS text) IS NULL OR position(lower(?) in lower(account_name))>0)
              AND (CAST(? AS numeric) IS NULL OR debit=? OR credit=?)
            ORDER BY transaction_date,post_reference,ledger_entry_id LIMIT ? OFFSET ?
            """, LedgerRepository::map,accountId,from,from,to,to,accountName,accountName,
            amount,amount,amount,limit,offset);
    }
}
