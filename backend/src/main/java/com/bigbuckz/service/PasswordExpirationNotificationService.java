package com.bigbuckz.service;

import com.bigbuckz.model.User;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class PasswordExpirationNotificationService {

    private final PasswordExpirationService passwordExpirationService;
    private final EmailService emailService;

    public PasswordExpirationNotificationService(
        PasswordExpirationService passwordExpirationService,
        EmailService emailService
    ) {
        this.passwordExpirationService = passwordExpirationService;
        this.emailService = emailService;
    }

    @Scheduled(cron = "0 0 8 * * *")
    public void sendPasswordExpirationWarnings() {

        List<User> users =
            passwordExpirationService
                .getUsersWithPasswordsExpiringSoon();

        for (User user : users) {

            emailService.sendEmail(
                user,
                "PASSWORD_EXPIRATION_WARNING",
                user.getEmail(),
                "BigBuckz Password Expiration Warning",
                "Your BigBuckz password will expire soon. " +
                "Please update your password before " +
                user.getPasswordExpiresAt() +
                " to avoid losing access to your account."
            );
        }
    }
}
