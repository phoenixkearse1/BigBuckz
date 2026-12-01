package com.bigbuckz.dto;

import java.math.BigDecimal;

public record ClosingSuggestion(long accountId, String side, BigDecimal amount) {}
