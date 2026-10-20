package com.bigbuckz.controller;

import com.bigbuckz.dto.*;
import com.bigbuckz.model.User;
import com.bigbuckz.service.AuthenticationService;
import com.bigbuckz.service.PasswordRecoveryService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthenticationService authenticationService;
    private final PasswordRecoveryService passwordRecoveryService;
    private final CsrfTokenRepository csrfTokenRepository;

    public AuthController(
        AuthenticationService authenticationService,
        PasswordRecoveryService passwordRecoveryService,
        CsrfTokenRepository csrfTokenRepository
    ) {
        this.authenticationService = authenticationService;
        this.passwordRecoveryService = passwordRecoveryService;
        this.csrfTokenRepository = csrfTokenRepository;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(
        @RequestBody LoginRequest request,
        HttpServletRequest httpRequest,
        HttpServletResponse httpResponse,
        HttpSession session
    ) {
        User user = authenticationService.authenticate(
            request.getUsername(),
            request.getPassword()
        );

        httpRequest.changeSessionId();
        // Discard the anonymous session token; account writes must use a post-login token.
        csrfTokenRepository.saveToken(null, httpRequest, httpResponse);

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
                request.getUserId(),
                request.getEmail()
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
}
