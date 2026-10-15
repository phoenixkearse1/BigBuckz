package com.bigbuckz.dto;

import java.time.OffsetDateTime;

public record AccountEventResponse(
    Long eventId,
    Long accountId,
    Integer accountNumber,
    String accountName,
    String eventType,
    String beforeData,
    String afterData,
    Long changedByUserId,
    String changedByUsername,
    OffsetDateTime changedAt
) {
}
