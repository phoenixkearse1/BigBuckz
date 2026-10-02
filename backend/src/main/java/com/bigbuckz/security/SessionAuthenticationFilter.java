package com.bigbuckz.security;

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
import java.util.List;

@Component
public class SessionAuthenticationFilter
    extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {

        HttpSession session =
            request.getSession(false);

        if (
            session != null &&
            SecurityContextHolder
                .getContext()
                .getAuthentication() == null
        ) {

            String username =
                (String) session.getAttribute("username");

            String role =
                (String) session.getAttribute("role");

            if (username != null && role != null) {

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
            }
        }

        filterChain.doFilter(
            request,
            response
        );
    }
}
