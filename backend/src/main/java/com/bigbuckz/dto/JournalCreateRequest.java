package com.bigbuckz.dto;

import java.time.LocalDate;
public record JournalCreateRequest(LocalDate entryDate, String description) {}
