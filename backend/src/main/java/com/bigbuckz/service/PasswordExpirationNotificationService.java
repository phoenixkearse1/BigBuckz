package com.bigbuckz.service;

import com.bigbuckz.model.User;
import com.bigbuckz.repository.EmailLogRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.List;

@Service
public class PasswordExpirationNotificationService {

    private final PasswordExpirationService passwordExpirationService;
    private final EmailService emailService;
    private final EmailLogRepository emailLogRepository;

    public PasswordExpirationNotificationService(
        PasswordExpirationService passwordExpirationService,
        EmailService emailService,
        EmailLogRepository emailLogRepository
    ) {
        this.passwordExpirationService = passwordExpirationService;
        this.emailService = emailService;
        this.emailLogRepository = emailLogRepository;
    }

    @Scheduled(cron = "0 0 8 * * *")
    public void sendPasswordExpirationWarnings() {

        List<User> users =
            passwordExpirationService
                .getUsersWithPasswordsExpiringSoon();

        for (User user : users) {

            OffsetDateTime now =
                OffsetDateTime.now();

            OffsetDateTime startOfDay =
                now.toLocalDate()
                    .atStartOfDay()
                    .atOffset(now.getOffset());

            OffsetDateTime endOfDay =
                startOfDay.plusDays(1);

            boolean alreadySentToday =
                emailLogRepository
                    .existsByUserIdAndEmailTypeAndDeliveryStatusAndSentAtBetween(
                        user.getId(),
                        "PASSWORD_EXPIRATION_WARNING",
                        "SENT",
                        startOfDay,
                        endOfDay
                    );

            if (alreadySentToday) {
                continue;
            }

            emailService.sendEmail(
                user,
                "PASSWORD_EXPIRATION_WARNING",
                user.getEmail(),
                "BigBuckz Password Expiration Warning",
                "Your BigBuckz password will expire in 3 days. " +
                "Please update your password before " +
                user.getPasswordExpiresAt() +
                " to avoid losing access to your account."
            );
        }
    }
}
