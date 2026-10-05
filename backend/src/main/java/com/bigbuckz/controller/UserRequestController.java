package com.bigbuckz.controller;

import com.bigbuckz.dto.UserRequestCreateRequest;
import com.bigbuckz.dto.UserRequestResponse;
import com.bigbuckz.model.UserRequest;
import com.bigbuckz.service.UserRequestService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/user-requests")
@CrossOrigin(
    origins = "http://localhost:5500",
    allowCredentials = "true")
public class UserRequestController {

    private final UserRequestService userRequestService;

    public UserRequestController(
        UserRequestService userRequestService
    ) {
        this.userRequestService = userRequestService;
    }

    @PostMapping
    public ResponseEntity<UserRequestResponse>
        submitRequest(
            @RequestBody UserRequestCreateRequest request
        ) {

        UserRequest created =
            userRequestService.submitRequest(
                request.getFirstName(),
                request.getLastName(),
                request.getEmail(),
                request.getAddress(),
                request.getDateOfBirth()
            );

        return ResponseEntity.ok(
            new UserRequestResponse(created)
        );
    }
}
