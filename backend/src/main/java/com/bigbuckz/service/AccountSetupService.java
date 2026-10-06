package com.bigbuckz.service;

import com.bigbuckz.model.AccountSetupToken;
import com.bigbuckz.repository.AccountSetupTokenRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import com.bigbuckz.repository.UserRepository;
import com.bigbuckz.model.User;
import com.bigbuckz.dto.SecurityAnswerRequest;
import java.util.List;

@Service
public class AccountSetupService {

    private final AccountSetupTokenRepository tokenRepository;
    private final SecureRandom secureRandom = new SecureRandom();
    private final UserRepository userRepository;
    private final PasswordService passwordService;
    private final PasswordHistoryService passwordHistoryService;
    private final PasswordExpirationService passwordExpirationService;
    private final SecurityAnswerService securityAnswerService;

    public AccountSetupService(
        AccountSetupTokenRepository tokenRepository,
        UserRepository userRepository,
        PasswordService passwordService,
        PasswordHistoryService passwordHistoryService,
        PasswordExpirationService passwordExpirationService,
        SecurityAnswerService securityAnswerService
    ) {
        this.tokenRepository = tokenRepository;
        this.userRepository = userRepository;
        this.passwordService = passwordService;
        this.passwordHistoryService = passwordHistoryService;
        this.passwordExpirationService = passwordExpirationService;
        this.securityAnswerService = securityAnswerService;
    }

    @Transactional
    public String createSetupToken(Long userId) {

        byte[] randomBytes = new byte[32];
        secureRandom.nextBytes(randomBytes);

        String token = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(randomBytes);

        AccountSetupToken setupToken = new AccountSetupToken();
        setupToken.setUserId(userId);
        setupToken.setTokenHash(hashToken(token));
        setupToken.setExpiresAt(
                OffsetDateTime.now().plusHours(24)
        );
        setupToken.setCreatedAt(OffsetDateTime.now());

        tokenRepository.save(setupToken);

        return token;
    }

    @Transactional
    public Long validateSetupToken(String token) {

        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException(
              "Invalid account setup token."
            );
        }

        String tokenHash = hashToken(token);

        AccountSetupToken setupToken = tokenRepository
            .findByTokenHash(tokenHash)
            .orElseThrow(() ->
                new IllegalArgumentException(
                  "Invalid account setup token."
                )
            );

        if (setupToken.getUsedAt() != null) {
            throw new IllegalArgumentException(
             "Account setup token has already been used."
            );
        }

        if (!OffsetDateTime.now().isBefore(
            setupToken.getExpiresAt()
        )) {
            throw new IllegalArgumentException(
              "Account setup token has expired."
            );
        }

        return setupToken.getUserId();
    }

    private String hashToken(String token) {
        try {
            MessageDigest digest =
                    MessageDigest.getInstance("SHA-256");

            byte[] hash = digest.digest(
                    token.getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(hash);

        } catch (Exception e) {
            throw new IllegalStateException(
                    "Unable to hash setup token.", e
            );
        }
    }
}