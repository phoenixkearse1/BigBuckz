package com.bigbuckz.service;

import com.bigbuckz.dto.SecurityAnswerRequest;
import com.bigbuckz.model.User;
import com.bigbuckz.model.UserRequest;
import com.bigbuckz.repository.UserRequestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

@Service
public class UserRequestService {

    private final UserRequestRepository userRequestRepository;
    private final UserService userService;
    private final EmailService emailService;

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

    public UserRequest getRequestById(Long id) {
        return userRequestRepository.findById(id)
            .orElseThrow(() ->
                new IllegalArgumentException(
                    "User request not found."
                )
            );
    }

    @Transactional
    public User approveRequest(
        Long id,
        String roleName,
        String password,
        List<SecurityAnswerRequest> securityAnswers
    ) {
        UserRequest request = getRequestById(id);

        if (!"PENDING".equalsIgnoreCase(
            request.getRequestStatus()
        )) {
            throw new IllegalArgumentException(
                "Only pending requests can be approved."
            );
        }

        User user = userService.createUser(
            request.getFirstName(),
            request.getLastName(),
            request.getEmail(),
            request.getAddress(),
            request.getDateOfBirth(),
            password,
            roleName,
            securityAnswers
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

