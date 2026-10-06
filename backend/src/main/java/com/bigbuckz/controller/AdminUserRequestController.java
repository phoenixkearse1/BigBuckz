package com.bigbuckz.controller;

import com.bigbuckz.dto.UserRequestApprovalRequest;
import com.bigbuckz.dto.UserRequestResponse;
import com.bigbuckz.dto.UserResponse;
import com.bigbuckz.model.User;
import com.bigbuckz.service.UserRequestService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/user-requests")
@CrossOrigin(
    origins = "http://localhost:5500",
    allowCredentials = "true")
public class AdminUserRequestController {

    private final UserRequestService userRequestService;

    public AdminUserRequestController(
        UserRequestService userRequestService
    ) {
        this.userRequestService = userRequestService;
    }

    @GetMapping
    public ResponseEntity<List<UserRequestResponse>>
        getAllRequests() {

        List<UserRequestResponse> requests =
            userRequestService.getAllRequests()
                .stream()
                .map(UserRequestResponse::new)
                .toList();

        return ResponseEntity.ok(requests);
    }

    @GetMapping("/pending")
    public ResponseEntity<List<UserRequestResponse>>
        getPendingRequests() {

        List<UserRequestResponse> requests =
            userRequestService.getPendingRequests()
                .stream()
                .map(UserRequestResponse::new)
                .toList();

        return ResponseEntity.ok(requests);
    }

    @GetMapping("/recent")
    public ResponseEntity<List<UserRequestResponse>>
        getRecentRequests() {

            List<UserRequestResponse> requests =
                userRequestService.getRecentRequests()
                    .stream()
                    .map(UserRequestResponse::new)
                    .toList();

            return ResponseEntity.ok(requests);
        }

    @PutMapping("/{id}/approve")
    public ResponseEntity<UserResponse>
        approveRequest(
            @PathVariable Long id,
            @RequestBody UserRequestApprovalRequest request
        ) {

        User user =
            userRequestService.approveRequest(
                id,
                request.getRoleName()
            );

        return ResponseEntity.ok(
            new UserResponse(user)
        );
    }

    @PutMapping("/{id}/reject")
    public ResponseEntity<UserRequestResponse>
        rejectRequest(
            @PathVariable Long id
        ) {

        return ResponseEntity.ok(
            new UserRequestResponse(
                userRequestService.rejectRequest(id)
            )
        );
    }
}
