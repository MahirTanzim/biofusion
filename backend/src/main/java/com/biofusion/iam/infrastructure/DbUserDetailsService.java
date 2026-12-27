package com.biofusion.iam.infrastructure;

import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.userdetails.*;
import org.springframework.stereotype.Service;

@Service
public class DbUserDetailsService implements UserDetailsService {
    private final JdbcClient db;

    public DbUserDetailsService(JdbcClient db) { this.db = db; }

    @Override
    public UserDetails loadUserByUsername(String username) {
        return db.sql("SELECT * FROM app.app_user WHERE lower(username) = lower(?)")
            .param(username)
            .query((rs, n) -> {
                var locked = rs.getTimestamp("locked_until");
                var permissions = db.sql("""
                        SELECT DISTINCT rp.permission_code FROM app.user_role ur
                        JOIN app.role_permission rp USING (role_code)
                        WHERE ur.user_id = ?""")
                    .param(rs.getObject("id", UUID.class))
                    .query(String.class).list();
                return User.withUsername(rs.getString("username"))
                    .password(rs.getString("password_hash"))
                    .disabled(!rs.getBoolean("enabled"))
                    .accountLocked(locked != null && locked.toInstant().isAfter(Instant.now()))
                    .authorities(permissions.toArray(String[]::new))
                    .build();
            })
            .optional()
            .orElseThrow(() -> new UsernameNotFoundException("Unknown user"));
    }
}