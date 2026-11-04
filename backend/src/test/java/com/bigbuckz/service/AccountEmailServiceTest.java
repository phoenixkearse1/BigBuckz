package com.bigbuckz.service;

import com.bigbuckz.dto.*;
import com.bigbuckz.exception.*;
import com.bigbuckz.model.*;
import com.bigbuckz.repository.UserRepository;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class AccountEmailServiceTest {
    UserRepository users = mock(UserRepository.class);
    AccountService accounts = mock(AccountService.class);
    EmailService email = mock(EmailService.class);
    AccountEmailService service = new AccountEmailService(users,accounts,email);
    AccountResponse account = new AccountResponse(1L,1_000_000_000L,"Cash",null,null,null,null,null,null,null,null,null,null,null,null,null,
        null,null,null,null,null,null,null,null,null,null,null);

    private User user(long id,String role) {
        User user = new User(); user.setId(id); user.setUsername("user"+id); user.setRole(new Role(role));
        user.setAccountStatus("ACTIVE"); user.setEmail("user"+id+"@example.test"); return user;
    }
    @BeforeEach void setup() { when(accounts.getAccountById(1L)).thenReturn(account); }

    @ParameterizedTest @CsvSource({"ADMIN,MANAGER","ADMIN,ACCOUNTANT","ACCOUNTANT,MANAGER","ACCOUNTANT,ADMIN"})
    void requiredRolePairsCanSendUsingStoredRecipientAddress(String senderRole,String recipientRole) {
        User sender = user(7,senderRole), recipient = user(8,recipientRole);
        when(users.findByUsername("sender")).thenReturn(Optional.of(sender)); when(users.findById(8L)).thenReturn(Optional.of(recipient));
        service.send("sender",1,new AccountEmailRequest(8L,"Question","Please review"));
        verify(email).sendEmail(eq(recipient),eq("ACCOUNT_MESSAGE"),eq("user8@example.test"),eq("Account 1000000000: Question"),contains("Sent by user7"));
    }

    @Test void managerCannotInitiateAccountMessages() {
        when(users.findByUsername("sender")).thenReturn(Optional.of(user(7,"MANAGER")));
        assertEquals(403,assertThrows(JournalOperationException.class,
            () -> service.send("sender",1,new AccountEmailRequest(8L,"Question","Body"))).getStatus().value());
        verifyNoInteractions(email,accounts);
    }

    @Test void inactiveAndDisallowedRecipientsCannotReceive() {
        when(users.findByUsername("sender")).thenReturn(Optional.of(user(7,"ACCOUNTANT")));
        User recipient = user(8,"ACCOUNTANT"); when(users.findById(8L)).thenReturn(Optional.of(recipient));
        assertThrows(JournalOperationException.class,() -> service.send("sender",1,new AccountEmailRequest(8L,"Question","Body")));
        recipient.setRole(new Role("MANAGER")); recipient.setAccountStatus("INACTIVE");
        assertThrows(JournalOperationException.class,() -> service.send("sender",1,new AccountEmailRequest(8L,"Question","Body")));
        verifyNoInteractions(email);
    }

    @Test void invalidInputAndMissingAccountDoNotSend() {
        when(users.findByUsername("sender")).thenReturn(Optional.of(user(7,"ADMIN")));
        assertThrows(JournalOperationException.class,() -> service.send("sender",1,new AccountEmailRequest(8L,"Header\r\nInjected","Body")));
        assertThrows(JournalOperationException.class,() -> service.send("sender",1,new AccountEmailRequest(8L,"Question"," ")));
        when(accounts.getAccountById(2L)).thenThrow(new AccountOperationException(HttpStatus.NOT_FOUND,"Account not found."));
        assertEquals(404,assertThrows(JournalOperationException.class,
            () -> service.send("sender",2,new AccountEmailRequest(8L,"Question","Body"))).getStatus().value());
        verifyNoInteractions(email);
    }

    @Test void deliveryFailureIsSafeAndDoesNotAutomaticallyRetry() {
        when(users.findByUsername("sender")).thenReturn(Optional.of(user(7,"ADMIN")));
        when(users.findById(8L)).thenReturn(Optional.of(user(8,"MANAGER")));
        doThrow(new IllegalStateException("secret provider details")).when(email).sendEmail(any(),anyString(),anyString(),anyString(),anyString());
        assertEquals("EMAIL_UNAVAILABLE",assertThrows(JournalOperationException.class,
            () -> service.send("sender",1,new AccountEmailRequest(8L,"Question","Body"))).getCode());
        verify(email,times(1)).sendEmail(any(),anyString(),anyString(),anyString(),anyString());
    }

    @Test void recipientLookupContainsOnlyAllowedActiveUsersWithoutAddresses() {
        when(users.findByUsername("sender")).thenReturn(Optional.of(user(7,"ACCOUNTANT")));
        when(users.findByRole_NameAndAccountStatus("MANAGER","ACTIVE")).thenReturn(List.of(user(9,"MANAGER")));
        when(users.findByRole_NameAndAccountStatus("ADMIN","ACTIVE")).thenReturn(List.of(user(8,"ADMIN")));
        assertEquals(List.of(8L,9L),service.recipients("sender",1).stream().map(AccountEmailRecipient::userId).toList());
    }
}
