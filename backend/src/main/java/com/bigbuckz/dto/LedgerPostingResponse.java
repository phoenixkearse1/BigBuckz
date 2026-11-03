package com.bigbuckz.dto;

import java.math.BigDecimal;

/** Posting retains the database's posted movement; balance includes the account initial balance. */
public record LedgerPostingResponse(LedgerEntryResponse posting, BigDecimal balance) {}
