package com.bigbuckz.service;

import com.bigbuckz.exception.JournalOperationException;
import com.bigbuckz.repository.UserRepository;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

/** Composes a report snapshot, then sends it outside the read-only report transaction. */
@Service
public class FinancialReportEmailService {
    private final Sprint4FinancialReportService reports;
    private final UserRepository users;
    private final EmailService email;

    public FinancialReportEmailService(Sprint4FinancialReportService reports, UserRepository users, EmailService email) {
        this.reports = reports;
        this.users = users;
        this.email = email;
    }

    public void send(String username, String report, LocalDate asOf, LocalDate from, LocalDate to) {
        send(username, report, asOf, from, to, null);
    }

    public void send(String username, String report, LocalDate asOf, LocalDate from, LocalDate to,
                     String recipientEmail) {
        send(username, report, asOf, from, to, recipientEmail, "adjusted");
    }

    public void send(String username, String report, LocalDate asOf, LocalDate from, LocalDate to,
                     String recipientEmail, String stage) {
        var manager = username == null ? null : users.findByUsername(username).orElse(null);
        if (manager == null || manager.getRole() == null
                || !"MANAGER".equalsIgnoreCase(manager.getRole().getName())
                || !"ACTIVE".equalsIgnoreCase(manager.getAccountStatus())) {
            throw new JournalOperationException(HttpStatus.FORBIDDEN, "FORBIDDEN");
        }
        String recipient = recipientEmail == null ? manager.getEmail() : recipientEmail;
        try {
            if (recipient == null || recipient.isBlank() || recipient.length() > 255
                    || recipient.codePoints().anyMatch(Character::isISOControl)) throw new AddressException();
            recipient = recipient.trim();
            var address = new InternetAddress(recipient, true);
            address.validate();
            if (address.isGroup() || !recipient.equals(address.getAddress())) throw new AddressException();
        } catch (AddressException ex) {
            throw new JournalOperationException(HttpStatus.BAD_REQUEST, "EMAIL_RECIPIENT");
        }

        // The renderer applies the same date validation and repeatable-read snapshot as downloads.
        String html;
        String title;
        switch (report) {
            case "trial-balance" -> {
                String validated = Sprint4FinancialReportService.validateTrialStage(stage);
                title = "adjusted".equals(validated) ? "Adjusted Trial Balance (Pre-closing)" : "Post-closing Trial Balance";
                html = reports.trialBalanceHtml(username, asOf, validated);
            }
            case "income-statement" -> {
                title = "Income Statement";
                html = reports.incomeStatementHtml(username, from, to);
            }
            case "balance-sheet" -> {
                title = "Balance Sheet";
                html = reports.balanceSheetHtml(username, asOf);
            }
            case "retained-earnings" -> {
                title = "Retained Earnings Statement";
                html = reports.retainedEarningsHtml(username, from, to);
            }
            default -> throw new JournalOperationException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
        }
        String dates = report.equals("trial-balance") || report.equals("balance-sheet")
            ? "as of " + asOf : from + " through " + to;
        try {
            email.sendHtmlEmail(manager, "FINANCIAL_REPORT", recipient, "BigBuckz " + title + " — " + dates, html);
        } catch (RuntimeException ex) {
            // The email service records SENT/FAILED; never expose provider or recipient details.
            throw new JournalOperationException(HttpStatus.SERVICE_UNAVAILABLE, "EMAIL_UNAVAILABLE");
        }
    }
}
