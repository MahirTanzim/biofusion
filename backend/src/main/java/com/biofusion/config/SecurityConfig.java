package com.biofusion.config;

import jakarta.servlet.DispatcherType;

import org.bouncycastle.asn1.x509.AuthorityInformationAccess;
import org.springframework.context.annotation.*;
import org.springframework.http.*;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;

import com.biofusion.audit.AuditRecorder;
import com.biofusion.enrollment.api.EnrollmentController;
import com.biofusion.iam.infrastructure.AccountCheckFilter;
import com.biofusion.iam.infrastructure.DbUserDetailsService;

@Configuration
public class SecurityConfig {
    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, AuditRecorder audit, DbUserDetailsService users)
            throws Exception {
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
                .requestMatchers("/api/v1/users/**").hasAuthority("USER_MANAGE")
                .requestMatchers("/api/v1/policies/**").hasAuthority("POLICY_MANAGE")
                .requestMatchers("/api/v1/matchers/health").hasAuthority("MATCHER_HEALTH_READ")
                .requestMatchers(HttpMethod.GET, "/api/v1/verifications/**")
                .hasAnyAuthority("HISTORY_READ_OWN", "HISTORY_READ_ALL")
                .requestMatchers(HttpMethod.GET, "/api/v1/enrollments/*").hasAuthority("PERSON_READ")
                .requestMatchers(HttpMethod.POST, "/api/v1/persons/*/legal-bases", "/api/v1/persons/*/enrollments",
                        "/api/v1/legal-bases/*/withdrawal", "/api/v1/enrollments/*/samples",
                        "/api/v1/enrollments/*/activation")
                .hasAuthority("ENROLLMENT_WRITE")
                .requestMatchers(HttpMethod.POST, "/api/v1/enrollments/*/revocation",
                        "/api/v1/enrollments/*/deletion-requests")
                .hasAuthority("ENROLLMENT_REVOKE")
                .requestMatchers("/api/v1/verifications/**").hasAuthority("VERIFY")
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
                .addFilterBefore(new AccountCheckFilter(users), AuthorizationFilter.class)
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