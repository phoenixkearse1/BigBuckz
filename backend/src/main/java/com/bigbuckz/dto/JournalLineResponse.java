package com.bigbuckz.dto;
import java.math.BigDecimal;
public record JournalLineResponse(Long id, Long journalEntryId, int lineNumber, Long accountId, String side, BigDecimal amount, String description) {}
