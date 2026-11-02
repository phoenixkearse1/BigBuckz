package com.bigbuckz.service;

import com.bigbuckz.model.*;
import com.bigbuckz.repository.*;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class JournalNotificationTest {
    JournalNotificationRepository outbox = mock(JournalNotificationRepository.class);
    UserRepository users = mock(UserRepository.class);
    JournalNotificationDeliveryService delivery = mock(JournalNotificationDeliveryService.class);
    JournalNotificationProcessor processor = new JournalNotificationProcessor(outbox,users,delivery);

    private User manager(long id) {
        User user = new User(); user.setId(id); user.setEmail("manager"+id+"@example.test");
        user.setRole(new Role("MANAGER")); user.setAccountStatus("ACTIVE"); return user;
    }

    @Test void processedOrLockedEventDoesNotDeliver() {
        assertFalse(processor.process(1)); verifyNoInteractions(users,delivery);
    }

    @Test void allManagersMustSucceedBeforeMarkingProcessed() {
        var a = manager(8); var b = manager(9);
        when(outbox.lock(1)).thenReturn(new JournalNotificationRepository.Event(1,42));
        when(users.findByRole_NameAndAccountStatus("MANAGER","ACTIVE")).thenReturn(List.of(a,b));
        when(delivery.deliver(1,42,a)).thenReturn(true); when(delivery.deliver(1,42,b)).thenReturn(true);
        assertTrue(processor.process(1)); verify(outbox).processed(1); verify(outbox,never()).failed(anyLong(),anyString());
    }

    @Test void failureKeepsEventForRetryWithoutProviderErrorText() {
        var a = manager(8); var b = manager(9);
        when(outbox.lock(1)).thenReturn(new JournalNotificationRepository.Event(1,42));
        when(users.findByRole_NameAndAccountStatus("MANAGER","ACTIVE")).thenReturn(List.of(a,b));
        when(delivery.deliver(1,42,a)).thenThrow(new IllegalStateException("secret provider details"));
        when(delivery.deliver(1,42,b)).thenReturn(true);
        assertFalse(processor.process(1)); verify(outbox).failed(1,"DELIVERY_NOT_CONFIRMED");
        verify(delivery).deliver(1,42,b); verify(outbox,never()).processed(anyLong());
    }

    @Test void noManagerLeavesUnprocessedWithSafeReason() {
        when(outbox.lock(1)).thenReturn(new JournalNotificationRepository.Event(1,42));
        assertFalse(processor.process(1)); verify(outbox).failed(1,"NO_ACTIVE_MANAGERS"); verifyNoInteractions(delivery);
    }

    @Test void successfulRecipientIsSkippedOnRetry() {
        var logs = mock(EmailLogRepository.class); var email = mock(EmailService.class);
        var sender = new JournalNotificationDeliveryService(email,logs); var manager = manager(8);
        when(logs.existsByUserIdAndEmailTypeAndDeliveryStatus(8L,"JRN_SUBMITTED_1","SENT")).thenReturn(true);
        assertTrue(sender.deliver(1,42,manager)); verifyNoInteractions(email);
    }

    @Test void deliveryUsesStableRecipientKeyAndSafePlaintext() {
        var logs = mock(EmailLogRepository.class); var email = mock(EmailService.class);
        var sender = new JournalNotificationDeliveryService(email,logs); var manager = manager(8);
        assertTrue(sender.deliver(1,42,manager));
        verify(email).sendEmail(eq(manager),eq("JRN_SUBMITTED_1"),eq(manager.getEmail()),
            eq("BigBuckz journal #42 submitted"),contains("current details and status"),eq("journal-submission/1/manager/8"));
    }

    @Test void deliveryFailureReturnsNormallyForFailureLogCommit() {
        var logs = mock(EmailLogRepository.class); var email = mock(EmailService.class);
        var sender = new JournalNotificationDeliveryService(email,logs); var manager = manager(8);
        doThrow(new IllegalStateException("Email delivery failed")).when(email).sendEmail(any(),anyString(),anyString(),anyString(),anyString(),anyString());
        assertFalse(sender.deliver(1,42,manager));
    }

    @Test void workerAttemptsEachCandidateOnceAndContinuesAfterFailure() {
        var handler = mock(JournalNotificationProcessor.class);
        when(outbox.candidates(20)).thenReturn(List.of(1L,2L));
        when(handler.process(1)).thenThrow(new IllegalStateException("Test failure"));
        new JournalNotificationWorker(outbox,handler).poll(); verify(handler).process(1); verify(handler).process(2);
    }
}
