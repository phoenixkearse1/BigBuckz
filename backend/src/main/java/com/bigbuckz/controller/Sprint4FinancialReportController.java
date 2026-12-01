package com.bigbuckz.controller;

import com.bigbuckz.dto.Sprint4FinancialReportDtos.*;
import com.bigbuckz.report.FinancialReportPdf;
import com.bigbuckz.service.Sprint4FinancialReportService;
import org.springframework.security.core.Authentication;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import java.nio.charset.StandardCharsets;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.List;

/** Read-only Sprint 4 reporting API. Manager-only authorization is enforced by SecurityConfig AND service. */
@RestController
@RequestMapping("/api/reports/financial")
public class Sprint4FinancialReportController {
    private final Sprint4FinancialReportService service;
    public Sprint4FinancialReportController(Sprint4FinancialReportService service) {
        this.service=service;
    }

    @GetMapping("/trial-balance")
    public List<TrialBalanceLine> trialBalance(Authentication auth,@RequestParam LocalDate asOf) {
        return service.trialBalance(auth.getName(),asOf);
    }

    @GetMapping("/post-closing-trial-balance")
    public PostClosingTrialBalance postClosingTrialBalance(Authentication auth, @RequestParam LocalDate asOf) {
        return service.postClosingTrialBalance(auth.getName(), asOf);
    }

    @GetMapping("/post-closing-trial-balance/download")
    public ResponseEntity<byte[]> postClosingTrialBalanceDownload(Authentication auth, @RequestParam LocalDate asOf,
            @RequestParam(defaultValue = "html") String format) {
        validateFormat(format);
        return download("post-closing-trial-balance-" + asOf, service.postClosingTrialBalanceHtml(auth.getName(), asOf), format);
    }

    @GetMapping("/income-statement")
    public List<IncomeStatementLine> incomeStatement(Authentication auth,
            @RequestParam LocalDate from,@RequestParam LocalDate to) {
        return service.incomeStatement(auth.getName(),from,to);
    }

    @GetMapping("/balance-sheet")
    public List<BalanceSheetLine> balanceSheet(Authentication auth,@RequestParam LocalDate asOf) {
        return service.balanceSheet(auth.getName(),asOf);
    }

    @GetMapping("/retained-earnings")
    public RetainedEarnings retainedEarnings(Authentication auth,
            @RequestParam LocalDate from,@RequestParam LocalDate to) {
        return service.retainedEarnings(auth.getName(),from,to);
    }

    @GetMapping("/summary")
    public FinancialSummary summary(Authentication auth,
            @RequestParam LocalDate from,@RequestParam LocalDate to) {
        return service.summary(auth.getName(),from,to);
    }

    @GetMapping("/trial-balance/download")
    public ResponseEntity<byte[]> trialBalanceDownload(Authentication auth, @RequestParam LocalDate asOf,
            @RequestParam(defaultValue = "html") String format) {
        validateFormat(format);
        return download("trial-balance-" + asOf, service.trialBalanceHtml(auth.getName(), asOf), format);
    }

    @GetMapping("/income-statement/download")
    public ResponseEntity<byte[]> incomeStatementDownload(Authentication auth,
            @RequestParam LocalDate from, @RequestParam LocalDate to,
            @RequestParam(defaultValue = "html") String format) {
        validateFormat(format);
        return download("income-statement-" + from + "-" + to,
            service.incomeStatementHtml(auth.getName(), from, to), format);
    }

    @GetMapping("/balance-sheet/download")
    public ResponseEntity<byte[]> balanceSheetDownload(Authentication auth, @RequestParam LocalDate asOf,
            @RequestParam(defaultValue = "html") String format) {
        validateFormat(format);
        return download("balance-sheet-" + asOf, service.balanceSheetHtml(auth.getName(), asOf), format);
    }

    @GetMapping("/retained-earnings/download")
    public ResponseEntity<byte[]> retainedEarningsDownload(Authentication auth,
            @RequestParam LocalDate from, @RequestParam LocalDate to,
            @RequestParam(defaultValue = "html") String format) {
        validateFormat(format);
        return download("retained-earnings-" + from + "-" + to,
            service.retainedEarningsHtml(auth.getName(), from, to), format);
    }

    private static void validateFormat(String format) {
        if (!"html".equals(format) && !"pdf".equals(format))
            throw new com.bigbuckz.exception.JournalOperationException(
                org.springframework.http.HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    private static ResponseEntity<byte[]> download(String filename, String html, String format) {
        boolean pdf = "pdf".equals(format);
        byte[] body = pdf ? new FinancialReportPdf().render(html) : html.getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
            .contentType(pdf ? MediaType.APPLICATION_PDF : new MediaType("text", "html", StandardCharsets.UTF_8))
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "." + format + "\"")
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .header("X-Content-Type-Options", "nosniff")
            .header("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; sandbox")
            .body(body);
    }

}
