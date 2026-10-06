package com.bigbuckz.service;

import com.bigbuckz.model.User;
import com.bigbuckz.model.UserRequest;
import com.bigbuckz.repository.UserRequestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.security.SecureRandom;

@Service
public class UserRequestService {

    private final UserRequestRepository userRequestRepository;
    private final UserService userService;
    private final EmailService emailService;
    private static final SecureRandom RANDOM = new SecureRandom();

    public UserRequestService(
        UserRequestRepository userRequestRepository,
        UserService userService,
        EmailService emailService
    ) {
        this.userRequestRepository = userRequestRepository;
        this.userService = userService;
        this.emailService = emailService;
    }

    public UserRequest submitRequest(
        String firstName,
        String lastName,
        String email,
        String address,
        java.time.LocalDate dateOfBirth
    ) {
        UserRequest request = new UserRequest();

        request.setFirstName(firstName);
        request.setLastName(lastName);
        request.setEmail(email);
        request.setAddress(address);
        request.setDateOfBirth(dateOfBirth);
        request.setRequestStatus("PENDING");

        return userRequestRepository.save(request);
    }

    public List<UserRequest> getAllRequests() {
        return userRequestRepository.findAll();
    }

    public List<UserRequest> getPendingRequests() {
        return userRequestRepository.findByRequestStatus("PENDING");
    }


public List<UserRequest> getRecentRequests() {
    return userRequestRepository.findAll()
        .stream()
        .sorted((a, b) -> {
            OffsetDateTime timeA =
                a.getReviewedAt() != null
                    ? a.getReviewedAt()
                    : a.getCreatedAt();

            OffsetDateTime timeB =
                b.getReviewedAt() != null
                    ? b.getReviewedAt()
                    : b.getCreatedAt();

            return timeB.compareTo(timeA);
        })
        .limit(10)
        .toList();
}


    public UserRequest getRequestById(Long id) {
        return userRequestRepository.findById(id)
            .orElseThrow(() ->
                new IllegalArgumentException(
                    "User request not found."
                )
            );
    }

    public String generateTemporaryPassword() {
    String letters =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    String numbers = "0123456789";
    String specials = "!@#$%&*";

    String all = letters + numbers + specials;

    StringBuilder password = new StringBuilder();

    // Password must start with a letter.
    password.append(
        letters.charAt(RANDOM.nextInt(letters.length()))
    );

    // Guarantee a number and special character.
    password.append(
        numbers.charAt(RANDOM.nextInt(numbers.length()))
    );

    password.append(
        specials.charAt(RANDOM.nextInt(specials.length()))
    );

    // Fill the remaining characters.
    for (int i = 3; i < 16; i++) {
        password.append(
            all.charAt(RANDOM.nextInt(all.length()))
        );
    }

    return password.toString();
    
    }


    @Transactional
    public User approveRequest(
        Long id,
        String roleName
    ) {
        UserRequest request = getRequestById(id);

        if (!"PENDING".equalsIgnoreCase(
            request.getRequestStatus()
        )) {
            throw new IllegalArgumentException(
                "Only pending requests can be approved."
            );
        }

        String temporaryPassword = generateTemporaryPassword();

        User user = userService.createUserPendingSetup(
            request.getFirstName(),
            request.getLastName(),
            request.getEmail(),
            request.getAddress(),
            request.getDateOfBirth(),
            temporaryPassword,
            roleName
        );

        request.setRequestStatus("APPROVED");
        request.setReviewedAt(
            OffsetDateTime.now()
        );

        userRequestRepository.save(request);

        return user;
    }

    public UserRequest rejectRequest(Long id) {
        UserRequest request = getRequestById(id);

        if (!"PENDING".equalsIgnoreCase(
            request.getRequestStatus()
        )) {
            throw new IllegalArgumentException(
                "Only pending requests can be rejected."
            );
        }

        request.setRequestStatus("REJECTED");
        request.setReviewedAt(
            OffsetDateTime.now()
        );

        return userRequestRepository.save(request);
    }
}

