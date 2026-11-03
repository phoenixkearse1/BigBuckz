package com.bigbuckz.service;

import com.bigbuckz.dto.AccountLedgerResponse;
import com.bigbuckz.dto.LedgerPostingResponse;
import com.bigbuckz.exception.JournalOperationException;
import com.bigbuckz.repository.LedgerRepository;
import com.bigbuckz.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Set;

@Service
public class LedgerService {
    private final LedgerRepository ledger;
    private final UserRepository users;

    public LedgerService(LedgerRepository ledger, UserRepository users) {
        this.ledger = ledger;
        this.users = users;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public AccountLedgerResponse get(String username, long accountId, LocalDate from, LocalDate to,
                                      String accountName, BigDecimal amount, int limit, int offset) {
        var user = username == null ? null : users.findByUsername(username).orElse(null);
        if (user == null || user.getRole() == null || user.getRole().getName() == null
            || !Set.of("ADMIN", "MANAGER", "ACCOUNTANT").contains(user.getRole().getName().toUpperCase(Locale.ROOT)))
            throw new JournalOperationException(HttpStatus.FORBIDDEN, "FORBIDDEN");
        if (accountId <= 0 || (from != null && to != null && from.isAfter(to)) || limit < 1 || limit > 1000
            || offset < 0 || offset > Integer.MAX_VALUE - 1001
            || (amount != null && (amount.signum() <= 0 || amount.scale() > 2)))
            throw new JournalOperationException(HttpStatus.BAD_REQUEST, "INVALID_FILTER");
        var account = ledger.findAccount(accountId);
        if (account == null) throw new JournalOperationException(HttpStatus.NOT_FOUND, "JRN009");
        var rows = ledger.searchAccountLedger(accountId,from,to,
            accountName == null || accountName.isBlank() ? null : accountName.trim(),amount,limit + 1,offset);
        boolean hasMore = rows.size() > limit;
        var entries = rows.stream().limit(limit)
            .map(row -> new LedgerPostingResponse(row, account.initialBalance().add(row.postedRunningBalance())))
            .toList();
        return new AccountLedgerResponse(account,entries,limit,offset,hasMore,hasMore ? offset + limit : null);
    }
}
