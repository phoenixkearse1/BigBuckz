package com.bigbuckz.controller;

import com.bigbuckz.dto.UserResponse;
import com.bigbuckz.model.User;
import com.bigbuckz.service.ProfileImageStorageService;
import com.bigbuckz.service.UserService;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/profile")
public class ProfileController {

    private final ProfileImageStorageService profileImageStorageService;
    private final UserService userService;

    public ProfileController(
        ProfileImageStorageService profileImageStorageService,
        UserService userService
    ) {
        this.profileImageStorageService =
            profileImageStorageService;
        this.userService =
            userService;
    }

    @GetMapping("/me")
    public ResponseEntity<UserResponse> getCurrentUser(
        HttpSession session
    ) {
        Long userId = getSessionUserId(session);
        return ResponseEntity.ok(
            new UserResponse(userService.getUserById(userId))
        );
    }

    @PostMapping("/image")
    public ResponseEntity<Map<String, Object>> uploadProfileImage(
        @RequestParam("file") MultipartFile file,
        HttpSession session
    ) throws Exception {

        Long userId = getSessionUserId(session);

        String imageUrl =
            profileImageStorageService
                .uploadProfileImage(
                    userId,
                    file
                );

        User user =
            userService.updateProfileImage(
                userId,
                imageUrl
            );

        return ResponseEntity.ok(
            Map.of(
                "message",
                "Profile image uploaded successfully.",
                "profileImageUrl",
                user.getProfileImageUrl()
            )
        );
    }

    private Long getSessionUserId(HttpSession session) {
        Long userId = (Long) session.getAttribute("userId");

        if (userId == null) {
            throw new IllegalStateException(
                "Authenticated user session not found."
            );
        }

        return userId;
    }
}
