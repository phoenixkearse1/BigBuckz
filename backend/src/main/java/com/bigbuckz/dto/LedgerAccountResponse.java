package com.bigbuckz.dto;

import java.math.BigDecimal;

public record LedgerAccountResponse(Long id, int accountNumber, String accountName,
                                    String normalSide, BigDecimal initialBalance) {}
