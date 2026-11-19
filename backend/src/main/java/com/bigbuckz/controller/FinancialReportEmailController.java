package com.bigbuckz.controller;

import com.bigbuckz.service.FinancialReportEmailService;
import com.bigbuckz.dto.FinancialReportEmailRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/reports/financial")
public class FinancialReportEmailController {
    private final FinancialReportEmailService service;

    public FinancialReportEmailController(FinancialReportEmailService service) {
        this.service = service;
    }

    /** Optional recipient; defaults to the authenticated Manager's account email. */
    @PostMapping("/{report}/email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void email(Authentication auth, @PathVariable String report,
            @RequestParam(required = false) LocalDate asOf,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(defaultValue = "adjusted") String stage,
            @RequestBody(required = false) FinancialReportEmailRequest request) {
        service.send(auth.getName(), report, asOf, from, to,
            request == null ? null : request.recipientEmail(), stage);
    }
}
