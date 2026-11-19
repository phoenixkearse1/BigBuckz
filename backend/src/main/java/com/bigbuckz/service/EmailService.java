package com.bigbuckz.service;

import com.bigbuckz.model.EmailLog;
import com.bigbuckz.model.User;
import com.bigbuckz.repository.EmailLogRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

@Service
public class EmailService {

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(EmailService.class);

    private static final tools.jackson.databind.json.JsonMapper JSON =
        tools.jackson.databind.json.JsonMapper.builder().build();

    private final JavaMailSender mailSender;
    private final EmailLogRepository emailLogRepository;
    private final HttpClient httpClient;

    @Value("${RESEND_API_KEY:}")
    private String resendApiKey;

    @Value("${RESEND_FROM_EMAIL:BigBuckz <onboarding@resend.dev>}")
    private String resendFromEmail;

    @Autowired
    public EmailService(
        JavaMailSender mailSender,
        EmailLogRepository emailLogRepository
    ) {
        this(mailSender, emailLogRepository, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
    }

    EmailService(JavaMailSender mailSender, EmailLogRepository emailLogRepository, HttpClient httpClient) {
        this.mailSender = mailSender;
        this.emailLogRepository = emailLogRepository;
        this.httpClient = httpClient;
    }

    public void sendEmail(
        User user,
        String emailType,
        String recipient,
        String subject,
        String body
    ) {
        sendEmail(user,emailType,recipient,subject,body,null);
    }

    public void sendEmail(User user, String emailType, String recipient, String subject, String body, String idempotencyKey) {

        deliver(user, emailType, recipient, subject, body, idempotencyKey, false);
    }

    /** Sends generated report HTML without changing existing plain-text callers. */
    public void sendHtmlEmail(User user, String emailType, String recipient, String subject, String html) {
        deliver(user, emailType, recipient, subject, html, null, true);
    }

    private void deliver(User user, String emailType, String recipient, String subject,
                         String body, String idempotencyKey, boolean html) {
        EmailLog log = new EmailLog();
        log.setUser(user);
        log.setEmailType(emailType);
        log.setRecipientEmail(recipient);
        log.setSubject(subject);

        try {
            if (resendApiKey != null && !resendApiKey.isBlank()) {
                sendWithResend(recipient, subject, body, idempotencyKey, html);
            } else {
                if (html) {
                    var message = mailSender.createMimeMessage();
                    var helper = new MimeMessageHelper(message, StandardCharsets.UTF_8.name());
                    helper.setTo(recipient);
                    helper.setSubject(subject);
                    helper.setText(body, true);
                    mailSender.send(message);
                } else {
                    sendWithSmtp(recipient, subject, body);
                }
            }

            log.setDeliveryStatus("SENT");

        } catch (Exception ex) {
            if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
            // Log status and transport only; never log recipient data, mail content,
            // provider response bodies or the API token.
            String provider = resendApiKey != null && !resendApiKey.isBlank() ? "Resend" : "SMTP";
            LOG.warn("Email delivery rejected: provider={}, errorType={}, detail={}",
                provider, ex.getClass().getSimpleName(),
                ex instanceof IllegalStateException && ex.getMessage() != null
                        && ex.getMessage().matches("Resend email API returned HTTP [0-9]{3}")
                    ? ex.getMessage() : "Transport or provider failure");
            log.setDeliveryStatus("FAILED");
            emailLogRepository.save(log);
            throw new IllegalStateException(
                "Email delivery failed.",
                ex
            );
        }

        emailLogRepository.save(log);
    }

    private void sendWithSmtp(
        String recipient,
        String subject,
        String body
    ) {
        SimpleMailMessage message =
            new SimpleMailMessage();

        message.setTo(recipient);
        message.setSubject(subject);
        message.setText(body);

        mailSender.send(message);
    }

    private void sendWithResend(
        String recipient,
        String subject,
        String body,
        String idempotencyKey,
        boolean html
    ) throws Exception {

        String requestBody =
            "{" +
            "\"from\":" + jsonString(resendFromEmail) + "," +
            "\"to\":[" + jsonString(recipient) + "]," +
            "\"subject\":" + jsonString(subject) + "," +
            (html ? "\"html\":" : "\"text\":") + jsonString(body) +
            "}";

        HttpRequest.Builder builder =
            HttpRequest.newBuilder()
                .uri(URI.create("https://api.resend.com/emails"))
                .timeout(Duration.ofSeconds(20))
                .header(
                    "Authorization",
                    "Bearer " + resendApiKey
                )
                .header(
                    "Content-Type",
                    "application/json"
                )
                .POST(
                    HttpRequest.BodyPublishers.ofString(
                        requestBody
                    )
                );
        if (idempotencyKey != null) builder.header("Idempotency-Key",idempotencyKey);
        HttpRequest request = builder.build();

        HttpResponse<String> response =
            httpClient.send(
                request,
                HttpResponse.BodyHandlers.ofString()
            );

        if (
            response.statusCode() < 200 ||
            response.statusCode() >= 300
        ) {
            throw new IllegalStateException(
                "Resend email API returned HTTP " +
                response.statusCode()
            );
        }
    }

    private String jsonString(String value) {
        return JSON.writeValueAsString(value == null ? "" : value);
    }
}
