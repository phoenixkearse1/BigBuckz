package com.bigbuckz.controller;

import com.bigbuckz.dto.AdminEmailRequest;
import com.bigbuckz.model.User;
import com.bigbuckz.service.EmailService;
import com.bigbuckz.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminEmailDeliveryTest {
    final UserService users = mock(UserService.class);
    final EmailService emails = mock(EmailService.class);
    final AdminUserController controller = new AdminUserController(users, emails);

    AdminEmailRequest request() {
        var r=new AdminEmailRequest();
        r.setSubject("Account Update");
        r.setMessage("Test message");
        return r;
    }
    void recipient(String address) {
        var u=new User();u.setEmail(address);u.setId(4L);
        when(users.getUserById(4L)).thenReturn(u);
    }
    @Test void reservedTestAddressReturns422InsteadOf500() {
        recipient("manny.manager@bigbuckz.test");
        var response=controller.emailUser(4L,request());
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY,response.getStatusCode());
        assertTrue(response.getBody().toString().contains("demonstration"));
        verifyNoInteractions(emails);
    }
    @Test void missingSubjectRejectedBeforeDelivery() {
        var request=request();request.setSubject(" ");
        assertEquals(HttpStatus.BAD_REQUEST,controller.emailUser(4L,request).getStatusCode());
        verifyNoInteractions(emails);
    }
    @Test void providerErrorIs503AndNeverExposesInternalException() {
        recipient("manager@legitimate-domain.org");
        doThrow(new IllegalStateException("Private provider token / SMTP credentials"))
            .when(emails).sendEmail(any(),eq("ADMIN_MESSAGE"),anyString(),anyString(),anyString());
        var response=controller.emailUser(4L,request());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE,response.getStatusCode());
        assertFalse(response.getBody().toString().contains("Private provider"));
    }
    @Test void realAddressUsesExistingDeliveryService() {
        recipient("manager@legitimate-domain.org");
        var response=controller.emailUser(4L,request());
        assertEquals(HttpStatus.OK,response.getStatusCode());
        verify(emails).sendEmail(any(),eq("ADMIN_MESSAGE"),eq("manager@legitimate-domain.org"),
            eq("Account Update"),eq("Test message"));
    }
}
