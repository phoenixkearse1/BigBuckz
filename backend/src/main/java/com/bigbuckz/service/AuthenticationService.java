package com.bigbuckz.service;

import com.bigbuckz.exception.AuthenticationFailureException;
import com.bigbuckz.model.LoginAttempt;
import com.bigbuckz.model.User;
import com.bigbuckz.repository.LoginAttemptRepository;
import com.bigbuckz.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;

@Service
public class AuthenticationService {

    private static final short MAX_FAILED_ATTEMPTS = 3;

    private final UserRepository userRepository;
    private final LoginAttemptRepository loginAttemptRepository;
    private final PasswordService passwordService;

    public AuthenticationService(
        UserRepository userRepository,
        LoginAttemptRepository loginAttemptRepository,
        PasswordService passwordService
    ) {
        this.userRepository = userRepository;
        this.loginAttemptRepository = loginAttemptRepository;
        this.passwordService = passwordService;
    }

    @Transactional(
        noRollbackFor = AuthenticationFailureException.class
    )
    public User authenticate(
        String username,
        String rawPassword
    ) {

        User user = userRepository.findByUsername(username)
            .orElseThrow(() -> {

                saveFailedAttempt(
                    null,
                    "Username not found"
                );

                return new AuthenticationFailureException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid username or password."
                );
            });
            
        if ("PENDING".equalsIgnoreCase(user.getAccountStatus())) {
           saveFailedAttempt(user, "Account is pending");

           throw new AuthenticationFailureException(
               HttpStatus.FORBIDDEN,
      "This account is pending approval."
        );
        }

        if ("INACTIVE".equalsIgnoreCase(
            user.getAccountStatus()
        )) {

            saveFailedAttempt(
                user,
                "Account is inactive"
            );

            throw new AuthenticationFailureException(
                HttpStatus.FORBIDDEN,
                "This account is inactive."
            );
        }

        OffsetDateTime now = OffsetDateTime.now();

        String status = user.getAccountStatus();
        String reason = user.getSuspensionReason();

        // Never automatically unlock security or unknown suspensions.
        if ("SUSPENDED".equalsIgnoreCase(status)
           && !"ADMIN".equals(reason)) {

           saveFailedAttempt(user, "Account is suspended");

           throw new AuthenticationFailureException(
           HttpStatus.FORBIDDEN,
           "This account is suspended."
           );
        }

        // Handle administrator-scheduled suspensions.
        if ("ADMIN".equals(reason)) {

        OffsetDateTime start = user.getSuspensionStart();
        OffsetDateTime end = user.getSuspensionEnd();

        if (start == null || end == null) {
           saveFailedAttempt(user, "Invalid suspension schedule");

           throw new AuthenticationFailureException(
               HttpStatus.FORBIDDEN,
      "Account suspension requires administrator review."
            );
        }

        if (now.isAfter(end)) {
            // The scheduled suspension has expired.
            user.setAccountStatus("ACTIVE");
            user.setSuspensionStart(null);
            user.setSuspensionEnd(null);
            user.setSuspensionReason(null);
            userRepository.save(user);

        } else if (!now.isBefore(start)) {
            // The scheduled suspension is currently active.
            user.setAccountStatus("SUSPENDED");
            userRepository.save(user);

            saveFailedAttempt(user, "Scheduled suspension active");

            throw new AuthenticationFailureException(
                HttpStatus.FORBIDDEN,
                "This account is suspended."
            );
        }
    }



        if (
            user.getPasswordExpiresAt() != null &&
            OffsetDateTime.now().isAfter(
                user.getPasswordExpiresAt()
            )
        ) {

            saveFailedAttempt(
                user,
                "Password expired"
            );

            throw new AuthenticationFailureException(
                HttpStatus.FORBIDDEN,
                "Password has expired."
            );
        }

        boolean passwordMatches =
            passwordService.matches(
                rawPassword,
                user.getPasswordHash()
            );

        if (!passwordMatches) {

            short currentAttempts =
                user.getFailedLoginAttempts() == null
                    ? 0
                    : user.getFailedLoginAttempts();

            short newAttempts =
                (short) (currentAttempts + 1);

            user.setFailedLoginAttempts(
                newAttempts
            );

            if (
                newAttempts >= MAX_FAILED_ATTEMPTS
            ) {
                user.setAccountStatus("SUSPENDED");

                user.setSuspensionReason("FAILED_LOGIN");

                user.setSuspensionStart(OffsetDateTime.now());

                user.setSuspensionEnd(null);
            }

            userRepository.save(user);

            saveFailedAttempt(
                user,
                newAttempts >= MAX_FAILED_ATTEMPTS
                    ? "Maximum failed login attempts reached"
                    : "Invalid password"
            );

            if (
                newAttempts >= MAX_FAILED_ATTEMPTS
            ) {
                throw new AuthenticationFailureException(
                    HttpStatus.FORBIDDEN,
                    "Account suspended after 3 failed login attempts."
                );
            }

            throw new AuthenticationFailureException(
                HttpStatus.UNAUTHORIZED,
                "Invalid username or password."
            );
        }

        user.setFailedLoginAttempts(
            (short) 0
        );

        userRepository.save(user);

        saveSuccessfulAttempt(user);

        return user;
    }

    private void saveSuccessfulAttempt(
        User user
    ) {
        LoginAttempt loginAttempt =
            new LoginAttempt();

        loginAttempt.setUser(user);
        loginAttempt.setSuccessful(true);
        loginAttempt.setFailureReason(null);

        loginAttemptRepository.save(
            loginAttempt
        );
    }

    private void saveFailedAttempt(
        User user,
        String reason
    ) {
        LoginAttempt loginAttempt =
            new LoginAttempt();

        loginAttempt.setUser(user);
        loginAttempt.setSuccessful(false);
        loginAttempt.setFailureReason(reason);

        loginAttemptRepository.save(
            loginAttempt
        );
    }
}
