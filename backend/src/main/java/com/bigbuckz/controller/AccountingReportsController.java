package com.bigbuckz.controller;

import com.bigbuckz.exception.JournalOperationException;
import com.bigbuckz.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Read-only reporting API; does not mutate accounting records or their audit trail. */
@RestController
@RequestMapping("/api/reports")
public class AccountingReportsController {
    private final JdbcTemplate jdbc;
    private final UserRepository users;

    public AccountingReportsController(JdbcTemplate jdbc, UserRepository users) {
        this.jdbc = jdbc;
        this.users = users;
    }

    private void authorize(Authentication auth) {
        var user = auth == null ? null : users.findByUsername(auth.getName()).orElse(null);
        if (user == null || user.getRole() == null || user.getRole().getName() == null
                || !Set.of("ADMIN", "MANAGER", "ACCOUNTANT")
                    .contains(user.getRole().getName().toUpperCase(Locale.ROOT))) {
            throw new JournalOperationException(HttpStatus.FORBIDDEN, "FORBIDDEN");
        }
    }

    private void validate(LocalDate from, LocalDate to, int limit, int offset) {
        if ((from != null && to != null && from.isAfter(to))
                || limit < 1 || limit > 1000 || offset < 0 || offset > Integer.MAX_VALUE - 1000) {
            throw new JournalOperationException(HttpStatus.BAD_REQUEST, "INVALID_FILTER");
        }
    }

    public record LedgerReportRow(
            long ledgerEntryId, long accountId, long accountNumber, String accountName,
            long journalId, LocalDate transactionDate, String description,
            BigDecimal debit, BigDecimal credit, BigDecimal balance, OffsetDateTime postedAt) {}

    @GetMapping("/ledger")
    public List<LedgerReportRow> ledger(Authentication auth,
            @RequestParam(required = false) Long accountId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(defaultValue = "1000") int limit,
            @RequestParam(defaultValue = "0") int offset) {
        authorize(auth);
        validate(from, to, limit, offset);
        if (accountId != null && accountId <= 0) {
            throw new JournalOperationException(HttpStatus.BAD_REQUEST, "INVALID_FILTER");
        }
        return jdbc.query("""
                SELECT l.ledger_entry_id, l.account_id, l.account_number, l.account_name,
                       l.post_reference, l.transaction_date, l.description,
                       l.debit, l.credit, (a.initial_balance + l.posted_running_balance) AS balance,
                       l.posted_at
                FROM public.v_bb_s3_ledger l JOIN public.accounts a ON a.id = l.account_id
                WHERE (CAST(? AS bigint) IS NULL OR l.account_id = ?)
                  AND (CAST(? AS date) IS NULL OR l.transaction_date >= ?)
                  AND (CAST(? AS date) IS NULL OR l.transaction_date <= ?)
                ORDER BY l.transaction_date, l.account_number, l.post_reference, l.ledger_entry_id
                LIMIT ? OFFSET ?
                """, AccountingReportsController::mapLedgerReportRow,
                accountId, accountId, from, from, to, to, limit, offset);
    }

    static LedgerReportRow mapLedgerReportRow(ResultSet rs, int row) throws SQLException {
        return new LedgerReportRow(
            rs.getLong("ledger_entry_id"), rs.getLong("account_id"),
            rs.getLong("account_number"), rs.getString("account_name"),
            rs.getLong("post_reference"), rs.getObject("transaction_date", LocalDate.class),
            rs.getString("description"), rs.getBigDecimal("debit"), rs.getBigDecimal("credit"),
            rs.getBigDecimal("balance"), rs.getObject("posted_at", OffsetDateTime.class)
        );
    }

    public record AccountingEventRow(
            String source, long eventId, String entityType, long entityId, String action,
            String accountName, Long accountId, Long journalId,
            Long changedByUserId, String changedByUsername, OffsetDateTime changedAt,
            String beforeData, String afterData) {}

