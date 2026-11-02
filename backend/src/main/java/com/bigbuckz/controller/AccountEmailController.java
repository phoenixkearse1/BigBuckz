package com.bigbuckz.controller;

import com.bigbuckz.dto.*;
import com.bigbuckz.service.AccountEmailService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/accounts/{accountId}")
public class AccountEmailController {
    private final AccountEmailService service;
    public AccountEmailController(AccountEmailService service) { this.service = service; }

    @GetMapping("/email-recipients")
    public List<AccountEmailRecipient> recipients(Authentication auth, @PathVariable long accountId) {
        return service.recipients(auth.getName(),accountId);
    }

    @PostMapping("/email")
    public Map<String,String> send(Authentication auth, @PathVariable long accountId, @RequestBody AccountEmailRequest request) {
        service.send(auth.getName(),accountId,request);
        return Map.of("message","Email sent successfully.");
    }
}
