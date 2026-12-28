package com.biofusion.person;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.*;
import org.springframework.http.MediaType;  
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Import(PersonApiTest.Database.class)
class PersonApiTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class Database {
        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:17");
        }
    }

    @Autowired
    MockMvc mvc;

    private ResultActions register(String ref, String name) throws Exception {
        return mvc.perform(post("/api/v1/persons")
                .with(csrf())
                .with(user(users.loadUserByUsername("op")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"externalRef":"%s","fullName":"%s"}
                        """.formatted(ref, name)));
    }

    @Test
    void duplicateReferenceIsRejected() throws Exception {
        register("T-1", "Test One").andExpect(status().isCreated());
        register("T-1", "Test Two").andExpect(status().isConflict());
    }

    @Test
    void blankNameIsRejected() throws Exception {
        register("T-2", " ").andExpect(status().isBadRequest());
    }

    @Test
    void anonymousUserIsRejected() throws Exception {
        mvc.perform(post("/api/v1/persons").with(csrf())).andExpect(status().isUnauthorized());
    }

    @Autowired
    org.springframework.jdbc.core.simple.JdbcClient db;
    @Autowired
    com.biofusion.iam.infrastructure.DbUserDetailsService users;

    @org.junit.jupiter.api.BeforeEach
    void createOperator() {
        db.sql("""
                INSERT INTO app.app_user (id, username, password_hash)
                VALUES (gen_random_uuid(), 'op', 'unused') ON CONFLICT DO NOTHING""").update();
        db.sql("""
                INSERT INTO app.user_role
                SELECT id, 'ENROLLMENT_OPERATOR' FROM app.app_user WHERE username = 'op'
                ON CONFLICT DO NOTHING""").update();
    }
}