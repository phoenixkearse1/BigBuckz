package com.bigbuckz.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;

@Service
public class ProfileImageStorageService {

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @Value("${SUPABASE_URL}")
    private String supabaseUrl;

    @Value("${SUPABASE_SERVICE_ROLE_KEY}")
    private String serviceRoleKey;

    @Value("${SUPABASE_PROFILE_BUCKET:profile-images}")
    private String bucketName;

    public String uploadProfileImage(
        Long userId,
        MultipartFile file
    ) throws Exception {

        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException(
                "Profile image is required."
            );
        }

        String contentType = file.getContentType();

        if (
            contentType == null ||
            !contentType.startsWith("image/")
        ) {
            throw new IllegalArgumentException(
                "Only image files are allowed."
            );
        }

        String extension = getExtension(
            file.getOriginalFilename()
        );

        String fileName =
            "users/" +
            userId +
            "/" +
            UUID.randomUUID() +
            extension;

        String uploadUrl =
            supabaseUrl +
            "/storage/v1/object/" +
            bucketName +
            "/" +
            fileName;

        HttpRequest request =
            HttpRequest.newBuilder()
                .uri(URI.create(uploadUrl))
                .header(
                    "Authorization",
                    "Bearer " + serviceRoleKey
                )
                .header(
                    "apikey",
                    serviceRoleKey
                )
                .header(
                    "Content-Type",
                    contentType
                )
                .POST(
                    HttpRequest.BodyPublishers.ofByteArray(
                        file.getBytes()
                    )
                )
                .build();

        HttpResponse<String> response =
            httpClient.send(
                request,
                HttpResponse.BodyHandlers.ofString()
            );

        if (
            response.statusCode() < 200 ||
            response.statusCode() >= 300
        ) {
            throw new IllegalStateException(
                "Profile image upload failed: " +
                response.body()
            );
        }

        return supabaseUrl +
            "/storage/v1/object/public/" +
            bucketName +
            "/" +
            fileName;
    }

    private String getExtension(
        String originalFilename
    ) {
        if (
            originalFilename == null ||
            !originalFilename.contains(".")
        ) {
            return "";
        }

        return originalFilename.substring(
            originalFilename.lastIndexOf(".")
        );
    }
}
