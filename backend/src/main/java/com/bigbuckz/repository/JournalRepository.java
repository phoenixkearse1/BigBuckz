package com.bigbuckz.repository;

import com.bigbuckz.dto.JournalCreateRequest;
import com.bigbuckz.dto.JournalResponse;
import com.bigbuckz.dto.ClosingSuggestion;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.ArrayList;

/** Persistence only. Services must enforce authorization and @Transactional boundaries. */
@Repository
public class JournalRepository {
    private final JdbcTemplate jdbc;
    public JournalRepository(JdbcTemplate jdbc) { this.jdbc=jdbc; }

    private static JournalResponse map(ResultSet rs,int n) throws SQLException {
        return new JournalResponse(
            rs.getLong("journal_entry_id"),rs.getObject("entry_date",LocalDate.class),
            rs.getString("description"),rs.getString("status"),rs.getLong("created_by_user_id"),
            (Long)rs.getObject("reviewed_by_user_id"),rs.getString("rejection_comment"),
            rs.getObject("submitted_at",OffsetDateTime.class),
            rs.getObject("reviewed_at",OffsetDateTime.class),
            rs.getObject("posted_at",OffsetDateTime.class),
            rs.getLong("line_count"),rs.getBigDecimal("total_debits"),
            rs.getBigDecimal("total_credits"),rs.getBoolean("is_balanced"));
    }

    public long createDraft(JournalCreateRequest request,long creatorId) {
        if(request==null)
            throw new IllegalArgumentException("Request required");
        Long id=jdbc.queryForObject("""
            INSERT INTO public.journal_entries(entry_date,description,created_by_user_id)
            VALUES(COALESCE(?,CURRENT_DATE),?,?) RETURNING id
            """,Long.class,request.entryDate(),normalizeDescription(request.description()),creatorId);
        return java.util.Objects.requireNonNull(id);
    }

    public void markClosing(long id) {
        jdbc.update("INSERT INTO public.bb_s4_closing_journals(journal_id,classification_reason) VALUES (?,?)",
            id,"Closing journal identified by its author");
    }

    public boolean isClosing(long id) {
        Boolean available = jdbc.queryForObject("SELECT to_regclass('public.bb_s4_closing_journals') IS NOT NULL", Boolean.class);
        if (!Boolean.TRUE.equals(available)) return false;
        return Boolean.TRUE.equals(jdbc.queryForObject(
            "SELECT EXISTS(SELECT 1 FROM public.bb_s4_closing_journals WHERE journal_id=?)",Boolean.class,id));
    }

    public int removeClosingDraftMarker(long id) {
        return jdbc.update("""
            DELETE FROM public.bb_s4_closing_journals c
            WHERE c.journal_id=? AND EXISTS
              (SELECT 1 FROM public.journal_entries j WHERE j.id=c.journal_id AND j.status='DRAFT')
            """,id);
    }

    public List<ClosingSuggestion> closingSuggestions(LocalDate asOf) {
        return jdbc.query("""
            SELECT account_id, CASE WHEN debit_positive_balance > 0 THEN 'CREDIT' ELSE 'DEBIT' END AS side,
                   abs(debit_positive_balance) AS amount
            FROM public.bb_s4_account_balances(?)
            WHERE (category IN ('Revenue','Expense') OR
                   (category='Equity' AND statement='RE' AND normal_side='DEBIT'))
              AND debit_positive_balance <> 0
            ORDER BY account_number, account_id
            """, (rs,n) -> new ClosingSuggestion(rs.getLong("account_id"),rs.getString("side"),
                    rs.getBigDecimal("amount")),asOf);
    }

    /** Serialize app-driven approvals so a closing validation sees earlier postings. */
    public void lockPosting() {
        jdbc.query("SELECT pg_advisory_xact_lock(1111643722, 4356)",rs -> {});
    }

    public void lockClosingAccounts(long journalId) {
        jdbc.query("""
            SELECT a.id FROM public.accounts a
            JOIN public.journal_entry_lines l ON l.account_id=a.id
            WHERE l.journal_entry_id=? ORDER BY a.id FOR UPDATE OF a
            """, rs -> {}, journalId);
    }

    public boolean closingLinesMatchBalances(long journalId, LocalDate asOf) {
        Boolean valid = jdbc.queryForObject("""
            WITH balances AS (
              SELECT b.*, (b.category IN ('Revenue','Expense') OR
                  (b.category='Equity' AND b.statement='RE' AND b.normal_side='DEBIT')) AS temporary,
                  (b.category='Equity' AND b.statement='RE' AND b.normal_side='CREDIT') AS retained
              FROM public.bb_s4_account_balances(?) b
            ), movements AS (
              SELECT account_id, count(*) AS line_count,
                     sum(CASE WHEN side='DEBIT' THEN amount ELSE -amount END) AS movement
              FROM public.journal_entry_lines WHERE journal_entry_id=? GROUP BY account_id
            )
            SELECT EXISTS (SELECT 1 FROM balances WHERE temporary AND debit_positive_balance <> 0)
              AND NOT EXISTS (
                SELECT 1 FROM balances b LEFT JOIN movements m ON m.account_id=b.account_id
                WHERE b.temporary AND b.debit_positive_balance + coalesce(m.movement,0) <> 0
              )
              AND NOT EXISTS (
                SELECT 1 FROM movements m LEFT JOIN balances b ON b.account_id=m.account_id
                WHERE b.account_id IS NULL OR m.line_count <> 1
                   OR NOT (b.temporary OR b.retained)
                   OR (b.temporary AND b.debit_positive_balance = 0)
              )
                        """,Boolean.class,asOf,journalId);
        return Boolean.TRUE.equals(valid);
    }

