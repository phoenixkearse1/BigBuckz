package com.bigbuckz.service;

import com.bigbuckz.dto.*;
import com.bigbuckz.exception.AccountOperationException;
import com.bigbuckz.exception.JournalOperationException;
import com.bigbuckz.model.User;
import com.bigbuckz.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class AccountEmailService {
    private final UserRepository users;
    private final AccountService accounts;
    private final EmailService email;
    public AccountEmailService(UserRepository users, AccountService accounts, EmailService email) {
        this.users = users; this.accounts = accounts; this.email = email;
    }

    public List<AccountEmailRecipient> recipients(String username, long accountId) {
        User sender = sender(username);
        account(accountId);
        return allowed(sender).stream().flatMap(role -> users.findByRole_NameAndAccountStatus(role,"ACTIVE").stream())
            .filter(user -> active(user) && allowed(sender).contains(role(user)) && deliverable(user))
            .sorted(Comparator.comparing(User::getId))
            .map(user -> new AccountEmailRecipient(user.getId(),user.getFirstName(),user.getLastName(),role(user))).toList();
    }

    public void send(String username, long accountId, AccountEmailRequest request) {
        User sender = sender(username);
        var account = account(accountId);
        if (request == null || request.recipientUserId() == null || request.recipientUserId() <= 0
            || request.subject() == null || request.subject().isBlank() || request.subject().length() > 200
            || request.subject().codePoints().anyMatch(Character::isISOControl)
            || request.message() == null || request.message().isBlank() || request.message().length() > 10000
            || request.message().codePoints().anyMatch(c -> Character.isISOControl(c) && c != '\n' && c != '\r' && c != '\t'))
            throw failure(HttpStatus.BAD_REQUEST,"INVALID_REQUEST");
        User recipient = users.findById(request.recipientUserId()).orElse(null);
        if (recipient == null) throw failure(HttpStatus.NOT_FOUND,"EMAIL_RECIPIENT");
        if (!allowed(sender).contains(role(recipient))) throw failure(HttpStatus.FORBIDDEN,"FORBIDDEN");
        if (!active(recipient) || !deliverable(recipient)) throw failure(HttpStatus.BAD_REQUEST,"EMAIL_RECIPIENT");
        try {
            email.sendEmail(recipient,"ACCOUNT_MESSAGE",recipient.getEmail(),
                "Account " + account.accountNumber() + ": " + request.subject().trim(),
                request.message().trim() + "\n\nSent by " + sender.getUsername() + " regarding BigBuckz account " + account.accountNumber() + ".");
        } catch (RuntimeException ex) { throw failure(HttpStatus.SERVICE_UNAVAILABLE,"EMAIL_UNAVAILABLE"); }
    }

    private User sender(String username) {
        User user = username == null ? null : users.findByUsername(username).orElse(null);
        if (!active(user) || !Set.of("ADMIN","ACCOUNTANT").contains(role(user)))
            throw failure(HttpStatus.FORBIDDEN,"FORBIDDEN");
        return user;
    }

    private AccountResponse account(long id) {
        try { return accounts.getAccountById(id); }
        catch (AccountOperationException ex) {
            throw failure(ex.getStatus(),ex.getStatus() == HttpStatus.NOT_FOUND ? "JRN009" : "UNAVAILABLE");
        }
    }

    private boolean active(User user) { return user != null && "ACTIVE".equalsIgnoreCase(user.getAccountStatus()); }
    private String role(User user) {
        return user == null || user.getRole() == null || user.getRole().getName() == null ? "" : user.getRole().getName().toUpperCase(Locale.ROOT);
    }
    private Set<String> allowed(User sender) {
        return role(sender).equals("ADMIN") ? Set.of("MANAGER","ACCOUNTANT") : Set.of("MANAGER","ADMIN");
    }
    private boolean deliverable(User user) {
        if (user.getEmail() == null || user.getEmail().length() > 255) return false;
        try { new jakarta.mail.internet.InternetAddress(user.getEmail(),true).validate(); return true; }
        catch (jakarta.mail.internet.AddressException ex) { return false; }
    }
    private JournalOperationException failure(HttpStatus status, String code) { return new JournalOperationException(status,code); }
}
