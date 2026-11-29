package com.bigbuckz.service;
import com.bigbuckz.repository.Sprint5DashboardRepository;
import com.bigbuckz.repository.UserRepository;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.dao.DataAccessException;
import java.sql.SQLException;
@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class Sprint5DashboardService {
    private static final Set<String> ROLES = Set.of("ADMIN", "MANAGER", "ACCOUNTANT");
    private final Sprint5DashboardRepository dashboard;
    private final UserRepository users;
    public Sprint5DashboardService(Sprint5DashboardRepository dashboard, UserRepository users) {
        this.dashboard = dashboard; this.users = users;
    }
    public String summary(String username, LocalDate from, LocalDate to) {
        var user = username == null ? null : users.findByUsername(username).orElse(null);
        if (user == null || user.getRole() == null || user.getRole().getName() == null
                || !ROLES.contains(user.getRole().getName().toUpperCase(Locale.ROOT))
                || !"ACTIVE".equalsIgnoreCase(user.getAccountStatus())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Dashboard access denied");
        }
        if ((from == null) != (to == null) || (from != null && from.isAfter(to))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Supply both dates in chronological order, or neither");
        }
        try {
            return dashboard.summary(user.getId(), from, to);
        } catch (DataAccessException ex) {
            if (ex.getMostSpecificCause() instanceof SQLException sql && "42501".equals(sql.getSQLState())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Dashboard access denied");
            }
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Dashboard temporarily unavailable");
        }
    }
}
