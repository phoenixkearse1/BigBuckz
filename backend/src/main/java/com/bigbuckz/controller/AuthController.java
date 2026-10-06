package com.bigbuckz.controller;

import com.bigbuckz.dto.*;
import com.bigbuckz.model.User;
import com.bigbuckz.service.AuthenticationService;
import com.bigbuckz.service.PasswordRecoveryService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@CrossOrigin(
    origins = "http://localhost:5500",
    allowCredentials = "true")
public class AuthController {

    private final AuthenticationService authenticationService;
    private final PasswordRecoveryService passwordRecoveryService;

    public AuthController(
        AuthenticationService authenticationService,
        PasswordRecoveryService passwordRecoveryService
    ) {
        this.authenticationService = authenticationService;
        this.passwordRecoveryService = passwordRecoveryService;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(
        @RequestBody LoginRequest request,
        HttpSession session
    ) {
        User user = authenticationService.authenticate(
            request.getUsername(),
            request.getPassword()
        );

        session.setAttribute(
            "userId",
            user.getId()
        );

        session.setAttribute(
            "username",
            user.getUsername()
        );

        session.setAttribute(
            "role",
            user.getRole().getName()
        );

        LoginResponse response = new LoginResponse(
            user.getId(),
            user.getUsername(),
            user.getFirstName(),
            user.getLastName(),
            user.getRole().getName(),
            user.getAccountStatus(),
            user.getProfileImageUrl()
        );

        return ResponseEntity.ok(response);
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<List<SecurityQuestionResponse>>
        forgotPassword(
            @RequestBody ForgotPasswordRequest request
        ) {

        return ResponseEntity.ok(
            passwordRecoveryService.getSecurityQuestions(
                request.getEmail(),
                request.getUserId()
            )
        );
    }

    @PostMapping("/verify-security-answers")
    public ResponseEntity<SecurityVerificationResponse>
        verifySecurityAnswers(
            @RequestBody VerifySecurityAnswersRequest request
        ) {

        String token =
            passwordRecoveryService.verifySecurityAnswers(
                request.getUserId(),
                request.getAnswers()
            );

        return ResponseEntity.ok(
            new SecurityVerificationResponse(
                "Security answers verified.",
                token
            )
        );
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, String>>
        resetPassword(
            @RequestBody ResetPasswordRequest request
        ) {

        passwordRecoveryService.resetPassword(
            request.getUserId(),
            request.getResetToken(),
            request.getNewPassword()
        );

        return ResponseEntity.ok(
            Map.of(
                "message",
                "Password reset successfully."
            )
        );
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(
        HttpServletRequest request
    ) {

        HttpSession session =
            request.getSession(false);

        if (session != null) {
            session.invalidate();
        }

        return ResponseEntity.ok(
            Map.of(
                "message",
                "Logged out successfully."
            )
        );
    }

    @GetMapping("/me")
    public ResponseEntity<Map<String, String>> me(
        HttpServletRequest request
    ) {
        HttpSession session = request.getSession(false);

        if (session == null
            || org.springframework.security.core.context
                .SecurityContextHolder.getContext()
                .getAuthentication() == null) {

            return ResponseEntity.status(401).build();
        }

        return ResponseEntity.ok(
            Map.of(
            "username",
                session.getAttribute("username").toString()
            )
        );
    }
}
