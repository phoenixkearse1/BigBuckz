package com.bigbuckz.service;
import com.bigbuckz.model.User;
import com.bigbuckz.model.Role;
import com.bigbuckz.repository.UserRepository;
import com.bigbuckz.repository.Sprint5DashboardRepository;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class Sprint5DashboardServiceTest {
    private final UserRepository users = mock(UserRepository.class);
    private final Sprint5DashboardRepository dashboard = mock(Sprint5DashboardRepository.class);
    private final Sprint5DashboardService service = new Sprint5DashboardService(dashboard, users);
    private void user(String roleName) {
        User u = mock(User.class); Role role = mock(Role.class);
        when(role.getName()).thenReturn(roleName); when(u.getRole()).thenReturn(role);
        when(u.getId()).thenReturn(42L); when(u.getAccountStatus()).thenReturn("ACTIVE");
        when(users.findByUsername("test")).thenReturn(Optional.of(u));
    }
    @Test void allThreeRolesCanReadDefaultPeriod() {
        when(dashboard.summary(42L, null, null)).thenReturn("{}");
        for (String role : new String[]{"ADMIN", "MANAGER", "ACCOUNTANT"}) {
            user(role); assertEquals("{}", service.summary("test", null, null));
        }
        verify(dashboard, times(3)).summary(42L, null, null);
    }
    @Test void deniesUnknownUser() {
        when(users.findByUsername("test")).thenReturn(Optional.empty());
        assertEquals(403, assertThrows(ResponseStatusException.class, () -> service.summary("test", null, null)).getStatusCode().value());
        verifyNoInteractions(dashboard);
    }
    @Test void rejectsPartialAndReversedDates() {
        user("MANAGER"); LocalDate d = LocalDate.of(2010,4,30);
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> service.summary("test", d, null)).getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> service.summary("test", d, d.minusDays(1))).getStatusCode().value());
        verifyNoInteractions(dashboard);
    }
    @Test void explicitDatesAndDatabaseJsonPassThrough() {
        user("ACCOUNTANT"); LocalDate from = LocalDate.of(2010,4,1), to = from.plusDays(29);
        String json = "{\"ratios\":[{\"value\":null,\"status\":\"NOT_AVAILABLE\"}]}";
        when(dashboard.summary(42L, from, to)).thenReturn(json);
        assertEquals(json, service.summary("test", from, to));
    }
    @Test void deniesUnsupportedRole() {
        user("OTHER");
        assertEquals(403, assertThrows(ResponseStatusException.class, () -> service.summary("test", null, null)).getStatusCode().value());
        verifyNoInteractions(dashboard);
    }
}
