package com.bigbuckz.service;

import com.bigbuckz.dto.*;
import com.bigbuckz.exception.JournalOperationException;
import com.bigbuckz.model.Role;
import com.bigbuckz.model.User;
import com.bigbuckz.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class LedgerServiceTest {
    LedgerRepository ledger = mock(LedgerRepository.class);
    UserRepository users = mock(UserRepository.class);
    LedgerService service = new LedgerService(ledger,users);

    @BeforeEach void setup() {
        User user = new User(); user.setId(7L); user.setRole(new Role("ACCOUNTANT"));
        when(users.findByUsername("user")).thenReturn(Optional.of(user));
        when(ledger.findAccount(1)).thenReturn(new LedgerAccountResponse(1L,1000000000L,"Cash","DEBIT",new BigDecimal("1000.00")));
    }

    private LedgerEntryResponse row(long id, String movement) {
        return new LedgerEntryResponse(id,1L,1000000000L,"Cash",42L,id,LocalDate.of(2026,11,1),"Test",
            new BigDecimal("10.00"),BigDecimal.ZERO,null,new BigDecimal(movement));
    }

    @Test void fullBalanceIncludesInitialBalanceAndMovementWithoutChangingPosting() {
        when(ledger.searchAccountLedger(1,null,null,null,null,101,0)).thenReturn(List.of(row(1,"125.50")));
        var result = service.get("user",1,null,null,null,null,100,0);
        assertEquals(new BigDecimal("1125.50"),result.entries().getFirst().balance());
        assertEquals(new BigDecimal("125.50"),result.entries().getFirst().posting().postedRunningBalance());
        assertEquals(42L,result.entries().getFirst().posting().postReference());
    }

    @Test void paginatesWithLookaheadAndRetainsPrecomputedBalance() {
        when(ledger.searchAccountLedger(1,null,null,null,null,2,1)).thenReturn(List.of(row(2,"30.00"),row(3,"50.00")));
        var result = service.get("user",1,null,null,null,null,1,1);
        assertEquals(1,result.entries().size()); assertTrue(result.hasMore()); assertEquals(2,result.nextOffset());
        assertEquals(new BigDecimal("1030.00"),result.entries().getFirst().balance());
    }

    @Test void emptyLedgerStillReturnsInitialBalance() {
        var result = service.get("user",1,null,null,null,null,100,0);
        assertTrue(result.entries().isEmpty()); assertFalse(result.hasMore()); assertNull(result.nextOffset());
        assertEquals(new BigDecimal("1000.00"),result.account().initialBalance());
    }

    @Test void missingAccountReturns404() {
        assertEquals(404,assertThrows(JournalOperationException.class,
            () -> service.get("user",2,null,null,null,null,100,0)).getStatus().value());
    }

    @ParameterizedTest @ValueSource(ints={0,-1,1001})
    void invalidLimitsRejectedBeforeQueries(int limit) {
        assertThrows(JournalOperationException.class,() -> service.get("user",1,null,null,null,null,limit,0));
        verifyNoInteractions(ledger);
    }

    @Test void invalidFiltersRejected() {
        assertThrows(JournalOperationException.class,() -> service.get("user",1,LocalDate.of(2026,11,2),LocalDate.of(2026,11,1),null,null,100,0));
        assertThrows(JournalOperationException.class,() -> service.get("user",1,null,null,null,new BigDecimal("1.001"),100,0));
        assertThrows(JournalOperationException.class,() -> service.get("user",1,null,null,null,null,100,-1));
        verifyNoInteractions(ledger);
    }

    @Test void unknownUserCannotRead() {
        assertThrows(JournalOperationException.class,() -> service.get("unknown",1,null,null,null,null,100,0));
        verifyNoInteractions(ledger);
    }
}
