package com.bigbuckz.controller;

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
@CrossOrigin(
    origins = "http://localhost:5500",
    allowCredentials = "true")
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

    @PostMapping("/image")
    public ResponseEntity<Map<String, Object>> uploadProfileImage(
        @RequestParam("file") MultipartFile file,
        HttpSession session
    ) throws Exception {

        Long userId =
            (Long) session.getAttribute("userId");

        if (userId == null) {
            throw new IllegalStateException(
                "Authenticated user session not found."
            );
        }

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
}
