package com.bigbuckz.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/messages")
public class ErrorMessageController {

    private final JdbcTemplate jdbcTemplate;

    public ErrorMessageController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/{code}")
    public ResponseEntity<Map<String, String>> getMessage(
        @PathVariable String code
    ) {
        try {
            String message = jdbcTemplate.queryForObject(
                "SELECT message_text FROM error_messages WHERE message_code = ? AND active = TRUE",
                String.class,
                code
            );

            if (message == null || message.isBlank()) {
                return ResponseEntity.notFound().build();
            }

            return ResponseEntity.ok(Map.of(
                "code", code,
                "message", message
            ));
        } catch (Exception ignored) {
            return ResponseEntity.notFound().build();
        }
    }
}
