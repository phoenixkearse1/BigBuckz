package com.bigbuckz.controller;

import com.bigbuckz.dto.LoginRequest;
import com.bigbuckz.dto.LoginResponse;
import com.bigbuckz.model.User;
import com.bigbuckz.service.AuthenticationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@CrossOrigin(origins = "*")
public class AuthController {

    private final AuthenticationService authenticationService;

    public AuthController(
        AuthenticationService authenticationService
    ) {
        this.authenticationService = authenticationService;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(
        @RequestBody LoginRequest request
    ) {
        User user = authenticationService.authenticate(
            request.getUsername(),
            request.getPassword()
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
}
