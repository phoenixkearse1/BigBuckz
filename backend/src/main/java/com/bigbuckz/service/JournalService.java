package com.bigbuckz.service;

import com.bigbuckz.dto.*;
import com.bigbuckz.exception.JournalOperationException;
import com.bigbuckz.model.User;
import com.bigbuckz.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;

@Service
@Transactional(readOnly = true)
public class JournalService {
    private final JournalRepository journals;
    private final JournalLineRepository lines;
    private final UserRepository users;

    public JournalService(JournalRepository journals, JournalLineRepository lines, UserRepository users) {
        this.journals = journals;
        this.lines = lines;
        this.users = users;
    }

    public List<JournalResponse> search(String username, String status, LocalDate from, LocalDate to,
                                       String accountName, BigDecimal amount, int limit) {
        return search(username, status, from, to, accountName, amount, limit, 0);
    }

    public List<JournalResponse> search(String username, String status, LocalDate from, LocalDate to,
                                       String accountName, BigDecimal amount, int limit, int offset) {
        actor(username, false);
        String normalized = status == null ? null : status.toUpperCase(Locale.ROOT);
        if ((normalized != null && !Set.of("DRAFT", "PENDING", "APPROVED", "REJECTED").contains(normalized))
            || (from != null && to != null && from.isAfter(to)) || limit < 1 || limit > 500
            || offset < 0 || offset > Integer.MAX_VALUE - 500
            || (amount != null && (amount.signum() <= 0 || amount.scale() > 2))) {
            throw failure(HttpStatus.BAD_REQUEST, "INVALID_FILTER");
        }
        return journals.search(normalized, from, to,
            accountName == null || accountName.isBlank() ? null : accountName.trim(), amount, limit, offset);
    }

    /** Sprint 4 adjustment-only listing, including account-name and amount filters. */
    public List<JournalResponse> searchAdjusting(String username, String status, LocalDate from, LocalDate to,
            String accountName, BigDecimal amount, int limit, int offset) {
        actor(username, false);
        String normalized = status == null ? null : status.toUpperCase(Locale.ROOT);
        if ((normalized != null && !Set.of("DRAFT","PENDING","APPROVED","REJECTED").contains(normalized))
            || (from != null && to != null && from.isAfter(to))
            || limit < 1 || limit > 500 || offset < 0 || offset > Integer.MAX_VALUE - 500
            || (amount != null && (amount.signum() <= 0 || amount.scale() > 2))) {
            throw failure(HttpStatus.BAD_REQUEST, "INVALID_FILTER");
        }
        return journals.searchAdjusting(normalized, from, to,
            accountName == null || accountName.isBlank() ? null : accountName.trim(),
            amount, limit, offset);
    }

    public Map<Long, Map<String, List<String>>> accountSummaries(String username, List<Long> ids) {
        actor(username, false);
        if (ids == null || ids.isEmpty() || ids.size() > 500 ||
                ids.stream().anyMatch(id -> id == null || id <= 0))
            throw failure(HttpStatus.BAD_REQUEST, "INVALID_FILTER");
        return journals.findAccountSummaries(ids.stream().distinct().toList());
    }

    public JournalDetailResponse get(String username, long id) {
        actor(username, false);
        return detail(id);
    }

    /** Uses the existing actor/validation/audit workflow with explicit ADJUSTING kind. */
    @Transactional
    public JournalDetailResponse createAdjusting(String username, JournalCreateRequest request) {
        User user = actor(username, true);
        validateHeader(request);
        journals.setAuditActor(user.getId());
        return detail(journals.createAdjustingDraft(request, user.getId()));
    }

    @Transactional
    public JournalDetailResponse create(String username, JournalCreateRequest request) {
        User user = actor(username, true);
        validateHeader(request);
        journals.setAuditActor(user.getId());
        return detail(journals.createDraft(request, user.getId()));
    }

