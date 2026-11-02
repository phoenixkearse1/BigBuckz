package com.bigbuckz.controller;

import com.bigbuckz.dto.AccountLedgerResponse;
import com.bigbuckz.service.LedgerService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/accounts/{id}/ledger")
public class LedgerController {
    private final LedgerService service;

    public LedgerController(LedgerService service) { this.service = service; }

    @GetMapping
    public AccountLedgerResponse get(Authentication auth, @PathVariable long id,
            @RequestParam(required=false) LocalDate from, @RequestParam(required=false) LocalDate to,
            @RequestParam(required=false) String accountName, @RequestParam(required=false) BigDecimal amount,
            @RequestParam(defaultValue="100") int limit, @RequestParam(defaultValue="0") int offset) {
        return service.get(auth.getName(),id,from,to,accountName,amount,limit,offset);
    }
}
