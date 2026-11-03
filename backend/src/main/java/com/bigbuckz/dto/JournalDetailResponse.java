package com.bigbuckz.dto;

import java.util.List;

public record JournalDetailResponse(JournalResponse journal, List<JournalLineResponse> lines) {}
