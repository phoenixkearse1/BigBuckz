package com.bigbuckz.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public class JournalNotificationRepository {
    private final JdbcTemplate jdbc;
    public JournalNotificationRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public record Event(long id, long journalId) {}

    public List<Long> candidates(int limit) {
        return jdbc.query("""
            SELECT id FROM public.journal_notification_outbox WHERE processed_at IS NULL AND event_type='SUBMITTED'
            ORDER BY (last_error IS NOT NULL),created_at,id LIMIT ?
            """,(rs,n) -> rs.getLong("id"),limit);
    }

    public Event lock(long id) {
        var rows = jdbc.query("""
            SELECT id,journal_entry_id FROM public.journal_notification_outbox
            WHERE id=? AND processed_at IS NULL AND event_type='SUBMITTED' FOR UPDATE SKIP LOCKED
            """,(rs,n) -> new Event(rs.getLong("id"),rs.getLong("journal_entry_id")),id);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    public void processed(long id) {
        jdbc.update("UPDATE public.journal_notification_outbox SET processed_at=now(),last_error=NULL WHERE id=?",id);
    }

    public void failed(long id, String safeCode) {
        jdbc.update("UPDATE public.journal_notification_outbox SET last_error=? WHERE id=?",safeCode,id);
    }
}
