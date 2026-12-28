package com.biofusion.iam.infrastructure;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.Collection;
import java.util.stream.Collectors;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class AccountCheckFilter extends OncePerRequestFilter {
    private final DbUserDetailsService users;

    public AccountCheckFilter(DbUserDetailsService users) { this.users = users; }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof org.springframework.security.core.userdetails.User) {
            var current = users.loadUserByUsername(auth.getName());
            if (!current.isEnabled()
                    || !names(current.getAuthorities()).equals(names(auth.getAuthorities()))) {
                var session = req.getSession(false);
                if (session != null) session.invalidate();
                SecurityContextHolder.clearContext();
                res.setStatus(401);
                return;
            }
        }
        chain.doFilter(req, res);
    }

    private static java.util.Set<String> names(Collection<? extends GrantedAuthority> list) {
        return list.stream().map(GrantedAuthority::getAuthority)
                .filter(a -> !a.startsWith("FACTOR_"))   // added by Spring Security at login
                .collect(Collectors.toSet());
    }
}