package com.bigbuckz.repository;

import com.bigbuckz.model.AccountSetupToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

import java.util.Optional;

public interface AccountSetupTokenRepository
        extends JpaRepository<AccountSetupToken, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AccountSetupToken> findByTokenHash(String tokenHash);
}