    @Transactional
    public JournalDetailResponse createClosing(String username, JournalCreateRequest request) {
        User user = actor(username, true);
        validateHeader(request);
        if (request.entryDate() == null) throw failure(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
        journals.setAuditActor(user.getId());
        long id = journals.createDraft(request, user.getId());
        journals.markClosing(id);
        return detail(id);
    }

    @Transactional
    public ClosingAdvice closingAdvice(String username, long id) {
        editable(username, id, false);
        if (!journals.isClosing(id)) throw failure(HttpStatus.CONFLICT, "CONFLICT");
        JournalResponse journal = required(id);
        BigDecimal difference = journal.totalDebits().subtract(journal.totalCredits());
        String side = difference.signum() > 0 ? "CREDIT" : difference.signum() < 0 ? "DEBIT" : null;
        return new ClosingAdvice(journals.closingSuggestions(journal.entryDate()), side, difference.abs());
    }

    @Transactional
    public JournalDetailResponse update(String username, long id, JournalCreateRequest request) {
        editable(username, id, true);
        validateHeader(request);
        if (request.entryDate() == null) throw failure(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
        changed(journals.updateDraft(id, request.entryDate(), JournalRepository.normalizeDescription(request.description())));
        return detail(id);
    }

    @Transactional
    public JournalDetailResponse addLine(String username, long id, JournalLineRequest request) {
        editable(username, id, false);
        validateLine(request);
        ensureUniqueAccount(id, request.accountId(), null);
        lines.addLine(id, request);
        return detail(id);
    }

    @Transactional
    public JournalDetailResponse updateLine(String username, long id, long lineId, JournalLineRequest request) {
        editable(username, id, false);
        validateLine(request);
        ensureUniqueAccount(id, request.accountId(), lineId);
        changed(lines.updateLine(id, lineId, request));
        return detail(id);
    }

    @Transactional
    public JournalDetailResponse deleteLine(String username, long id, long lineId) {
        editable(username, id, false);
        if (lines.deleteLine(id, lineId) == 0) throw failure(HttpStatus.NOT_FOUND, "NOT_FOUND");
        return detail(id);
    }

    @Transactional
    public void deleteDraft(String username, long id) {
        // Reuse the locked, owner-only DRAFT authorization path.
        editable(username, id, true);
        if (journals.hasDeletionDependencies(id))
            throw failure(HttpStatus.CONFLICT, "DRAFT_HAS_ATTACHMENTS_OR_NOTIFICATIONS");
        if (journals.isClosing(id)) changed(journals.removeClosingDraftMarker(id));
        journals.deleteDraftLines(id);
        changed(journals.deleteDraft(id));
    }

    @Transactional
    public JournalDetailResponse reset(String username, long id) {
        editable(username, id, true);
        lines.resetDraft(id);
        return detail(id);
    }

    @Transactional
    public JournalDetailResponse submit(String username, long id) {
        editable(username, id, false);
        if (!journals.hasSourceDocuments(id))
            throw failure(HttpStatus.CONFLICT, "JRN012");
        // Database validation is authoritative and executes under the same header lock.
        changed(journals.submit(id));
        return detail(id);
    }

    @Transactional
    public JournalDetailResponse approve(String username, long id) {
        User manager = reviewer(username);
        journals.lockPosting();
        JournalResponse journal = pending(id);
        if (manager.getId().equals(journal.createdByUserId()))
            throw failure(HttpStatus.FORBIDDEN, "SELF_APPROVAL");
        if (!journals.hasSourceDocuments(id))
            throw failure(HttpStatus.CONFLICT, "JRN012");
        if (journals.isClosing(id)) {
            journals.lockClosingAccounts(id);
            if (!journals.closingLinesMatchBalances(id, journal.entryDate()))
                throw failure(HttpStatus.CONFLICT, "CLOSING_BALANCE_CHANGED");
        }
        journals.setAuditActor(manager.getId());
        // The database trigger posts the lines atomically with this transition.
        changed(journals.approve(id, manager.getId()));
        return detail(id);
    }

    @Transactional
    public JournalDetailResponse reject(String username, long id, JournalReviewRequest request) {
        User manager = reviewer(username);
        pending(id);
        if (request == null || request.rejectionComment() == null || request.rejectionComment().isBlank())
            throw failure(HttpStatus.BAD_REQUEST, "JRN005");
        String reason = request.rejectionComment().trim();
        if (reason.length() > 2000) throw failure(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
        journals.setAuditActor(manager.getId());
        changed(journals.reject(id, manager.getId(), reason));
        return detail(id);
    }

    private User reviewer(String username) {
        User user = actor(username, true);
        if (!"MANAGER".equalsIgnoreCase(user.getRole().getName()) || !"ACTIVE".equalsIgnoreCase(user.getAccountStatus()))
            throw failure(HttpStatus.FORBIDDEN, "JRN010");
        return user;
    }

    private JournalResponse pending(long id) {
        if (!journals.lock(id)) throw failure(HttpStatus.NOT_FOUND, "NOT_FOUND");
        JournalResponse journal = required(id);
        if (!"PENDING".equals(journal.status())) throw failure(HttpStatus.CONFLICT, "JRN006");
        return journal;
    }

    private void editable(String username, long id, boolean draftOnly) {
        User user = actor(username, true);
        if (!journals.lock(id)) throw failure(HttpStatus.NOT_FOUND, "NOT_FOUND");
        JournalResponse journal = required(id);
        if (!user.getId().equals(journal.createdByUserId())) throw failure(HttpStatus.FORBIDDEN, "FORBIDDEN");
        if (!"DRAFT".equals(journal.status()) && (draftOnly || !"REJECTED".equals(journal.status()))) {
            throw failure(HttpStatus.CONFLICT, "JRN004");
        }
        journals.setAuditActor(user.getId());
    }

    private User actor(String username, boolean writing) {
        User user = username == null ? null : users.findByUsername(username).orElse(null);
        if (user == null || user.getRole() == null || user.getRole().getName() == null)
            throw failure(HttpStatus.FORBIDDEN, "FORBIDDEN");
        String role = user.getRole().getName().toUpperCase(Locale.ROOT);
        if (!(writing ? Set.of("MANAGER", "ACCOUNTANT") : Set.of("ADMIN", "MANAGER", "ACCOUNTANT")).contains(role))
            throw failure(HttpStatus.FORBIDDEN, "FORBIDDEN");
        return user;
    }

    private JournalDetailResponse detail(long id) {
        JournalResponse journal = required(id);
        String entryKind = journals.findEntryKind(id);
        if (entryKind == null) throw failure(HttpStatus.NOT_FOUND, "NOT_FOUND");
        if (!Set.of("STANDARD", "ADJUSTING").contains(entryKind))
            throw failure(HttpStatus.SERVICE_UNAVAILABLE, "UNAVAILABLE");
        return new JournalDetailResponse(journal, lines.findByJournal(id), entryKind, journals.isClosing(id));
    }

    private JournalResponse required(long id) {
        JournalResponse journal = journals.findById(id);
        if (journal == null) throw failure(HttpStatus.NOT_FOUND, "NOT_FOUND");
        return journal;
    }

    private void validateHeader(JournalCreateRequest r) {
        if (r == null || (r.description() != null && r.description().length() > 2000))
            throw failure(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
    }

    private void validateLine(JournalLineRequest r) {
        if (r == null || r.lineNumber() < 1 || r.accountId() == null || r.accountId() <= 0
            || r.side() == null || !Set.of("DEBIT", "CREDIT").contains(r.side().toUpperCase(Locale.ROOT))
            || r.amount() == null || r.amount().signum() <= 0 || r.amount().scale() > 2
            || r.amount().precision() - r.amount().scale() > 16
            || (r.description() != null && r.description().length() > 2000))
            throw failure(HttpStatus.BAD_REQUEST, "JRN007");
    }

    private void ensureUniqueAccount(long journalId, Long accountId, Long excludedLineId) {
        boolean duplicate = lines.findByJournal(journalId).stream()
            .anyMatch(line -> line.accountId().equals(accountId)
                && (excludedLineId == null || !line.id().equals(excludedLineId)));
        if (duplicate) throw failure(HttpStatus.CONFLICT, "JRN011");
    }

    private void changed(int count) {
        if (count != 1) throw failure(HttpStatus.CONFLICT, "CONFLICT");
    }

    private JournalOperationException failure(HttpStatus status, String code) {
        return new JournalOperationException(status, code);
    }
}
