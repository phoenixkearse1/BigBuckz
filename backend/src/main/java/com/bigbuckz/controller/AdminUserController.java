package com.bigbuckz.controller;

import com.bigbuckz.dto.AdminEmailRequest;
import com.bigbuckz.dto.CreateUserRequest;
import com.bigbuckz.dto.SuspensionRequest;
import com.bigbuckz.dto.UpdateUserRequest;
import com.bigbuckz.dto.UserResponse;
import com.bigbuckz.model.User;
import com.bigbuckz.service.UserService;
import com.bigbuckz.service.EmailService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    private final UserService userService;
    private final EmailService emailService;

    public AdminUserController(
        UserService userService,
        EmailService emailService
    ) {
        this.userService = userService;
        this.emailService = emailService;
    }

    @GetMapping
    public ResponseEntity<List<UserResponse>> getAllUsers() {

        List<UserResponse> users =
            userService.getAllUsers()
                .stream()
                .map(UserResponse::new)
                .toList();

        return ResponseEntity.ok(users);
    }

    @GetMapping("/security-questions")
    public ResponseEntity<?> getSecurityQuestions() {
        return ResponseEntity.ok(
            userService.getAllSecurityQuestions()
        );
    }

    @GetMapping("/{id}")
    public ResponseEntity<UserResponse> getUserById(
        @PathVariable Long id
    ) {
        return ResponseEntity.ok(
            new UserResponse(
                userService.getUserById(id)
            )
        );
    }

    @PostMapping
    public ResponseEntity<UserResponse> createUser(
        @RequestBody CreateUserRequest request
    ) {
        if (
            request.getSecurityAnswers() == null ||
            request.getSecurityAnswers().isEmpty()
        ) {
            throw new IllegalArgumentException(
                "Security question answers are required."
            );
        }

        User user = userService.createUser(
            request.getFirstName(),
            request.getLastName(),
            request.getEmail(),
            request.getAddress(),
            request.getDateOfBirth(),
            request.getPassword(),
            request.getRoleName(),
            request.getSecurityAnswers()
        );

        return ResponseEntity.ok(
            new UserResponse(user)
        );
    }

    @PutMapping("/{id}")
    public ResponseEntity<UserResponse> updateUser(
        @PathVariable Long id,
        @RequestBody UpdateUserRequest request
    ) {
        User user = userService.updateUser(
            id,
            request.getFirstName(),
            request.getLastName(),
            request.getEmail(),
            request.getAddress(),
            request.getDateOfBirth(),
            request.getRoleName()
        );

        return ResponseEntity.ok(
            new UserResponse(user)
        );
    }

    @PutMapping("/{id}/activate")
    public ResponseEntity<UserResponse> activateUser(
        @PathVariable Long id
    ) {
        return ResponseEntity.ok(
            new UserResponse(
                userService.activateUser(id)
            )
        );
    }

    @PutMapping("/{id}/deactivate")
    public ResponseEntity<UserResponse> deactivateUser(
        @PathVariable Long id
    ) {
        return ResponseEntity.ok(
            new UserResponse(
                userService.deactivateUser(id)
            )
        );
    }

    @PutMapping("/{id}/suspend")
    public ResponseEntity<UserResponse> suspendUser(
        @PathVariable Long id,
        @RequestBody SuspensionRequest request
    ) {
        return ResponseEntity.ok(
            new UserResponse(
                userService.suspendUser(
                    id,
                    request.getSuspensionStart(),
                    request.getSuspensionEnd()
                )
            )
        );
    }

    @PostMapping("/{id}/email")
    public ResponseEntity<?> emailUser(
        @PathVariable Long id,
        @RequestBody AdminEmailRequest request
    ) {
        User user = userService.getUserById(id);

        emailService.sendEmail(
            user,
            "ADMIN_MESSAGE",
            user.getEmail(),
            request.getSubject(),
            request.getMessage()
        );

        return ResponseEntity.ok(
            java.util.Map.of(
                "message",
                "Email sent successfully."
            )
        );
    }
}
