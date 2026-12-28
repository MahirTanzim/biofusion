package com.biofusion.iam.api;

import com.biofusion.audit.AuditRecorder;
import com.biofusion.shared.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {
    enum Role { ADMIN, ENROLLMENT_OPERATOR, VERIFICATION_OPERATOR, AUDITOR, SUPPORT }
    record Create(@NotBlank @Size(max = 64) String username,
                  @NotNull @Size(min = 12, max = 128) String password,
                  @NotEmpty Set<Role> roles) {}
    record Update(Boolean enabled, @Size(min = 1) Set<Role> roles) {}
    record View(UUID id, String username, boolean enabled, List<String> roles) {}

    private final JdbcClient db;
    private final PasswordEncoder encoder;
    private final AuditRecorder audit;

    public UserController(JdbcClient db, PasswordEncoder encoder, AuditRecorder audit) {
        this.db = db;
        this.encoder = encoder;
        this.audit = audit;
    }

    @GetMapping
    List<View> list() {
        return db.sql("""
                SELECT u.id, u.username, u.enabled, string_agg(r.role_code, ',') AS roles
                FROM app.app_user u LEFT JOIN app.user_role r ON r.user_id = u.id
                GROUP BY u.id ORDER BY u.username LIMIT 100""")
            .query((rs, n) -> {
                var roles = rs.getString("roles");
                return new View(rs.getObject("id", UUID.class), rs.getString("username"),
                        rs.getBoolean("enabled"), roles == null ? List.of() : List.of(roles.split(",")));
            }).list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public void create(@Valid @RequestBody Create r) {
        var id = UUID.randomUUID();
        try {
            db.sql("INSERT INTO app.app_user (id, username, password_hash) VALUES (?, ?, ?)")
                .params(id, r.username(), encoder.encode(r.password())).update();
        } catch (DuplicateKeyException e) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_USERNAME", "Username already exists");
        }
        setRoles(id, r.roles());
        audit.record("USER_CREATED", id, null);
    }

    @PatchMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void update(@PathVariable UUID id, @Valid @RequestBody Update r, Authentication me) {
        var username = db.sql("SELECT username FROM app.app_user WHERE id = ?").param(id)
                .query(String.class).optional()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "User not found"));
        if (username.equalsIgnoreCase(me.getName())) {
            throw new ApiException(HttpStatus.CONFLICT, "SELF_CHANGE", "You cannot change your own account");
        }
        if (r.enabled() != null) {
            db.sql("UPDATE app.app_user SET enabled = ? WHERE id = ?").params(r.enabled(), id).update();
        }
        if (r.roles() != null) setRoles(id, r.roles());
        audit.record("USER_UPDATED", id, null);
    }

    private void setRoles(UUID id, Set<Role> roles) {
        db.sql("DELETE FROM app.user_role WHERE user_id = ?").param(id).update();
        roles.forEach(role -> db.sql("INSERT INTO app.user_role VALUES (?, ?)")
                .params(id, role.name()).update());
    }
}