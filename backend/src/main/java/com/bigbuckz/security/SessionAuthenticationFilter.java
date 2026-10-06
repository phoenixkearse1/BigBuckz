package com.bigbuckz.security;

import com.bigbuckz.model.User;
import com.bigbuckz.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Component
public class SessionAuthenticationFilter
    extends OncePerRequestFilter {

    private final UserRepository userRepository;

    public SessionAuthenticationFilter(
        UserRepository userRepository
    ) {
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {

        SecurityContextHolder.clearContext();

        HttpSession session = request.getSession(false);

        if (session != null) {

            String username =
                (String) session.getAttribute("username");

            if (username != null) {

                Optional<User> result =
                    userRepository.findByUsername(username);

                if (result.isPresent()) {

                    User user = result.get();

                    OffsetDateTime now = OffsetDateTime.now();

                    boolean active =
                        "ACTIVE".equals(user.getAccountStatus());

                    boolean scheduledSuspension =
                        "ADMIN".equals(user.getSuspensionReason())
                        && user.getSuspensionStart() != null
                        && user.getSuspensionEnd() != null
                        && !now.isBefore(user.getSuspensionStart())
                        && !now.isAfter(user.getSuspensionEnd());

                    boolean passwordExpired =
                        user.getPasswordExpiresAt() != null
                        && now.isAfter(user.getPasswordExpiresAt());

                    if (active
                        && !scheduledSuspension
                        && !passwordExpired) {

                        String role = user.getRole().getName();

                        UsernamePasswordAuthenticationToken auth =
                            new UsernamePasswordAuthenticationToken(
                                username,
                                null,
                                List.of(
                                    new SimpleGrantedAuthority(
                                        "ROLE_" + role
                                    )
                                )
                            );

                        SecurityContextHolder
                            .getContext()
                            .setAuthentication(auth);

                    } else {
                        session.invalidate();
                    }

                } else {
                    session.invalidate();
                }
            }
        }

        filterChain.doFilter(request, response);
    }
}