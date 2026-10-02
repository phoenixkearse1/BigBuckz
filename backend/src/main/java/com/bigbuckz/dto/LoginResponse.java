package com.bigbuckz.dto;

public class LoginResponse {

    private Long userId;
    private String username;
    private String firstName;
    private String lastName;
    private String role;
    private String accountStatus;
    private String profileImageUrl;

    public LoginResponse(
        Long userId,
        String username,
        String firstName,
        String lastName,
        String role,
        String accountStatus,
        String profileImageUrl
    ) {
        this.userId = userId;
        this.username = username;
        this.firstName = firstName;
        this.lastName = lastName;
        this.role = role;
        this.accountStatus = accountStatus;
        this.profileImageUrl = profileImageUrl;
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

    public String getRole() {
        return role;
    }

    public String getAccountStatus() {
        return accountStatus;
    }

    public String getProfileImageUrl() {
        return profileImageUrl;
    }
}
