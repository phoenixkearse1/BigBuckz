package com.bigbuckz.service;

import com.bigbuckz.model.*;
import com.bigbuckz.repository.EmailLogRepository;
import org.junit.jupiter.api.Test;
import org.springframework.mail.*;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;
import java.net.http.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class EmailServiceTest {
    JavaMailSender mail = mock(JavaMailSender.class);
    EmailLogRepository logs = mock(EmailLogRepository.class);
    HttpClient http = mock(HttpClient.class);
    EmailService service = new EmailService(mail,logs,http);
    User recipient = new User();

    @Test void existingSmtpCallStillSendsAndLogsSuccess() {
        service.sendEmail(recipient,"TEST","recipient@example.test","Subject","Body");
        verify(mail).send(argThat((SimpleMailMessage m) -> m.getSubject().equals("Subject") && m.getText().equals("Body")));
        verify(logs).save(argThat(log -> log.getDeliveryStatus().equals("SENT"))); verifyNoInteractions(http);
    }

    @Test void smtpFailureLogsFailedAndThrowsSafeMessage() {
        doThrow(new MailSendException("Private provider details")).when(mail).send(any(SimpleMailMessage.class));
        var ex = assertThrows(IllegalStateException.class,() -> service.sendEmail(recipient,"TEST","recipient@example.test","Subject","Body"));
        assertEquals("Email delivery failed.",ex.getMessage());
        verify(logs).save(argThat(log -> log.getDeliveryStatus().equals("FAILED")));
    }

    @SuppressWarnings({"rawtypes","unchecked"})
    @Test void resendReceivesIdempotencyHeaderWithoutChangingLegacyCalls() throws Exception {
        ReflectionTestUtils.setField(service,"resendApiKey","test-only-key");
        ReflectionTestUtils.setField(service,"resendFromEmail","sender@example.test");
        HttpResponse response = mock(HttpResponse.class); when(response.statusCode()).thenReturn(200);
        when(http.send(any(HttpRequest.class),any(HttpResponse.BodyHandler.class))).thenReturn(response);
        service.sendEmail(recipient,"TEST","recipient@example.test","Subject","Body","stable-key");
        verify(http).send(argThat((HttpRequest r) -> r.headers().firstValue("Idempotency-Key").orElse("").equals("stable-key")
            && r.timeout().isPresent()),any(HttpResponse.BodyHandler.class));
        verify(logs).save(argThat(log -> log.getDeliveryStatus().equals("SENT"))); verifyNoInteractions(mail);
    }
}
