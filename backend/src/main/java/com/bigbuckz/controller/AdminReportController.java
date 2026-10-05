package com.bigbuckz.controller;

import com.bigbuckz.dto.PasswordExpirationResponse;
import com.bigbuckz.dto.UserResponse;
import com.bigbuckz.service.PasswordExpirationService;
import com.bigbuckz.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/reports")
public class AdminReportController {

    private final PasswordExpirationService passwordExpirationService;
    private final UserService userService;

    public AdminReportController(
        PasswordExpirationService passwordExpirationService,
        UserService userService
    ) {
        this.passwordExpirationService = passwordExpirationService;
        this.userService = userService;
    }

    @GetMapping("/users")
    public ResponseEntity<List<UserResponse>> getAllUsersReport() {
        List<UserResponse> response =
            userService.getAllUsers()
                .stream()
                .map(UserResponse::new)
                .toList();

        return ResponseEntity.ok(response);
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
