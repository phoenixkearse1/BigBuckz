package com.bigbuckz.dto;

import java.util.List;

public record AccountLedgerResponse(LedgerAccountResponse account, List<LedgerPostingResponse> entries,
                                    int limit, int offset, boolean hasMore, Integer nextOffset) {}