    @GetMapping("/events")
    public List<AccountingEventRow> events(Authentication auth,
            @RequestParam(required = false) String source,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(defaultValue = "500") int limit,
            @RequestParam(defaultValue = "0") int offset) {
        authorize(auth);
        validate(from, to, limit, offset);
        String normalized = source == null || source.isBlank() ? null : source.toUpperCase(Locale.ROOT);
        if (normalized != null && !Set.of("ACCOUNT", "JOURNAL", "LEDGER").contains(normalized)) {
            throw new JournalOperationException(HttpStatus.BAD_REQUEST, "INVALID_FILTER");
        }
        return jdbc.query("""
            WITH events AS (
                SELECT 'ACCOUNT'::text AS source, e.event_id::bigint AS event_id,
                       'accounts'::text AS entity_type, e.account_id::bigint AS entity_id,
                       e.event_type::text AS action, e.account_name::text AS account_name,
                       e.account_id::bigint AS account_id, NULL::bigint AS journal_id,
                       e.changed_by_user_id::bigint AS changed_by_user_id,
                       e.changed_by_username::text AS changed_by_username,
                       e.changed_at::timestamptz AS changed_at,
                       e.before_data::text AS before_data, e.after_data::text AS after_data
                FROM public.v_account_event_log e
                UNION ALL
                SELECT 'JOURNAL'::text, j.id::bigint, j.entity_name::text, j.entity_id::bigint,
                       j.action::text, a.account_name::text,
                       a.id::bigint,
                       CASE WHEN j.entity_name = 'journal_entries' THEN j.entity_id
                            ELSE COALESCE(NULLIF(j.after_image->>'journal_entry_id', '')::bigint,
                                          NULLIF(j.before_image->>'journal_entry_id', '')::bigint) END,
                       j.changed_by_user_id::bigint, u.username::text, j.changed_at::timestamptz,
                       j.before_image::text, j.after_image::text
                FROM public.journal_event_log j
                LEFT JOIN public.users u ON u.id = j.changed_by_user_id
                LEFT JOIN public.accounts a ON a.id = COALESCE(
                    NULLIF(j.after_image->>'account_id', '')::bigint,
                    NULLIF(j.before_image->>'account_id', '')::bigint)
                UNION ALL
                SELECT 'LEDGER'::text, l.id::bigint, 'ledger_entries'::text, l.id::bigint,
                       'POSTED'::text, a.account_name::text, l.account_id::bigint,
                       l.journal_entry_id::bigint, j.reviewed_by_user_id::bigint,
                       u.username::text, l.posted_at::timestamptz,
                       NULL::text, jsonb_build_object(
                           'journal_entry_id', l.journal_entry_id, 'account_id', l.account_id,
                           'debit', l.debit, 'credit', l.credit, 'transaction_date', l.transaction_date
                       )::text
                FROM public.ledger_entries l
                JOIN public.accounts a ON a.id = l.account_id
                JOIN public.journal_entries j ON j.id = l.journal_entry_id
                LEFT JOIN public.users u ON u.id = j.reviewed_by_user_id
            )
            SELECT * FROM events
            WHERE (CAST(? AS text) IS NULL OR source = ?)
              AND (CAST(? AS date) IS NULL OR changed_at::date >= ?)
              AND (CAST(? AS date) IS NULL OR changed_at::date <= ?)
            ORDER BY changed_at DESC, source, event_id DESC
            LIMIT ? OFFSET ?
            """, (rs, row) -> new AccountingEventRow(
                    rs.getString("source"), rs.getLong("event_id"), rs.getString("entity_type"),
                    rs.getLong("entity_id"), rs.getString("action"), rs.getString("account_name"),
                    (Long) rs.getObject("account_id"), (Long) rs.getObject("journal_id"),
                    (Long) rs.getObject("changed_by_user_id"), rs.getString("changed_by_username"),
                    rs.getObject("changed_at", OffsetDateTime.class),
                    rs.getString("before_data"), rs.getString("after_data")
                ), normalized, normalized, from, from, to, to, limit, offset);
    }
}
