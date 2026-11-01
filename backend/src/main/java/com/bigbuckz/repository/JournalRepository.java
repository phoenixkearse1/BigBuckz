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
        if(request==null || request.description()==null || request.description().isBlank())
            throw new IllegalArgumentException("Description required");
        Long id=jdbc.queryForObject("""
            INSERT INTO public.journal_entries(entry_date,description,created_by_user_id)
            VALUES(COALESCE(?,CURRENT_DATE),?,?) RETURNING id
            """,Long.class,request.entryDate(),request.description().trim(),creatorId);
        return java.util.Objects.requireNonNull(id);
    }

    public JournalResponse findById(long id) {
        var rows=jdbc.query("SELECT * FROM public.v_bb_s3_journal_totals WHERE journal_entry_id=?",
            JournalRepository::map,id);
        return rows.isEmpty()?null:rows.getFirst();
    }

    public List<JournalResponse> findAll(String status,LocalDate from,LocalDate to,int limit) {
        return jdbc.query("""
            SELECT * FROM public.v_bb_s3_journal_totals
            WHERE (? IS NULL OR status=?) AND (? IS NULL OR entry_date>=?)
              AND (? IS NULL OR entry_date<=?)
            ORDER BY entry_date DESC,journal_entry_id DESC LIMIT ?
            """,JournalRepository::map,status,status,from,from,to,to,Math.max(1,Math.min(limit,500)));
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
