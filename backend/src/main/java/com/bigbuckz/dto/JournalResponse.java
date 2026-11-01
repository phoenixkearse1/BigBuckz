package com.bigbuckz.dto;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
public record JournalResponse(Long id, LocalDate entryDate, String description, String status, Long createdByUserId, Long reviewedByUserId, String rejectionComment, OffsetDateTime submittedAt, OffsetDateTime reviewedAt, OffsetDateTime postedAt, long lineCount, BigDecimal totalDebits, BigDecimal totalCredits, boolean balanced) {}
