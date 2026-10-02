package com.bigbuckz.service;

import com.bigbuckz.model.EmailLog;
import com.bigbuckz.model.User;
import com.bigbuckz.repository.EmailLogRepository;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class EmailService {

    private final JavaMailSender mailSender;
    private final EmailLogRepository emailLogRepository;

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
            SimpleMailMessage message =
                new SimpleMailMessage();

            message.setTo(recipient);
            message.setSubject(subject);
            message.setText(body);

            mailSender.send(message);

            log.setDeliveryStatus("SENT");

        } catch (Exception ex) {
            log.setDeliveryStatus("FAILED");
            emailLogRepository.save(log);
            throw ex;
        }

        emailLogRepository.save(log);
    }
}


