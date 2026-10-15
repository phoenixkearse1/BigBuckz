package com.bigbuckz.controller;

import com.bigbuckz.dto.AccountEventResponse;
import com.bigbuckz.dto.AccountRequest;
import com.bigbuckz.dto.AccountResponse;
import com.bigbuckz.service.AccountService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping
    public ResponseEntity<List<AccountResponse>> getAccounts(
        @RequestParam(required = false) String q,
        @RequestParam(required = false) String category,
        @RequestParam(required = false) String subcategory,
        @RequestParam(required = false) Boolean active,
        @RequestParam(required = false) BigDecimal minBalance,
        @RequestParam(required = false) BigDecimal maxBalance
    ) {
        return ResponseEntity.ok(
            accountService.getAccounts(
                q,
                category,
                subcategory,
                active,
                minBalance,
                maxBalance
            )
        );
    }

    @GetMapping("/categories")
    public ResponseEntity<List<Map<String, Object>>> getCategories() {
        return ResponseEntity.ok(
            accountService.getCategories()
        );
    }

    @GetMapping("/subcategories")
    public ResponseEntity<List<Map<String, Object>>> getSubcategories(
        @RequestParam(required = false) Short categoryId
    ) {
        return ResponseEntity.ok(
            accountService.getSubcategories(categoryId)
        );
    }

    @GetMapping("/{id}")
    public ResponseEntity<AccountResponse> getAccount(
        @PathVariable Long id
    ) {
        return ResponseEntity.ok(
            accountService.getAccountById(id)
        );
    }

    @GetMapping("/{id}/events")
    public ResponseEntity<List<AccountEventResponse>> getAccountEvents(
        @PathVariable Long id
    ) {
        return ResponseEntity.ok(
            accountService.getAccountEvents(id)
        );
    }

    @PostMapping
    public ResponseEntity<AccountResponse> createAccount(
        @RequestBody AccountRequest request,
        Authentication authentication
    ) {
        return ResponseEntity.ok(
            accountService.createAccount(
                request,
                authentication.getName()
            )
        );
    }

    @PutMapping("/{id}")
    public ResponseEntity<AccountResponse> updateAccount(
        @PathVariable Long id,
        @RequestBody AccountRequest request,
        Authentication authentication
    ) {
        return ResponseEntity.ok(
            accountService.updateAccount(
                id,
                request,
                authentication.getName()
            )
        );
    }

    @PutMapping("/{id}/deactivate")
    public ResponseEntity<AccountResponse> deactivateAccount(
        @PathVariable Long id,
        Authentication authentication
    ) {
        return ResponseEntity.ok(
            accountService.deactivateAccount(
                id,
                authentication.getName()
            )
        );
    }

    @PutMapping("/{id}/reactivate")
    public ResponseEntity<AccountResponse> reactivateAccount(
        @PathVariable Long id,
        Authentication authentication
    ) {
        return ResponseEntity.ok(
            accountService.reactivateAccount(
                id,
                authentication.getName()
            )
        );
    }
}
