package com.boutique.manager.security;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, SecurityContextRepository contextRepo) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()))
            .securityContext(sc -> sc.securityContextRepository(contextRepo))
            .authorizeHttpRequests(auth -> auth
                // ---- Public storefront (Airaa) ----
                .requestMatchers("/", "/index.html", "/admin.html",
                        "/styles.css", "/app.js", "/favicon.ico",
                        "/storefront.css", "/storefront.js",
                        "/customer.html", "/customer.js",
                        "/tailor.html", "/tailor.js",
                        "/assets/**").permitAll()
                .requestMatchers("/api/store/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/register-customer").permitAll()
                .requestMatchers("/api/auth/login", "/api/auth/logout", "/api/auth/me").permitAll()
                .requestMatchers("/api/auth/otp/**", "/api/auth/password-reset/**").permitAll()
                .requestMatchers("/api/public/**").permitAll()
                // Public uploaded storefront media; order photos stay protected.
                .requestMatchers("/uploads/orders/**").denyAll()
                .requestMatchers("/uploads/**").permitAll()
                .requestMatchers("/h2-console/**").permitAll()

                // ---- Multi-role portals ----
                .requestMatchers("/api/customer/**").hasRole("CUSTOMER")
                .requestMatchers("/api/tailor/**").hasRole("TAILOR")

                // ---- Staff / owner admin ----
                .requestMatchers("/api/admin/store/**").hasAnyRole("OWNER", "STAFF")
                .requestMatchers("/api/users/**").hasRole("OWNER")
                .requestMatchers(HttpMethod.PUT, "/api/settings/**").hasRole("OWNER")
                .requestMatchers(HttpMethod.DELETE, "/api/tailors/**", "/api/inventory/**").hasRole("OWNER")

                // Tailor role cannot reach billing / revenue / admin APIs.
                .requestMatchers("/api/orders/**", "/api/customers/**", "/api/dashboard/**",
                        "/api/settings/**", "/api/tailors/**", "/api/inventory/**").hasAnyRole("OWNER", "STAFF")

                .requestMatchers("/api/**").authenticated()
                .anyRequest().permitAll()
            )
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((request, response, authException) -> {
                    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    response.setContentType("application/json");
                    response.getWriter().write("{\"status\":401,\"message\":\"Please log in to continue.\"}");
                })
                .accessDeniedHandler((request, response, accessDeniedException) -> {
                    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    response.setContentType("application/json");
                    response.getWriter().write("{\"status\":403,\"message\":\"You do not have permission for this action.\"}");
                })
            );

        return http.build();
    }
}
