package com.bigbuckz.service;

import com.bigbuckz.model.User;
import com.bigbuckz.repository.UserRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;

@Service
public class SuspensionScheduler {
    private final UserRepository userRepository;

    public SuspensionScheduler(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Scheduled(fixedDelay = 60000) // Check every minute
    @Transactional
    public void updateScheduledSuspensions() {
        OffsetDateTime now = OffsetDateTime.now();

        for (User user : userRepository.findAll()) {

            // Only process administrative suspensions.
            if (!"ADMIN".equals(user.getSuspensionReason())) {
                continue;
            }

            OffsetDateTime start = user.getSuspensionStart();
            OffsetDateTime end = user.getSuspensionEnd();

            if (start == null || end == null) {
                continue;
            }

            // Never reactivate inactive or pending accounts.
            String status = user.getAccountStatus();

            if ("INACTIVE".equals(status)
                || "PENDING".equals(status)) {
                continue;
            }

            // Don't override a security lockout.
            if (user.getFailedLoginAttempts() != null
                && user.getFailedLoginAttempts() >= 3) {
                continue;
            }

            if (now.isAfter(end)) {

                // Administrative suspension has expired.
                user.setAccountStatus("ACTIVE");
                user.setSuspensionStart(null);
                user.setSuspensionEnd(null);
                user.setSuspensionReason(null);

                userRepository.save(user);

            } else if (!now.isBefore(start)) {

                // Administrative suspension has started.
                if ("ACTIVE".equals(status)) {
                    user.setAccountStatus("SUSPENDED");
                    userRepository.save(user);
                }
            }
        }
    }
}
