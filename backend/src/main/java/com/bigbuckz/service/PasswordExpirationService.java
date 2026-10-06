package com.bigbuckz.service;

import com.bigbuckz.model.User;
import com.bigbuckz.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class PasswordExpirationService {

    private static final int PASSWORD_EXPIRATION_DAYS = 90;
    private static final int WARNING_DAYS = 3;

    private final UserRepository userRepository;

    public PasswordExpirationService(
        UserRepository userRepository
    ) {
        this.userRepository = userRepository;
    }

    public OffsetDateTime calculateExpirationDate(
        OffsetDateTime passwordCreatedAt
    ) {
        return passwordCreatedAt.plusDays(
            PASSWORD_EXPIRATION_DAYS
        );
    }

    public boolean isPasswordExpired(User user) {
        return user.getPasswordExpiresAt() != null
            && user.getPasswordExpiresAt()
                .isBefore(OffsetDateTime.now());
    }

    public boolean isPasswordExpiringSoon(User user) {
        if (user.getPasswordExpiresAt() == null) {
            return false;
        }

        OffsetDateTime expiration =
            user.getPasswordExpiresAt();

        OffsetDateTime now =
            OffsetDateTime.now(
                expiration.getOffset()
            );

        long daysUntilExpiration =
            ChronoUnit.DAYS.between(
                now.toLocalDate(),
                expiration.toLocalDate()
            );

        return daysUntilExpiration == WARNING_DAYS;
    }

    public List<User> getExpiredPasswordUsers() {
        OffsetDateTime now =
            OffsetDateTime.now();

        return userRepository.findAll()
            .stream()
            .filter(user ->
                user.getPasswordExpiresAt() != null
                    && user.getPasswordExpiresAt()
                        .isBefore(now)
            )
            .toList();
    }

    public List<User>
        getUsersWithPasswordsExpiringSoon() {

        return userRepository.findAll()
            .stream()
            .filter(
                this::isPasswordExpiringSoon
            )
            .toList();
    }
}
