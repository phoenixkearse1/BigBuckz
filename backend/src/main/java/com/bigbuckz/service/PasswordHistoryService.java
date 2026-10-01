package com.bigbuckz.service;

import com.bigbuckz.model.PasswordHistory;
import com.bigbuckz.model.User;
import com.bigbuckz.repository.PasswordHistoryRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class PasswordHistoryService {

    private final PasswordHistoryRepository passwordHistoryRepository;
    private final PasswordService passwordService;

    public PasswordHistoryService(
        PasswordHistoryRepository passwordHistoryRepository,
        PasswordService passwordService
    ) {
        this.passwordHistoryRepository = passwordHistoryRepository;
        this.passwordService = passwordService;
    }

    public boolean hasBeenUsedBefore(User user, String rawPassword) {
        List<PasswordHistory> passwordHistory =
            passwordHistoryRepository.findByUserIdOrderByCreatedAtDesc(
                user.getId()
            );

        for (PasswordHistory previousPassword : passwordHistory) {
            if (
                passwordService.matches(
                    rawPassword,
                    previousPassword.getPasswordHash()
                )
            ) {
                return true;
            }
        }

        return false;
    }

    public PasswordHistory savePasswordHistory(
        User user,
        String passwordHash
    ) {
        PasswordHistory passwordHistory = new PasswordHistory();

        passwordHistory.setUser(user);
        passwordHistory.setPasswordHash(passwordHash);

        return passwordHistoryRepository.save(passwordHistory);
    }
}
