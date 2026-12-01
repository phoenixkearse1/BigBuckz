package com.bigbuckz.service;

import com.bigbuckz.dto.JournalAttachmentResponse;
import com.bigbuckz.exception.JournalOperationException;
import com.bigbuckz.model.User;
import com.bigbuckz.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class JournalAttachmentService {
    private static final Logger log = LoggerFactory.getLogger(JournalAttachmentService.class);
    private final JournalRepository journals;
    private final JournalAttachmentRepository attachments;
    private final UserRepository users;
    private final JournalDocumentValidator validator;
    private final JournalDocumentStorageService storage;

    public JournalAttachmentService(JournalRepository journals, JournalAttachmentRepository attachments,
        UserRepository users, JournalDocumentValidator validator, JournalDocumentStorageService storage) {
        this.journals = journals; this.attachments = attachments; this.users = users;
        this.validator = validator; this.storage = storage;
    }

    public List<JournalAttachmentResponse> list(String username, long journalId) {
        actor(username,false);
        required(journalId);
        return attachments.list(journalId);
    }

    @Transactional
    public JournalAttachmentResponse upload(String username, long journalId, MultipartFile file) {
        User user = actor(username,true);
        if (!journals.lock(journalId)) throw failure(HttpStatus.NOT_FOUND,"NOT_FOUND");
        var journal = required(journalId);
        if (!user.getId().equals(journal.createdByUserId())) throw failure(HttpStatus.FORBIDDEN,"FORBIDDEN");
        if (!Set.of("DRAFT","REJECTED").contains(journal.status())) throw failure(HttpStatus.CONFLICT,"JRN004");
        var document = validator.validate(file);
        String path = "journals/" + journalId + "/" + UUID.randomUUID() + "." + document.extension();
        if (!TransactionSynchronizationManager.isSynchronizationActive())
            throw new IllegalStateException("Attachment uploads require an active transaction.");
        // Register before upload: an HTTP timeout can occur after storage persisted the object.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    try { storage.delete(path); }
                    catch (RuntimeException ex) {
                        log.error("Attachment rollback cleanup needs retry for generated object {}",path);
                    }
                } else if (status == STATUS_UNKNOWN) {
                    log.error("Attachment transaction outcome unknown; reconcile generated object {}",path);
                }
            }
        });
        journals.setAuditActor(user.getId());
        storage.upload(path,document.mime(),document.bytes());
        return attachments.insert(journalId,document.filename(),document.mime(),path,document.bytes().length,user.getId());
    }

    @Transactional
    public void delete(String username,long journalId,long attachmentId) {
        User user=actor(username,true);
        if (!journals.lock(journalId)) throw failure(HttpStatus.NOT_FOUND,"NOT_FOUND");
        var journal=required(journalId);
        if (!user.getId().equals(journal.createdByUserId())) throw failure(HttpStatus.FORBIDDEN,"FORBIDDEN");
        if (!"DRAFT".equals(journal.status())) throw failure(HttpStatus.CONFLICT,"JRN004");
        var record=attachments.find(journalId,attachmentId);
        if (record==null) throw failure(HttpStatus.NOT_FOUND,"NOT_FOUND");
        if (!"journal-source-documents".equals(record.bucket()) || record.path()==null ||
            !record.path().startsWith("journals/"+journalId+"/")) throw failure(HttpStatus.SERVICE_UNAVAILABLE,"STORAGE_UNAVAILABLE");
        if (!TransactionSynchronizationManager.isSynchronizationActive())
            throw new IllegalStateException("Attachment removal requires a transaction.");
        journals.setAuditActor(user.getId());
        if (attachments.delete(journalId,attachmentId)!=1) throw failure(HttpStatus.NOT_FOUND,"NOT_FOUND");
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() {
                try { storage.delete(record.path()); }
                catch (RuntimeException ex) { log.error("Draft attachment cleanup requires retry for {}",record.path()); }
            }
        });
    }

    public record Download(JournalAttachmentResponse metadata, byte[] bytes) {}

    public Download download(String username, long journalId, long attachmentId) {
        actor(username,false);
        required(journalId);
        var record = attachments.find(journalId,attachmentId);
        if (record == null) throw failure(HttpStatus.NOT_FOUND,"NOT_FOUND");
        if (!"journal-source-documents".equals(record.bucket()) || record.path() == null
            || !record.path().startsWith("journals/" + journalId + "/"))
            throw failure(HttpStatus.SERVICE_UNAVAILABLE,"STORAGE_UNAVAILABLE");
        byte[] bytes = storage.download(record.path());
        Long size = record.metadata().fileSizeBytes();
        if (bytes.length == 0 || bytes.length > JournalDocumentValidator.MAX_BYTES || (size != null && size != bytes.length))
            throw failure(HttpStatus.SERVICE_UNAVAILABLE,"STORAGE_UNAVAILABLE");
        return new Download(record.metadata(),bytes);
    }

    private com.bigbuckz.dto.JournalResponse required(long id) {
        var journal = journals.findById(id);
        if (journal == null) throw failure(HttpStatus.NOT_FOUND,"NOT_FOUND");
        return journal;
    }

    private User actor(String username, boolean write) {
        User user = username == null ? null : users.findByUsername(username).orElse(null);
        if (user == null || user.getRole() == null || user.getRole().getName() == null
            || !(write ? Set.of("MANAGER","ACCOUNTANT") : Set.of("ADMIN","MANAGER","ACCOUNTANT"))
                .contains(user.getRole().getName().toUpperCase(Locale.ROOT)))
            throw failure(HttpStatus.FORBIDDEN,"FORBIDDEN");
        return user;
    }

    private JournalOperationException failure(HttpStatus status, String code) {
        return new JournalOperationException(status,code);
    }
}
