package com.bigbuckz.service;

import com.bigbuckz.model.User;
import com.bigbuckz.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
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

        OffsetDateTime now =
            OffsetDateTime.now();

        OffsetDateTime warningStart =
            user.getPasswordExpiresAt()
                .minusDays(WARNING_DAYS);

        return !now.isBefore(warningStart)
            && now.isBefore(
                user.getPasswordExpiresAt()
            );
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
