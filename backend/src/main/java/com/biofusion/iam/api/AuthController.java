package com.biofusion.iam.api;

import com.biofusion.audit.AuditRecorder;
import com.biofusion.iam.infrastructure.LoginAttempts;
import com.biofusion.shared.ApiException;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.*;
import org.springframework.security.core.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    record Login(@NotBlank String username, @NotBlank String password) {}
    record Me(String username, List<String> permissions) {
        static Me of(Authentication a) {
            return new Me(a.getName(), a.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList());
        }
    }

    private final AuthenticationManager manager;
    private final LoginAttempts attempts;
    private final HttpSessionSecurityContextRepository sessions = new HttpSessionSecurityContextRepository();
    private final AuditRecorder audit;
    public AuthController(AuthenticationManager manager, LoginAttempts attempts, AuditRecorder audit) {
        this.manager = manager;
        this.attempts = attempts;
        this.audit = audit;
    }

    @GetMapping("/csrf")
    Map<String, String> csrf(CsrfToken token) {
        return Map.of("headerName", token.getHeaderName(), "token", token.getToken());
    }

    @PostMapping("/login")
    Me login(@Valid @RequestBody Login r, HttpServletRequest req, HttpServletResponse res) {
        Authentication auth;
        try {
            auth = manager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(r.username(), r.password()));

        } catch (AuthenticationException e) {
            if (e instanceof BadCredentialsException) attempts.failed(r.username());
            audit.recordAs(r.username(), "LOGIN", "FAILURE", null, null);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "BAD_CREDENTIALS", "Wrong username or password");
        }
        attempts.succeeded(r.username());
        audit.recordAs(r.username(), "LOGIN", "SUCCESS", null, null);

        var old = req.getSession(false);
        if (old != null) old.invalidate();   // new session ID and CSRF token after login
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        sessions.saveContext(context, req, res);
        return Me.of(auth);
    }

    @GetMapping("/me")
    Me me(Authentication auth) { return Me.of(auth); }
}