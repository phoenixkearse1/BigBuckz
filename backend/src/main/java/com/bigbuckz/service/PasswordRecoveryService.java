package com.bigbuckz.service;

import com.bigbuckz.dto.SecurityAnswerRequest;
import com.bigbuckz.dto.SecurityQuestionResponse;
import com.bigbuckz.model.User;
import com.bigbuckz.model.UserSecurityAnswer;
import com.bigbuckz.repository.UserSecurityAnswerRepository;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class PasswordRecoveryService {

    private static final int TOKEN_EXPIRATION_MINUTES = 15;

    private final UserService userService;
    private final UserSecurityAnswerRepository
        userSecurityAnswerRepository;
    private final PasswordService passwordService;
    private final EmailService emailService;

    private final Map<String, ResetTokenData>
        resetTokens = new HashMap<>();

    public PasswordRecoveryService(
        UserService userService,
        UserSecurityAnswerRepository
            userSecurityAnswerRepository,
        PasswordService passwordService,
        EmailService emailService
    ) {
        this.userService = userService;
        this.userSecurityAnswerRepository =
            userSecurityAnswerRepository;
        this.passwordService = passwordService;
        this.emailService = emailService;
    }

    public List<SecurityQuestionResponse>
        getSecurityQuestions(String email, Long userId) {

            if (email == null || email.isBlank() || userId == null) {
                throw new IllegalArgumentException(
                    "Email and user ID are required."
                );
            }

        User user =
            userService.getUserById(userId);

        if (!user.getEmail().equalsIgnoreCase(email.trim())) {
            throw new IllegalArgumentException(
                "Invalid account inforamtion."
            );
        }

        List<UserSecurityAnswer> answers =
            userSecurityAnswerRepository
                .findByUserId(user.getId());

        if (answers.isEmpty()) {
            throw new IllegalArgumentException(
                "No security questions are configured " +
                "for this user."
            );
        }

        return answers.stream()
            .map(answer ->
                new SecurityQuestionResponse(
                    answer.getSecurityQuestion().getId(),
                    answer.getSecurityQuestion().getQuestion()
                )
            )
            .toList();
    }

    public String verifySecurityAnswers(
        Long userId,
        List<SecurityAnswerRequest> submittedAnswers
    ) {
        User user =
            userService.getUserById(userId);

        List<UserSecurityAnswer> storedAnswers =
            userSecurityAnswerRepository
                .findByUserId(user.getId());

        if (storedAnswers.isEmpty()) {
            throw new IllegalArgumentException(
                "No security questions are configured " +
                "for this user."
            );
        }

        if (
            submittedAnswers == null ||
            submittedAnswers.size() !=
                storedAnswers.size()
        ) {
            throw new IllegalArgumentException(
                "All security questions must be answered."
            );
        }

        for (UserSecurityAnswer stored :
            storedAnswers) {

            SecurityAnswerRequest submitted =
                submittedAnswers.stream()
                    .filter(answer ->
                        answer.getSecurityQuestionId()
                            .equals(
                                stored
                                    .getSecurityQuestion()
                                    .getId()
                            )
                    )
                    .findFirst()
                    .orElseThrow(() ->
                        new IllegalArgumentException(
                            "All security questions " +
                            "must be answered."
                        )
                    );

            String normalizedAnswer = submitted.getAnswer().trim();

            if (
                !passwordService.matches(
                    normalizedAnswer,
                    stored.getAnswerHash()
                )
            ) {
                throw new IllegalArgumentException(
                    "One or more security answers " +
                    "are incorrect."
                );
            }
        }

        String token =
            UUID.randomUUID().toString();

        resetTokens.put(
            token,
            new ResetTokenData(
                user.getId(),
                OffsetDateTime.now()
                    .plusMinutes(
                        TOKEN_EXPIRATION_MINUTES
                    )
            )
        );

        return token;
    }

    public void resetPassword(
        Long userId,
        String resetToken,
        String newPassword
    ) {
        ResetTokenData tokenData =
            resetTokens.get(resetToken);

        if (tokenData == null) {
            throw new IllegalArgumentException(
                "Invalid password reset token."
            );
        }

        if (
            OffsetDateTime.now()
                .isAfter(tokenData.expiresAt())
        ) {
            resetTokens.remove(resetToken);

            throw new IllegalArgumentException(
                "Password reset token has expired."
            );
        }

        User user =
            userService.getUserById(userId);
        
        // Pending accounts must complete initial setup first.
        if ("PENDING".equalsIgnoreCase(user.getAccountStatus())) {
            throw new IllegalArgumentException(
             "Account setup must be completed before password recovery."
            );
        }

        if (
            !user.getId()
                .equals(tokenData.userId())
        ) {
            throw new IllegalArgumentException(
                "Password reset token is not valid " +
                "for this user."
            );
        }

        userService.changePassword(
            user.getId(),
            newPassword
        );

        resetTokens.remove(resetToken);
    }

    private String normalizeAnswer(String answer) {
        if (answer == null) {
            return "";
        }

        return answer
            .trim()
            .toLowerCase();
    }

    private record ResetTokenData(
        Long userId,
        OffsetDateTime expiresAt
    ) {}
}