    /** Creates an adjusting journal in the SAME Sprint 3 journal tables.
     * The database requires entry_kind at insert time; normal createDraft stays STANDARD.
     * Caller must supply the authenticated principal's id and open a service transaction.
     */
    public long createAdjustingDraft(JournalCreateRequest request,long creatorId) {
        if(request==null) throw new IllegalArgumentException("Request required");
        Long id=jdbc.queryForObject("""
            INSERT INTO public.journal_entries(entry_date,description,created_by_user_id,entry_kind)
            VALUES(COALESCE(?,CURRENT_DATE),?,?,'ADJUSTING') RETURNING id
            """,Long.class,request.entryDate(),normalizeDescription(request.description()),creatorId);
        return java.util.Objects.requireNonNull(id);
    }

    /** Adjustment-only register; never mixes standard journals into Sprint 4 screens. */
    public List<JournalResponse> searchAdjusting(String status,LocalDate from,LocalDate to,
            String accountName,java.math.BigDecimal amount,int limit,int offset) {
        return jdbc.query("""
            SELECT j.* FROM public.v_bb_s4_adjusting_journals j
            WHERE (CAST(? AS text) IS NULL OR j.status=?)
              AND (CAST(? AS date) IS NULL OR j.entry_date>=?)
              AND (CAST(? AS date) IS NULL OR j.entry_date<=?)
              AND (CAST(? AS text) IS NULL OR EXISTS (
                SELECT 1 FROM public.journal_entry_lines l
                JOIN public.accounts a ON a.id=l.account_id
                WHERE l.journal_entry_id=j.journal_entry_id
                  AND position(lower(?) in lower(a.account_name))>0))
              AND (CAST(? AS numeric) IS NULL OR EXISTS (
                SELECT 1 FROM public.journal_entry_lines l
                WHERE l.journal_entry_id=j.journal_entry_id AND l.amount=?))
            ORDER BY j.entry_date DESC,j.journal_entry_id DESC LIMIT ? OFFSET ?
            """,JournalRepository::map,status,status,from,from,to,to,
            accountName,accountName,amount,amount,limit,offset);
    }

    public static String normalizeDescription(String description) {
        return description == null || description.isBlank() ? null : description.trim();
    }

    public JournalResponse findById(long id) {
        var rows=jdbc.query("SELECT * FROM public.v_bb_s3_journal_totals WHERE journal_entry_id=?",
            JournalRepository::map,id);
        return rows.isEmpty()?null:rows.getFirst();
    }

    /** Read the immutable persisted kind without changing the Sprint 3 total projection. */
    public String findEntryKind(long id) {
        var kinds = jdbc.query("SELECT entry_kind FROM public.journal_entries WHERE id=?",
            (rs, row) -> rs.getString("entry_kind"), id);
        return kinds.isEmpty() ? null : kinds.getFirst();
    }

    public List<JournalResponse> findAll(String status,LocalDate from,LocalDate to,int limit) {
        return jdbc.query("""
            SELECT * FROM public.v_bb_s3_journal_totals
            WHERE (? IS NULL OR status=?) AND (? IS NULL OR entry_date>=?)
              AND (? IS NULL OR entry_date<=?)
            ORDER BY entry_date DESC,journal_entry_id DESC LIMIT ?
            """,JournalRepository::map,status,status,from,from,to,to,Math.max(1,Math.min(limit,500)));
    }

    /** Lock the header before checking ownership/status and editing its lines. */
    public boolean lock(long id) {
        return !jdbc.query("SELECT id FROM public.journal_entries WHERE id=? FOR UPDATE",
            (rs, n) -> rs.getLong("id"), id).isEmpty();
    }

    public List<JournalResponse> search(String status, LocalDate from, LocalDate to,
                                        String accountName, java.math.BigDecimal amount, int limit) {
        return search(status, from, to, accountName, amount, limit, 0);
    }

    public List<JournalResponse> search(String status, LocalDate from, LocalDate to,
                                        String accountName, java.math.BigDecimal amount, int limit, int offset) {
        // Cast nullable parameters explicitly so PostgreSQL can infer their SQL types.
        return jdbc.query("""
            SELECT j.* FROM public.v_bb_s3_journal_totals j
            WHERE (CAST(? AS text) IS NULL OR j.status=?)
              AND (CAST(? AS date) IS NULL OR j.entry_date>=?)
              AND (CAST(? AS date) IS NULL OR j.entry_date<=?)
              AND (CAST(? AS text) IS NULL OR EXISTS (
                SELECT 1 FROM public.journal_entry_lines l JOIN public.accounts a ON a.id=l.account_id
                WHERE l.journal_entry_id=j.journal_entry_id AND position(lower(?) in lower(a.account_name))>0))
              AND (CAST(? AS numeric) IS NULL OR EXISTS (
                SELECT 1 FROM public.journal_entry_lines l
                WHERE l.journal_entry_id=j.journal_entry_id AND l.amount=?))
            ORDER BY j.entry_date DESC,j.journal_entry_id DESC LIMIT ? OFFSET ?
            """, JournalRepository::map, status,status,from,from,to,to,
            accountName,accountName,amount,amount,limit,offset);
    }

