package com.bigbuckz.controller;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Prevents the 10-digit account-number migration from breaking ledger reports. */
class AccountingReportsControllerTest {
    @Test
    void ledgerMapperReadsTenDigitExpenseAccountWithoutIntegerOverflow() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        OffsetDateTime posted = OffsetDateTime.parse("2026-11-10T12:00:00Z");
        when(rs.getLong("ledger_entry_id")).thenReturn(101L);
        when(rs.getLong("account_id")).thenReturn(42L);
        when(rs.getLong("account_number")).thenReturn(5_250_000_000L);
        when(rs.getString("account_name")).thenReturn("Miscellaneous Expense");
        when(rs.getLong("post_reference")).thenReturn(10L);
        when(rs.getObject("transaction_date", LocalDate.class)).thenReturn(LocalDate.of(2026,11,10));
        when(rs.getString("description")).thenReturn("Expense posting");
        when(rs.getBigDecimal("debit")).thenReturn(new BigDecimal("10.00"));
        when(rs.getBigDecimal("credit")).thenReturn(BigDecimal.ZERO);
        when(rs.getBigDecimal("balance")).thenReturn(new BigDecimal("10.00"));
        when(rs.getObject("posted_at", OffsetDateTime.class)).thenReturn(posted);

        var mapped = AccountingReportsController.mapLedgerReportRow(rs, 0);
        assertEquals(5_250_000_000L, mapped.accountNumber());
        assertEquals(42L, mapped.accountId());
        assertEquals("Miscellaneous Expense", mapped.accountName());
        verify(rs).getLong("account_number");
        verify(rs, never()).getInt("account_number");
    }
}
