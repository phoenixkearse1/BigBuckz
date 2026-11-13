package com.bigbuckz.dto;

import java.math.BigDecimal;

public record LedgerAccountResponse(Long id, long accountNumber, String accountName,
                                    String normalSide, BigDecimal initialBalance) {}
