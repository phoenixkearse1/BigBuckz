package com.bigbuckz.dto;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
public record LedgerEntryResponse(Long ledgerEntryId, Long accountId, int accountNumber, String accountName, Long postReference, Long journalEntryLineId, LocalDate transactionDate, String description, BigDecimal debit, BigDecimal credit, OffsetDateTime postedAt, BigDecimal postedRunningBalance) {}
