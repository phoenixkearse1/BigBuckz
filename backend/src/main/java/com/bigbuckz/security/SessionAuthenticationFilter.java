package com.bigbuckz.security;

import com.bigbuckz.model.User;
import com.bigbuckz.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Component
public class SessionAuthenticationFilter
    extends OncePerRequestFilter {

    private static final Logger logger = LoggerFactory.getLogger(SessionAuthenticationFilter.class);
    private static final Set<String> ROLES = Set.of("ADMIN", "MANAGER", "ACCOUNTANT");

    private final UserRepository userRepository;
    @org.springframework.beans.factory.annotation.Autowired
    private org.springframework.beans.factory.ObjectProvider<com.bigbuckz.exception.JournalExceptionHandler> sprint3Errors;

    public SessionAuthenticationFilter(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {

        // A previously saved SecurityContext must not preserve revoked permissions.
        SecurityContextHolder.clearContext();
        HttpSession session = request.getSession(false);

        if (session != null && session.getAttribute("username") != null) {
            Object identity = session.getAttribute("username");
            if (!(identity instanceof String username) || username.isBlank()) {
                session.invalidate();
            } else {
                User user;
                try {
                    user = userRepository.findByUsername(username).orElse(null);
                } catch (DataAccessException ex) {
                    // Fail closed without logging SQL/credentials or destroying a valid session.
                    logger.error("Session validation failed ({})", ex.getClass().getSimpleName());
                    if (com.bigbuckz.exception.JournalExceptionHandler.isSprint3(request) && sprint3Errors != null) {
                        var handler = sprint3Errors.getIfAvailable();
                        if (handler != null) {
                            handler.write(response, org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "SESSION_UNAVAILABLE");
                            return;
                        }
                    }
                    response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
                    response.setContentType("application/json");
                    response.getWriter().write(
                        "{\"error\":\"Unable to validate your session. Please try again.\"}"
                    );
                    return;
                }

                String role = currentRole(user);
                Object sessionUserId = session.getAttribute("userId");
                if (user == null || role == null || !canAccess(user)
                    || (sessionUserId != null && !sessionUserId.equals(user.getId()))) {
                    session.invalidate();
                } else {
                    session.setAttribute("role", role);
                    SecurityContextHolder.getContext().setAuthentication(
                        new UsernamePasswordAuthenticationToken(
                            username, null, List.of(new SimpleGrantedAuthority("ROLE_" + role))
                        )
                    );
                }
            }
        }

        filterChain.doFilter(request, response);
    }

    private String currentRole(User user) {
        if (user == null || user.getRole() == null || user.getRole().getName() == null) {
            return null;
        }
        String role = user.getRole().getName().toUpperCase(Locale.ROOT);
        return ROLES.contains(role) ? role : null;
    }

    private boolean canAccess(User user) {
        OffsetDateTime now = OffsetDateTime.now();
        if (user.getPasswordExpiresAt() != null && now.isAfter(user.getPasswordExpiresAt())) {
            return false;
        }
        if ("ACTIVE".equalsIgnoreCase(user.getAccountStatus())) {
            return true;
        }
        if ("SUSPENDED".equalsIgnoreCase(user.getAccountStatus())) {
            // Match login's existing dated-suspension policy without updating database records.
            return (user.getSuspensionStart() != null && now.isBefore(user.getSuspensionStart()))
                || (user.getSuspensionEnd() != null && now.isAfter(user.getSuspensionEnd()));
        }
        return false;
    }
}
