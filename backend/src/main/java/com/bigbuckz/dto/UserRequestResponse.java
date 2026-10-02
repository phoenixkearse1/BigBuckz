package com.bigbuckz.dto;

import com.bigbuckz.model.UserRequest;

import java.time.LocalDate;
import java.time.OffsetDateTime;

public class UserRequestResponse {

    private Long id;
    private String firstName;
    private String lastName;
    private String email;
    private String address;
    private LocalDate dateOfBirth;
    private String requestStatus;
    private OffsetDateTime createdAt;
    private OffsetDateTime reviewedAt;

    public UserRequestResponse(UserRequest request) {
        this.id = request.getId();
        this.firstName = request.getFirstName();
        this.lastName = request.getLastName();
        this.email = request.getEmail();
        this.address = request.getAddress();
        this.dateOfBirth = request.getDateOfBirth();
        this.requestStatus = request.getRequestStatus();
        this.createdAt = request.getCreatedAt();
        this.reviewedAt = request.getReviewedAt();
    }

    public Long getId() {
        return id;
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

    public String getRequestStatus() {
        return requestStatus;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getReviewedAt() {
        return reviewedAt;
    }
}
