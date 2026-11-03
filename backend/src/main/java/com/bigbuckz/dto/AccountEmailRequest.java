package com.bigbuckz.dto;

public record AccountEmailRequest(Long recipientUserId, String subject, String message) {}
