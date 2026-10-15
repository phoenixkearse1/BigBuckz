package com.bigbuckz.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record AccountResponse(
    Long accountId,
    Integer accountNumber,
    String accountName,
    String accountDescription,
    Short categoryId,
    String category,
    Short subcategoryId,
    String subcategory,
    String normalSide,
    BigDecimal initialBalance,
    BigDecimal debit,
    BigDecimal credit,
    BigDecimal balance,
    Integer displayOrder,
    String statement,
    String comment,
    Boolean active,
    OffsetDateTime dateAdded,
    OffsetDateTime createdAt,
    OffsetDateTime updatedAt,
    Long createdByUserId,
    String createdByUsername,
    Long lastModifiedByUserId,
    String lastModifiedByUsername,
    OffsetDateTime deactivatedAt,
    Long deactivatedByUserId,
    String deactivatedByUsername
) {
}
