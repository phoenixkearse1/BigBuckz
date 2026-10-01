package com.bigbuckz.service;

import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

@Service
public class UsernameService {

    public String generateUsername(
        String firstName,
        String lastName,
        LocalDate createdDate
    ) {
        if (firstName == null || firstName.isBlank()) {
            throw new IllegalArgumentException("First name is required.");
        }

        if (lastName == null || lastName.isBlank()) {
            throw new IllegalArgumentException("Last name is required.");
        }

        if (createdDate == null) {
            createdDate = LocalDate.now();
        }

        String firstInitial =
            firstName.substring(0, 1).toLowerCase();

        String cleanedLastName =
            lastName.replaceAll("[^A-Za-z]", "").toLowerCase();

        String monthYear =
            createdDate.format(DateTimeFormatter.ofPattern("MMyy"));

        return firstInitial + cleanedLastName + monthYear;
    }
}
