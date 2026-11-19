package com.bigbuckz.repository;

import com.bigbuckz.dto.JournalCreateRequest;
import com.bigbuckz.dto.JournalResponse;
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
