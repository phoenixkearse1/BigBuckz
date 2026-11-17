package com.bigbuckz.config;

import com.bigbuckz.security.SessionAuthenticationFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.AndRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final SessionAuthenticationFilter
        sessionAuthenticationFilter;

    private final String allowedOrigins;

    public SecurityConfig(
        SessionAuthenticationFilter sessionAuthenticationFilter,
        @Value("${app.cors.allowed-origins}") String allowedOrigins
    ) {
        this.sessionAuthenticationFilter =
            sessionAuthenticationFilter;
        this.allowedOrigins = allowedOrigins;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
        HttpSecurity http,
        CsrfTokenRepository csrfTokenRepository,
        com.bigbuckz.exception.JournalExceptionHandler sprint3Errors
    ) throws Exception {

        http
            .cors(Customizer.withDefaults())
            .csrf(csrf -> csrf
                .csrfTokenRepository(csrfTokenRepository)
                .requireCsrfProtectionMatcher(new AndRequestMatcher(
                    CsrfFilter.DEFAULT_CSRF_MATCHER,
                    new OrRequestMatcher(
                        PathPatternRequestMatcher.pathPattern("/api/accounts"),
                        PathPatternRequestMatcher.pathPattern("/api/accounts/**"),
                        PathPatternRequestMatcher.pathPattern("/api/journals"),
                        PathPatternRequestMatcher.pathPattern("/api/journals/**"),
                        PathPatternRequestMatcher.pathPattern("/api/reports/financial/*/email")
                    )
                ))
            )
            .exceptionHandling(exceptions -> exceptions.accessDeniedHandler((request, response, denied) -> {
                if (com.bigbuckz.exception.JournalExceptionHandler.isSprint3(request)) {
                    sprint3Errors.write(response, org.springframework.http.HttpStatus.FORBIDDEN,
                        denied instanceof CsrfException ? "CSRF_INVALID" : "FORBIDDEN");
                } else if (denied instanceof CsrfException) {
                    response.setStatus(403);
                    response.setContentType("application/json");
                    response.getWriter().write("{\"error\":\"Unable to verify this account request. Refresh the page and try again.\"}");
                } else {
                    new AccessDeniedHandlerImpl().handle(request, response, denied);
                }
            }).authenticationEntryPoint((request, response, denied) -> {
                if (com.bigbuckz.exception.JournalExceptionHandler.isSprint3(request))
                    sprint3Errors.write(response, org.springframework.http.HttpStatus.FORBIDDEN, "AUTHENTICATION_REQUIRED");
                else new org.springframework.security.web.authentication.Http403ForbiddenEntryPoint().commence(request,response,denied);
            }))

            .authorizeHttpRequests(auth -> auth

                .requestMatchers(
                    "/api/auth/csrf",
                    "/api/auth/login",
                    "/api/auth/forgot-password",
                    "/api/auth/verify-security-answers",
                    "/api/auth/reset-password",
                    "/api/user-requests",
                    "/api/messages/**"
                ).permitAll()

                // Sprint 4 financial report calculations are a Manager-only feature (requirement 85).
                .requestMatchers(HttpMethod.POST, "/api/reports/financial/*/email")
                    .hasRole("MANAGER")
                .requestMatchers(HttpMethod.GET, "/api/reports/financial/**")
                    .hasRole("MANAGER")
                .requestMatchers(HttpMethod.PUT, "/api/journals/*/approve", "/api/journals/*/reject")
                    .hasRole("MANAGER")
                .requestMatchers(HttpMethod.GET, "/api/accounts/*/ledger")
                    .hasAnyRole("ADMIN", "MANAGER", "ACCOUNTANT")
                .requestMatchers(HttpMethod.GET, "/api/journals", "/api/journals/**")
                    .hasAnyRole("ADMIN", "MANAGER", "ACCOUNTANT")
                .requestMatchers("/api/journals", "/api/journals/**")
                    .hasAnyRole("MANAGER", "ACCOUNTANT")

                .requestMatchers(HttpMethod.POST, "/api/accounts/*/email")
                    .hasAnyRole("ADMIN", "ACCOUNTANT")
                .requestMatchers(HttpMethod.GET, "/api/accounts/*/email-recipients")
                    .hasAnyRole("ADMIN", "ACCOUNTANT")

                .requestMatchers(
                    HttpMethod.POST,
                    "/api/accounts/**"
                ).hasRole("ADMIN")

                .requestMatchers(
                    HttpMethod.PUT,
                    "/api/accounts/**"
                ).hasRole("ADMIN")

                .requestMatchers(
                    "/api/admin/**"
                ).hasRole("ADMIN")

                .requestMatchers(
                    "/api/**"
                ).authenticated()

                .anyRequest().permitAll()
            )

            .addFilterBefore(
                sessionAuthenticationFilter,
                UsernamePasswordAuthenticationFilter.class
            )

            .httpBasic(httpBasic ->
                httpBasic.disable()
            )

            .formLogin(formLogin ->
                formLogin.disable()
            );

        return http.build();
    }

    @Bean
    public CsrfTokenRepository csrfTokenRepository() {
        return new HttpSessionCsrfTokenRepository();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();

        configuration.setAllowedOriginPatterns(
            Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isBlank())
                .toList()
        );
        configuration.setAllowedMethods(
            List.of("GET", "POST", "PUT", "DELETE", "OPTIONS")
        );
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source =
            new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
