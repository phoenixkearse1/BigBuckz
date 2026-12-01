package com.bigbuckz.dto;

import java.math.BigDecimal;
import java.util.List;

public record ClosingAdvice(List<ClosingSuggestion> accounts, String balancingSide, BigDecimal balancingAmount) {}
