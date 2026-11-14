package com.bigbuckz.dto;

/** Optional explicit recipient for a Manager-authorized report email. */
public record FinancialReportEmailRequest(String recipientEmail) {}
