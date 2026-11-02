package com.bigbuckz.repository;

import com.bigbuckz.dto.JournalLineRequest;
import com.bigbuckz.dto.JournalLineResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

@Repository
public class JournalLineRepository {
    private final JdbcTemplate jdbc;
    public JournalLineRepository(JdbcTemplate jdbc){this.jdbc=jdbc;}

    private static JournalLineResponse map(ResultSet rs,int n) throws SQLException {
        return new JournalLineResponse(rs.getLong("id"),rs.getLong("journal_entry_id"),
            rs.getInt("line_number"),rs.getLong("account_id"),
            rs.getString("side"),rs.getBigDecimal("amount"),rs.getString("description"));
    }

    public JournalLineResponse addLine(long journalId,JournalLineRequest line) {
        validate(line);
        Long id=jdbc.queryForObject("""
            INSERT INTO public.journal_entry_lines
            (journal_entry_id,line_number,account_id,side,amount,description)
            VALUES(?,?,?,?,?,?) RETURNING id
            """,Long.class,journalId,line.lineNumber(),line.accountId(),
            line.side().toUpperCase(Locale.ROOT),line.amount(),line.description());
        return findLine(Objects.requireNonNull(id));
    }

    public JournalLineResponse findLine(long id) {
        var rows=jdbc.query("""
            SELECT id,journal_entry_id,line_number,account_id,side,amount,description
            FROM public.journal_entry_lines WHERE id=?
            """,JournalLineRepository::map,id);
        return rows.isEmpty()?null:rows.getFirst();
    }

    public List<JournalLineResponse> findByJournal(long journalId) {
        return jdbc.query("""
            SELECT id,journal_entry_id,line_number,account_id,side,amount,description
            FROM public.journal_entry_lines WHERE journal_entry_id=?
            ORDER BY CASE WHEN side='DEBIT' THEN 0 ELSE 1 END,line_number,id
            """,JournalLineRepository::map,journalId);
    }

    public int deleteLine(long journalId,long lineId) {
        return jdbc.update("""
            DELETE FROM public.journal_entry_lines
            WHERE id=? AND journal_entry_id=?
            """,lineId,journalId);
    }

    public int resetDraft(long journalId) {
        return jdbc.update("DELETE FROM public.journal_entry_lines WHERE journal_entry_id=?", journalId);
    }

    public int updateLine(long journalId,long lineId,JournalLineRequest line) {
        validate(line);
        return jdbc.update("""
            UPDATE public.journal_entry_lines
            SET line_number=?,account_id=?,side=?,amount=?,description=?
            WHERE id=? AND journal_entry_id=?
            """,line.lineNumber(),line.accountId(),line.side().toUpperCase(Locale.ROOT),
                 line.amount(),line.description(),lineId,journalId);
    }

    private static void validate(JournalLineRequest l) {
        if(l==null || l.lineNumber()<1 || l.accountId()==null ||
           l.side()==null || !(l.side().equalsIgnoreCase("DEBIT") || l.side().equalsIgnoreCase("CREDIT")) ||
           l.amount()==null || l.amount().signum()<=0 || l.amount().scale()>2)
            throw new IllegalArgumentException("Valid line number, account, side, and positive two-decimal amount required");
    }
}
