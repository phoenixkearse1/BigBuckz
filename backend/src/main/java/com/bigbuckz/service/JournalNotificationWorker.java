package com.bigbuckz.service;

import com.bigbuckz.repository.JournalNotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.journal-notifications.enabled", havingValue = "true")
public class JournalNotificationWorker {
    private static final Logger log = LoggerFactory.getLogger(JournalNotificationWorker.class);
    private final JournalNotificationRepository outbox;
    private final JournalNotificationProcessor processor;
    public JournalNotificationWorker(JournalNotificationRepository outbox, JournalNotificationProcessor processor) {
        this.outbox = outbox; this.processor = processor;
    }

    @Scheduled(fixedDelayString = "${app.journal-notifications.delay-ms:60000}", initialDelayString = "${app.journal-notifications.delay-ms:60000}")
    public void poll() {
        // Each candidate is attempted at most once per poll, including failed events.
        for (long id : outbox.candidates(20)) {
            try { processor.process(id); }
            catch (RuntimeException ex) { log.warn("Journal notification processing failed for event {}",id); }
        }
    }
}
