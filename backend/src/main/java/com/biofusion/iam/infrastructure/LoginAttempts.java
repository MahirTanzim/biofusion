package com.biofusion.iam.infrastructure;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class LoginAttempts {
    private final JdbcClient db;

    public LoginAttempts(JdbcClient db) { this.db = db; }

    public void failed(String username) {
        db.sql("""
            UPDATE app.app_user SET
              locked_until = CASE WHEN failed_logins >= 4 THEN now() + interval '15 minutes' ELSE locked_until END,
              failed_logins = CASE WHEN failed_logins >= 4 THEN 0 ELSE failed_logins + 1 END
            WHERE lower(username) = lower(?)""").param(username).update();
    }

    public void succeeded(String username) {
        db.sql("UPDATE app.app_user SET failed_logins = 0, locked_until = NULL WHERE lower(username) = lower(?)")
            .param(username).update();
    }
}