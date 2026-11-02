package com.bigbuckz.service;

import com.bigbuckz.model.User;
import com.bigbuckz.repository.EmailLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class JournalNotificationDeliveryService {
    private final EmailService email;
    private final EmailLogRepository logs;
    public JournalNotificationDeliveryService(EmailService email, EmailLogRepository logs) {
        this.email = email; this.logs = logs;
    }

    /** Per-recipient commits preserve successes when a later recipient fails. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean deliver(long eventId, long journalId, User recipient) {
        String type = "JRN_SUBMITTED_" + eventId;
        if (logs.existsByUserIdAndEmailTypeAndDeliveryStatus(recipient.getId(),type,"SENT")) return true;
        if (recipient.getEmail() == null || recipient.getEmail().isBlank()) return false;
        try { new jakarta.mail.internet.InternetAddress(recipient.getEmail(),true).validate(); }
        catch (jakarta.mail.internet.AddressException ex) { return false; }
        try {
            // Stable content and key allow provider retries even when the journal later changes.
            email.sendEmail(recipient,type,recipient.getEmail(),"BigBuckz journal #" + journalId + " submitted",
                "Journal #" + journalId + " was submitted for approval. Open BigBuckz to view its current details and status.",
                "journal-submission/" + eventId + "/manager/" + recipient.getId());
            return true;
        } catch (IllegalStateException ex) {
            // EmailService records FAILED; return normally so that failure log can commit.
            return false;
        }
    }
}
