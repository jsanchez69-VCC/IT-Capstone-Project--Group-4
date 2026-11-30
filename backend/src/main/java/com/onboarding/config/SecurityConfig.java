package com.onboarding.config;

import com.onboarding.service.TokenService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

/**
 * Who can call which endpoint. TokenAuthFilter reads the Bearer token and the rules below check the role.
 * app.security.enforce=false turns the rules off (local testing only).
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http,
                                           TokenService tokenService,
                                           @Value("${app.security.enforce:true}") boolean enforce) throws Exception {
        http
            .cors(Customizer.withDefaults()) // lets the frontend (a different address) call this API
            .csrf(csrf -> csrf.disable()) // simplifies POST/PUT testing with tools like Postman
            .sessionManagement(sess -> sess.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .addFilterBefore(new TokenAuthFilter(tokenService), UsernamePasswordAuthenticationFilter.class)
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((request, response, e) ->
                        writeError(response, 401, "Login required"))
                .accessDeniedHandler((request, response, e) ->
                        writeError(response, 403, "You do not have permission to do this")))
            .headers(headers -> headers.frameOptions(frame -> frame.disable())); // needed for H2 console

        if (enforce) {
            http.authorizeHttpRequests(auth -> auth
                // Browser pre-checks for CORS, the login itself and the dev-only H2 console
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers("/h2-console/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()

                // User accounts: only the Administrator creates them
                .requestMatchers(HttpMethod.POST, "/api/auth/register").hasRole("ADMIN")
                .requestMatchers("/api/auth/**").authenticated() // logout, me, change own password

                // Managing login accounts (list, disable/enable, reset password): Admin only
                .requestMatchers("/api/users/**").hasRole("ADMIN")

                // Linking a login account to an employee: Admin only
                .requestMatchers("/api/employees/*/link-user").hasRole("ADMIN")

                // Employee records: Admin, IT and HR can look; Admin and HR change; only Admin deletes
                .requestMatchers(HttpMethod.GET, "/api/employees/**").hasAnyRole("ADMIN", "IT", "HR")
                .requestMatchers(HttpMethod.DELETE, "/api/employees/**").hasRole("ADMIN")
                .requestMatchers("/api/employees/**").hasAnyRole("ADMIN", "HR")

                // Onboarding/offboarding: Admin and HR start them; Admin, IT and HR view and update tasks
                .requestMatchers(HttpMethod.POST, "/api/processes/start").hasAnyRole("ADMIN", "HR")
                .requestMatchers(HttpMethod.PATCH, "/api/processes/tasks/**").hasAnyRole("ADMIN", "IT", "HR")
                .requestMatchers(HttpMethod.GET, "/api/processes/**").hasAnyRole("ADMIN", "IT", "HR")

                // Equipment: Admin, IT and HR can look; only Admin and IT add, issue, return
                .requestMatchers(HttpMethod.GET, "/api/equipment/**").hasAnyRole("ADMIN", "IT", "HR")
                .requestMatchers("/api/equipment/**").hasAnyRole("ADMIN", "IT")

                // Help desk: any logged-in user can submit; only Admin and IT see and handle tickets
                .requestMatchers(HttpMethod.POST, "/api/tickets").authenticated()
                .requestMatchers("/api/tickets/**").hasAnyRole("ADMIN", "IT")

                // Self-service: any logged-in user (including EMPLOYEE) sees their own tickets, tasks, equipment
                .requestMatchers("/api/me/**").authenticated()

                // Notices for each team, and the activity history (Admin only)
                .requestMatchers("/api/notifications/**").hasAnyRole("ADMIN", "IT", "HR")
                .requestMatchers("/api/activity/**").hasRole("ADMIN")

                // Dashboard numbers
                .requestMatchers(HttpMethod.GET, "/api/dashboard/**").hasAnyRole("ADMIN", "IT", "HR")

                // Anything not listed above needs a login
                .anyRequest().authenticated()
            );
        } else {
            http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll()); // testing only
        }

        return http.build();
    }

    // Sends a small JSON error like {"error":"Login required"} with the given status code
    private static void writeError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.getWriter().write("{\"error\":\"" + message + "\"}");
    }

    // Lets the frontend call this API from the browser. The allowed addresses come from
    // app.cors.allowed-origins in application.properties (add your frontend's address there).
    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${app.cors.allowed-origins}") String[] allowedOrigins) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(Arrays.asList(allowedOrigins));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setExposedHeaders(List.of("X-Total-Count", "X-Page", "X-Page-Size", "X-Total-Pages"));
        config.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
