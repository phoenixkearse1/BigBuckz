package com.bigbuckz.dto;

import java.time.OffsetDateTime;

/** Public metadata intentionally excludes bucket names, object paths and storage URLs. */
public record JournalAttachmentResponse(Long id, Long journalEntryId, String originalFilename,
    String mimeType, Long fileSizeBytes, Long uploadedByUserId, OffsetDateTime uploadedAt) {}
