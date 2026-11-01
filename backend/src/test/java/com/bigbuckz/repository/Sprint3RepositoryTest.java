package com.bigbuckz.repository;

import com.bigbuckz.dto.JournalLineRequest;
import com.bigbuckz.dto.JournalReviewRequest;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class Sprint3RepositoryTest {
    private final JdbcTemplate jdbc=mock(JdbcTemplate.class);

    @Test void journalSubmitUsesDatabaseStatusTransition() {
        when(jdbc.update(anyString(),eq(123L))).thenReturn(1);
        assertEquals(1,new JournalRepository(jdbc).submit(123L));
        verify(jdbc).update(contains("status='PENDING'"),eq(123L));
    }

    @Test void managerApprovalIsPassedToDatabase() {
        when(jdbc.update(anyString(),eq(9L),eq(123L))).thenReturn(1);
        assertEquals(1,new JournalRepository(jdbc).approve(123L,9L));
        verify(jdbc).update(contains("reviewed_by_user_id"),eq(9L),eq(123L));
    }

    @Test void blankRejectionReasonIsInvalid() {
        assertThrows(IllegalArgumentException.class,
            ()->new JournalRepository(jdbc).reject(123L,9L,"  "));
        verifyNoInteractions(jdbc);
    }

    @Test void zeroAmountJournalLineIsRejected() {
        assertThrows(IllegalArgumentException.class,
            ()->new JournalLineRepository(jdbc).addLine(123L,
                new JournalLineRequest(1,42L,"DEBIT",BigDecimal.ZERO,null)));
        verifyNoInteractions(jdbc);
    }

    @Test void excessiveMoneyPrecisionIsRejected() {
        assertThrows(IllegalArgumentException.class,
            ()->new JournalLineRepository(jdbc).addLine(123L,
                new JournalLineRequest(1,42L,"DEBIT",new BigDecimal("1.001"),null)));
        verifyNoInteractions(jdbc);
    }

    @Test void ledgerQueriesUseRunningBalanceView() {
        new LedgerRepository(jdbc).findAccountLedger(42L,null,null,100);
        verify(jdbc).query(contains("v_bb_s3_ledger"),any(org.springframework.jdbc.core.RowMapper.class),
            eq(42L),isNull(),isNull(),isNull(),isNull(),eq(100));
    }
}
