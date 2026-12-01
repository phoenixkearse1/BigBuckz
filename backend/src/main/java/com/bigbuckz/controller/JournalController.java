package com.bigbuckz.controller;

import com.bigbuckz.dto.*;
import com.bigbuckz.service.JournalService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/journals")
public class JournalController {
    private final JournalService service;

    public JournalController(JournalService service) { this.service = service; }

    @GetMapping
    public List<JournalResponse> search(Authentication auth, @RequestParam(required=false) String status,
            @RequestParam(required=false) LocalDate from, @RequestParam(required=false) LocalDate to,
            @RequestParam(required=false) String accountName, @RequestParam(required=false) BigDecimal amount,
            @RequestParam(defaultValue="100") int limit, @RequestParam(defaultValue="0") int offset) {
        return service.search(auth.getName(), status, from, to, accountName, amount, limit, offset);
    }

    /** Separate adjustment-only register; supports the Sprint 4 status/search requirements. */
    @GetMapping("/adjustments")
    public List<JournalResponse> adjustingJournals(Authentication auth,
            @RequestParam(required=false) String status,
            @RequestParam(required=false) LocalDate from,
            @RequestParam(required=false) LocalDate to,
            @RequestParam(required=false) String accountName,
            @RequestParam(required=false) BigDecimal amount,
            @RequestParam(defaultValue="100") int limit,
            @RequestParam(defaultValue="0") int offset) {
        return service.searchAdjusting(auth.getName(),status,from,to,accountName,amount,limit,offset);
    }

    /** The only S4-specific write required from Phoenix's database integration.
     * Existing /api/journals/{id}/lines, /submit, /approve etc. stay authoritative.
     */
    @PostMapping("/adjustments")
    @ResponseStatus(HttpStatus.CREATED)
    public JournalDetailResponse createAdjustment(Authentication auth,@RequestBody JournalCreateRequest request) {
        return service.createAdjusting(auth.getName(),request);
    }

    @GetMapping("/account-summaries")
    public Map<Long, Map<String, List<String>>> accountSummaries(
            Authentication auth, @RequestParam List<Long> ids) {
        return service.accountSummaries(auth.getName(), ids);
    }

    @GetMapping("/{id}")
    public JournalDetailResponse get(Authentication auth, @PathVariable long id) {
        return service.get(auth.getName(), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public JournalDetailResponse create(Authentication auth, @RequestBody JournalCreateRequest request) {
        return service.create(auth.getName(), request);
    }

    @PostMapping("/closing")
    @ResponseStatus(HttpStatus.CREATED)
    public JournalDetailResponse createClosing(Authentication auth, @RequestBody JournalCreateRequest request) {
        return service.createClosing(auth.getName(), request);
    }

    @GetMapping("/{id}/closing-advice")
    public ClosingAdvice closingAdvice(Authentication auth, @PathVariable long id) {
        return service.closingAdvice(auth.getName(), id);
    }

    @PutMapping("/{id}")
    public JournalDetailResponse update(Authentication auth, @PathVariable long id, @RequestBody JournalCreateRequest request) {
        return service.update(auth.getName(), id, request);
    }

    @PostMapping("/{id}/lines")
    @ResponseStatus(HttpStatus.CREATED)
    public JournalDetailResponse addLine(Authentication auth, @PathVariable long id, @RequestBody JournalLineRequest request) {
        return service.addLine(auth.getName(), id, request);
    }

    @PutMapping("/{id}/lines/{lineId}")
    public JournalDetailResponse updateLine(Authentication auth, @PathVariable long id, @PathVariable long lineId,
                                             @RequestBody JournalLineRequest request) {
        return service.updateLine(auth.getName(), id, lineId, request);
    }

    @DeleteMapping("/{id}/lines/{lineId}")
    public JournalDetailResponse deleteLine(Authentication auth, @PathVariable long id, @PathVariable long lineId) {
        return service.deleteLine(auth.getName(), id, lineId);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteDraft(Authentication auth, @PathVariable long id) {
        service.deleteDraft(auth.getName(), id);
    }

    @PutMapping("/{id}/reset")
    public JournalDetailResponse reset(Authentication auth, @PathVariable long id) {
        return service.reset(auth.getName(), id);
    }

    @PutMapping("/{id}/submit")
    public JournalDetailResponse submit(Authentication auth, @PathVariable long id) {
        return service.submit(auth.getName(), id);
    }

    @PutMapping("/{id}/approve")
    public JournalDetailResponse approve(Authentication auth, @PathVariable long id) {
        return service.approve(auth.getName(), id);
    }

    @PutMapping("/{id}/reject")
    public JournalDetailResponse reject(Authentication auth, @PathVariable long id,
                                         @RequestBody JournalReviewRequest request) {
        return service.reject(auth.getName(), id, request);
    }
}
