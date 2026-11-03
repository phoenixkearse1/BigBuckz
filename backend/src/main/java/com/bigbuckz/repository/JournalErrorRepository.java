package com.bigbuckz.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JournalErrorRepository {
    private final JdbcTemplate jdbc;

    public JournalErrorRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public String findMessage(String code) {
        var messages = jdbc.query("SELECT message FROM public.journal_error_messages WHERE error_code=? AND active=true",
            (rs, n) -> rs.getString("message"), code);
        return messages.isEmpty() ? null : messages.getFirst();
    }
}
