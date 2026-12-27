package com.biofusion.iam.infrastructure;

import java.util.UUID;
import org.springframework.boot.*;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("dev")
public class BootstrapUser implements ApplicationRunner {
    private final JdbcClient db;
    private final PasswordEncoder encoder;
    private final Environment env;

    public BootstrapUser(JdbcClient db, PasswordEncoder encoder, Environment env) {
        this.db = db;
        this.encoder = encoder;
        this.env = env;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        var name = env.getProperty("BIOFUSION_BOOTSTRAP_USER");
        if (name == null) return;
        var password = env.getRequiredProperty("BIOFUSION_BOOTSTRAP_PASSWORD");
        if (password.length() < 12) throw new IllegalStateException("Password needs 12+ characters");
        var role = env.getRequiredProperty("BIOFUSION_BOOTSTRAP_ROLE");

        boolean exists = db.sql("SELECT count(*) FROM app.app_user WHERE lower(username) = lower(?)")
                .param(name).query(Integer.class).single() > 0;
        if (exists) return;

        var id = UUID.randomUUID();
        db.sql("INSERT INTO app.app_user (id, username, password_hash) VALUES (?, ?, ?)")
            .params(id, name, encoder.encode(password)).update();
        db.sql("INSERT INTO app.user_role VALUES (?, ?)").params(id, role).update();
    }
}