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

        if ("SUSPENDED".equalsIgnoreCase(
            user.getAccountStatus()
        )) {

            OffsetDateTime now =
                OffsetDateTime.now();

            // A dated suspension may be scheduled for the future. In that case,
            // allow login until the suspension start is reached.
            if (
                user.getSuspensionStart() != null &&
                now.isBefore(user.getSuspensionStart())
            ) {
                // Suspension has not started yet; continue authentication.

            } else if (
                user.getSuspensionEnd() != null &&
                now.isAfter(user.getSuspensionEnd())
            ) {
                user.setAccountStatus("ACTIVE");
                user.setSuspensionStart(null);
                user.setSuspensionEnd(null);
                user.setFailedLoginAttempts((short) 0);

                userRepository.save(user);

            } else {

                saveFailedAttempt(
                    user,
                    "Account is suspended"
                );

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
                user.setAccountStatus(
                    "SUSPENDED"
                );

                user.setSuspensionStart(
                    OffsetDateTime.now()
                );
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
