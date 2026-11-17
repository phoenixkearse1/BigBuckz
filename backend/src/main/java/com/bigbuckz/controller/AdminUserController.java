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
        // Never attempt delivery to demonstrative reserved domains such as bigbuckz.test.
        // Failure is a user-facing validation problem, not a 500 internal error.
        if (request == null || request.getSubject() == null || request.getSubject().isBlank()
                || request.getSubject().length() > 200
                || request.getSubject().codePoints().anyMatch(Character::isISOControl)
                || request.getMessage() == null || request.getMessage().isBlank()
                || request.getMessage().length() > 10000) {
            return ResponseEntity.badRequest().body(java.util.Map.of(
                "error", "A valid subject and message are required."));
        }
        User user = userService.getUserById(id);
        String destination = user.getEmail() == null ? "" : user.getEmail().trim();
        String domain = destination.contains("@")
            ? destination.substring(destination.lastIndexOf('@') + 1).toLowerCase(java.util.Locale.ROOT) : "";
        if (destination.isEmpty() || domain.isEmpty() || domain.equals("localhost")
                || domain.endsWith(".test") || domain.endsWith(".invalid")
                || domain.endsWith(".example") || domain.equals("example.com")
                || domain.equals("example.net") || domain.equals("example.org")) {
            return ResponseEntity.unprocessableEntity().body(java.util.Map.of(
                "error", "This user has a demonstration email address. Update their email to a real deliverable address before sending."));
        }
        try {
            jakarta.mail.internet.InternetAddress address =
                new jakarta.mail.internet.InternetAddress(destination, true);
            address.validate();
            if (address.isGroup() || !destination.equals(address.getAddress())) {
                return ResponseEntity.badRequest().body(java.util.Map.of(
                    "error", "The recipient email address is invalid."));
            }
        } catch (jakarta.mail.internet.AddressException ex) {
            return ResponseEntity.badRequest().body(java.util.Map.of(
                "error", "The recipient email address is invalid."));
        }

        try {
            emailService.sendEmail(user, "ADMIN_MESSAGE", destination,
                request.getSubject().trim(), request.getMessage().trim());
        } catch (RuntimeException ex) {
            // The delivery service records failure. Do not expose provider tokens,
            // internal exceptions, or recipient data through an HTTP 500 response.
            return ResponseEntity.status(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE)
                .body(java.util.Map.of("error",
                    "Email delivery is unavailable. Check the configured sender domain and email provider logs."));
        }
        return ResponseEntity.ok(java.util.Map.of("message", "Email sent successfully."));
    }
}
