package com.biofusion.config;

import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.*;
import org.springframework.http.*;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;

import com.biofusion.audit.AuditRecorder;

@Configuration
public class SecurityConfig {
    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, AuditRecorder audit) throws Exception {
        return http.authorizeHttpRequests(a -> a
                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                .requestMatchers("/api/v1/system/status", "/actuator/health",
                        "/api/v1/auth/csrf", "/api/v1/auth/login")
                .permitAll()
                .requestMatchers("/api/v1/auth/me").authenticated()
                .requestMatchers(HttpMethod.GET, "/api/v1/persons/**").hasAuthority("PERSON_READ")
                .requestMatchers(HttpMethod.POST, "/api/v1/persons").hasAuthority("PERSON_WRITE")
                .requestMatchers(HttpMethod.PATCH, "/api/v1/persons/*").hasAuthority("PERSON_WRITE")
                .requestMatchers(HttpMethod.GET, "/api/v1/audit-events").hasAuthority("AUDIT_READ")
                .requestMatchers(HttpMethod.POST, "/api/v1/audit-events/integrity-checks").hasAuthority("AUDIT_READ")
                .anyRequest().denyAll())
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED))
                        .accessDeniedHandler((req, res, ex) -> {
                            var auth = SecurityContextHolder.getContext().getAuthentication();
                            audit.recordAs(auth == null ? null : auth.getName(), "ACCESS_DENIED", "DENIED", null, null);
                            res.setStatus(403);
                        }))
                .logout(l -> l.logoutUrl("/api/v1/auth/logout")
                        .addLogoutHandler((req, res, auth) -> {
                            if (auth != null)
                                audit.recordAs(auth.getName(), "LOGOUT", "SUCCESS", null, null);
                        })
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
                .build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }

    @Bean
    AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }
}