    /**
     * One batch lookup for the journal register. Each entry can reference several
     * debit and credit accounts, so never display only the first account.
     */
    public Map<Long, Map<String, List<String>>> findAccountSummaries(List<Long> ids) {
        Map<Long, Map<String, List<String>>> result = new LinkedHashMap<>();
        if (ids.isEmpty()) return result;
        String placeholders = String.join(",", java.util.Collections.nCopies(ids.size(), "?"));
        jdbc.query(("""
            SELECT l.journal_entry_id, l.side, a.account_number, a.account_name
            FROM public.journal_entry_lines l
            JOIN public.accounts a ON a.id = l.account_id
            WHERE l.journal_entry_id IN (%s)
            GROUP BY l.journal_entry_id, l.side, a.account_number, a.account_name
            ORDER BY l.journal_entry_id, l.side, a.account_number, a.account_name
            """).formatted(placeholders), rs -> {
                long id = rs.getLong("journal_entry_id");
                String side = rs.getString("side");
                String display = rs.getString("account_number") + " — " + rs.getString("account_name");
                Map<String, List<String>> groups = result.computeIfAbsent(id, ignored -> {
                    Map<String, List<String>> map = new LinkedHashMap<>();
                    map.put("DEBIT", new ArrayList<>());
                    map.put("CREDIT", new ArrayList<>());
                    return map;
                });
                groups.computeIfAbsent(side, ignored -> new ArrayList<>()).add(display);
            }, ids.toArray());
        return result;
    }

    public List<JournalResponse> findPending(int limit) {
        return jdbc.query("""
            SELECT * FROM public.v_bb_s3_pending_journals
            ORDER BY entry_date,journal_entry_id LIMIT ?
            """,JournalRepository::map,Math.max(1,Math.min(limit,500)));
    }

    public int updateDraft(long id,LocalDate date,String description) {
        return jdbc.update("""
            UPDATE public.journal_entries SET entry_date=?,description=?
            WHERE id=? AND status='DRAFT'
            """,date,description,id);
    }

    public boolean hasDeletionDependencies(long id) {
        Boolean result = jdbc.queryForObject("""
            SELECT EXISTS (
                SELECT 1 FROM public.journal_source_documents WHERE journal_entry_id=?
                UNION ALL
                SELECT 1 FROM public.journal_notification_outbox WHERE journal_entry_id=?
                UNION ALL
                SELECT 1 FROM public.ledger_entries WHERE journal_entry_id=?
            )
            """, Boolean.class, id, id, id);
        return Boolean.TRUE.equals(result);
    }

    public int deleteDraftLines(long id) {
        return jdbc.update("""
            DELETE FROM public.journal_entry_lines
            WHERE journal_entry_id=? AND EXISTS (
                SELECT 1 FROM public.journal_entries
                WHERE id=? AND status='DRAFT')
            """, id, id);
    }

    public int deleteDraft(long id) {
        return jdbc.update("DELETE FROM public.journal_entries WHERE id=? AND status='DRAFT'", id);
    }

    /** Checked inside the locked journal transaction, before submission or approval. */
    public boolean hasSourceDocuments(long id) {
        Boolean found = jdbc.queryForObject("""
            SELECT EXISTS(
                SELECT 1 FROM public.journal_source_documents
                WHERE journal_entry_id = ? AND file_size_bytes > 0
                  AND storage_object_path IS NOT NULL
            )
            """, Boolean.class, id);
        return Boolean.TRUE.equals(found);
    }

    public int submit(long id) {
        return jdbc.update("""
            UPDATE public.journal_entries SET status='PENDING'
            WHERE id=? AND status IN ('DRAFT','REJECTED')
            """,id);
    }

    public int approve(long id,long managerId) {
        return jdbc.update("""
            UPDATE public.journal_entries SET status='APPROVED',reviewed_by_user_id=?
            WHERE id=? AND status='PENDING'
            """,managerId,id);
    }

    public int reject(long id,long managerId,String reason) {
        if(reason==null || reason.isBlank())
            throw new IllegalArgumentException("Rejection reason required");
        return jdbc.update("""
            UPDATE public.journal_entries
            SET status='REJECTED',reviewed_by_user_id=?,rejection_comment=?
            WHERE id=? AND status='PENDING'
            """,managerId,reason.trim(),id);
    }

    /** Call inside a Spring transaction; SET LOCAL affects only that transaction. */
    public void setAuditActor(long userId) {
        jdbc.queryForObject("SELECT set_config('app.user_id', ?, true)",
            String.class,Long.toString(userId));
    }
}
