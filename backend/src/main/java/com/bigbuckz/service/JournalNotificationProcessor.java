package com.bigbuckz.service;

import com.bigbuckz.repository.JournalNotificationRepository;
import com.bigbuckz.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class JournalNotificationProcessor {
    private final JournalNotificationRepository outbox;
    private final UserRepository users;
    private final JournalNotificationDeliveryService delivery;
    public JournalNotificationProcessor(JournalNotificationRepository outbox, UserRepository users,
                                         JournalNotificationDeliveryService delivery) {
        this.outbox = outbox; this.users = users; this.delivery = delivery;
    }

    @Transactional
    public boolean process(long id) {
        var event = outbox.lock(id);
        if (event == null) return false;
        var managers = users.findByRole_NameAndAccountStatus("MANAGER","ACTIVE");
        if (managers.isEmpty()) { outbox.failed(id,"NO_ACTIVE_MANAGERS"); return false; }
        boolean complete = true;
        for (var manager : managers) {
            try { if (!delivery.deliver(event.id(),event.journalId(),manager)) complete = false; }
            catch (RuntimeException ex) { complete = false; }
        }
        if (complete) outbox.processed(id);
        else outbox.failed(id,"DELIVERY_NOT_CONFIRMED");
        return complete;
    }
}
