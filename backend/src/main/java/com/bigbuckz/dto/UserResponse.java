package com.bigbuckz.dto;

import com.bigbuckz.model.User;

import java.time.LocalDate;
import java.time.OffsetDateTime;

public class UserResponse {

    private Long id;
    private String username;
    private String firstName;
    private String lastName;
    private String email;
    private String address;
    private LocalDate dateOfBirth;
    private String profileImageUrl;
    private String role;
    private String accountStatus;
    private Short failedLoginAttempts;
    private OffsetDateTime passwordCreatedAt;
    private OffsetDateTime passwordExpiresAt;
    private OffsetDateTime suspensionStart;
    private OffsetDateTime suspensionEnd;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    public UserResponse(User user) {
        this.id = user.getId();
        this.username = user.getUsername();
        this.firstName = user.getFirstName();
        this.lastName = user.getLastName();
        this.email = user.getEmail();
        this.address = user.getAddress();
        this.dateOfBirth = user.getDateOfBirth();
        this.profileImageUrl = user.getProfileImageUrl();
        this.role = user.getRole().getName();
        this.accountStatus = user.getAccountStatus();
        this.failedLoginAttempts = user.getFailedLoginAttempts();
        this.passwordCreatedAt = user.getPasswordCreatedAt();
        this.passwordExpiresAt = user.getPasswordExpiresAt();
        this.suspensionStart = user.getSuspensionStart();
        this.suspensionEnd = user.getSuspensionEnd();
        this.createdAt = user.getCreatedAt();
        this.updatedAt = user.getUpdatedAt();
    }

    public Long getId() {
        return id;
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

    public String getAddress() {
        return address;
    }

    public LocalDate getDateOfBirth() {
        return dateOfBirth;
    }

    public String getProfileImageUrl() {
        return profileImageUrl;
    }

    public String getRole() {
        return role;
    }

    public String getAccountStatus() {
        return accountStatus;
    }

    public Short getFailedLoginAttempts() {
        return failedLoginAttempts;
    }

    public OffsetDateTime getPasswordCreatedAt() {
        return passwordCreatedAt;
    }

    public OffsetDateTime getPasswordExpiresAt() {
        return passwordExpiresAt;
    }

    public OffsetDateTime getSuspensionStart() {
        return suspensionStart;
    }

    public OffsetDateTime getSuspensionEnd() {
        return suspensionEnd;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
