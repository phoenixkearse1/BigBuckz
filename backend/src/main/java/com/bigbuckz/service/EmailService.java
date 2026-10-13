package com.bigbuckz.service;

import com.bigbuckz.model.EmailLog;
import com.bigbuckz.model.User;
import com.bigbuckz.repository.EmailLogRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

@Service
public class EmailService {

    private final JavaMailSender mailSender;
    private final EmailLogRepository emailLogRepository;
    private final HttpClient httpClient = HttpClient.newHttpClient();

    @Value("${RESEND_API_KEY:}")
    private String resendApiKey;

    @Value("${RESEND_FROM_EMAIL:BigBuckz <onboarding@resend.dev>}")
    private String resendFromEmail;

    public EmailService(
        JavaMailSender mailSender,
        EmailLogRepository emailLogRepository
    ) {
        this.mailSender = mailSender;
        this.emailLogRepository = emailLogRepository;
    }

    public void sendEmail(
        User user,
        String emailType,
        String recipient,
        String subject,
        String body
    ) {

        EmailLog log = new EmailLog();
        log.setUser(user);
        log.setEmailType(emailType);
        log.setRecipientEmail(recipient);
        log.setSubject(subject);

        try {
            if (resendApiKey != null && !resendApiKey.isBlank()) {
                sendWithResend(recipient, subject, body);
            } else {
                sendWithSmtp(recipient, subject, body);
            }

            log.setDeliveryStatus("SENT");

        } catch (Exception ex) {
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
        String body
    ) throws Exception {

        String requestBody =
            "{" +
            "\"from\":" + jsonString(resendFromEmail) + "," +
            "\"to\":[" + jsonString(recipient) + "]," +
            "\"subject\":" + jsonString(subject) + "," +
            "\"text\":" + jsonString(body) +
            "}";

        HttpRequest request =
            HttpRequest.newBuilder()
                .uri(URI.create("https://api.resend.com/emails"))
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
                )
                .build();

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
                response.statusCode() +
                ": " +
                response.body()
            );
        }
    }

    private String jsonString(String value) {
        if (value == null) {
            return "\"\"";
        }

        String escaped = value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\r", "\\r")
            .replace("\n", "\\n")
            .replace("\t", "\\t");

        return "\"" + escaped + "\"";
    }
}
