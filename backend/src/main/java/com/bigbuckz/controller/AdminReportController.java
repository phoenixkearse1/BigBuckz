package com.bigbuckz.controller;

import com.bigbuckz.dto.PasswordExpirationResponse;
import com.bigbuckz.service.PasswordExpirationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/reports")
@CrossOrigin(
    origins = "http://localhost:5500",
    allowCredentials = "true")
public class AdminReportController {

    private final PasswordExpirationService passwordExpirationService;

    public AdminReportController(
        PasswordExpirationService passwordExpirationService
    ) {
        this.passwordExpirationService =
            passwordExpirationService;
    }

    @GetMapping("/expired-passwords")
    public ResponseEntity<List<PasswordExpirationResponse>>
        getExpiredPasswords() {

        List<PasswordExpirationResponse> response =
            passwordExpirationService
                .getExpiredPasswordUsers()
                .stream()
                .map(PasswordExpirationResponse::new)
                .toList();

        return ResponseEntity.ok(response);
    }

    @GetMapping("/passwords-expiring-soon")
    public ResponseEntity<List<PasswordExpirationResponse>>
        getPasswordsExpiringSoon() {

        List<PasswordExpirationResponse> response =
            passwordExpirationService
                .getUsersWithPasswordsExpiringSoon()
                .stream()
                .map(PasswordExpirationResponse::new)
                .toList();

        return ResponseEntity.ok(response);
    }
}
