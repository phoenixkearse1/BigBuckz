package com.bigbuckz.dto;

import java.util.List;

public record JournalDetailResponse(JournalResponse journal, List<JournalLineResponse> lines, String entryKind) {
    /** Source compatibility for existing Java callers. Service responses always supply the persisted kind. */
    public JournalDetailResponse(JournalResponse journal, List<JournalLineResponse> lines) {
        this(journal, lines, null);
    }
}
