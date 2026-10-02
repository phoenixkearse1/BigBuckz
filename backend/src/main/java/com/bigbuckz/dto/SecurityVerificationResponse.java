package com.bigbuckz.dto;

public class SecurityVerificationResponse {

    private String message;
    private String resetToken;

    public SecurityVerificationResponse(
        String message,
        String resetToken
    ) {
        this.message = message;
        this.resetToken = resetToken;
    }

    public String getMessage() {
        return message;
    }

    public String getResetToken() {
        return resetToken;
    }
}
