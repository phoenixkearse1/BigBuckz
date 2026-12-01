package com.bigbuckz.repository;

import com.bigbuckz.dto.JournalAttachmentResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;

@Repository
public class JournalAttachmentRepository {
    private final JdbcTemplate jdbc;
    public JournalAttachmentRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public record StoredAttachment(JournalAttachmentResponse metadata, String bucket, String path) {}

    private static StoredAttachment map(ResultSet rs, int row) throws SQLException {
        return new StoredAttachment(new JournalAttachmentResponse(rs.getLong("id"),rs.getLong("journal_entry_id"),
            rs.getString("original_filename"),rs.getString("mime_type"),(Long)rs.getObject("file_size_bytes"),
            rs.getLong("uploaded_by_user_id"),rs.getObject("uploaded_at",OffsetDateTime.class)),
            rs.getString("storage_bucket"),rs.getString("storage_object_path"));
    }

    public List<JournalAttachmentResponse> list(long journalId) {
        return jdbc.query("SELECT * FROM public.journal_source_documents WHERE journal_entry_id=? ORDER BY uploaded_at,id",
            JournalAttachmentRepository::map,journalId).stream().map(StoredAttachment::metadata).toList();
    }

    public StoredAttachment find(long journalId, long attachmentId) {
        var rows = jdbc.query("SELECT * FROM public.journal_source_documents WHERE journal_entry_id=? AND id=?",
            JournalAttachmentRepository::map,journalId,attachmentId);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    public int delete(long journalId,long attachmentId) {
        return jdbc.update("DELETE FROM public.journal_source_documents WHERE journal_entry_id=? AND id=?",journalId,attachmentId);
    }

    public JournalAttachmentResponse insert(long journalId, String filename, String mime, String path, long size, long actor) {
        return jdbc.queryForObject("""
            INSERT INTO public.journal_source_documents(journal_entry_id,original_filename,mime_type,
                storage_bucket,storage_object_path,file_size_bytes,uploaded_by_user_id)
            VALUES(?,?,?,'journal-source-documents',?,?,?) RETURNING *
            """,(rs,n) -> map(rs,n).metadata(),journalId,filename,mime,path,size,actor);
    }
}
