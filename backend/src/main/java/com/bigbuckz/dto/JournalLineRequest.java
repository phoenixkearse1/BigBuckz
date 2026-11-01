package com.bigbuckz.dto;
import java.math.BigDecimal;
public record JournalLineRequest(int lineNumber, Long accountId, String side, BigDecimal amount, String description) {}
