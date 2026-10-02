package com.bigbuckz.dto;

import com.bigbuckz.model.User;

import java.time.OffsetDateTime;

public class PasswordExpirationResponse {

    private Long userId;
    private String username;
    private String firstName;
    private String lastName;
    private String email;
    private String role;
    private OffsetDateTime passwordCreatedAt;
    private OffsetDateTime passwordExpiresAt;

    public PasswordExpirationResponse(User user) {
        this.userId = user.getId();
        this.username = user.getUsername();
        this.firstName = user.getFirstName();
        this.lastName = user.getLastName();
        this.email = user.getEmail();
        this.role = user.getRole().getName();
        this.passwordCreatedAt = user.getPasswordCreatedAt();
        this.passwordExpiresAt = user.getPasswordExpiresAt();
    }

    public Long getUserId() {
        return userId;
    }

    public String getUsername() {
        return username;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public String getEmail() {
        return email;
    }

    public String getRole() {
        return role;
    }

    public OffsetDateTime getPasswordCreatedAt() {
        return passwordCreatedAt;
    }

    public OffsetDateTime getPasswordExpiresAt() {
        return passwordExpiresAt;
    }
}
