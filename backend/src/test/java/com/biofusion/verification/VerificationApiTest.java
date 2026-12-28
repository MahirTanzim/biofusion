package com.biofusion.verification;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Import(VerificationApiTest.Database.class)
class VerificationApiTest {
    @TestConfiguration(proxyBeanMethods = false)
    static class Database {
        @Bean @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:17");
        }
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcClient db;
    @Autowired com.biofusion.iam.infrastructure.DbUserDetailsService users;

    private UUID personId;
    private UUID enrollmentId;

    @BeforeEach
    void setup() {
        db.sql("""
                INSERT INTO app.app_user (id, username, password_hash)
                VALUES (gen_random_uuid(), 'op', 'unused') ON CONFLICT DO NOTHING""").update();
        db.sql("""
                INSERT INTO app.user_role
                SELECT id, 'ENROLLMENT_OPERATOR' FROM app.app_user WHERE username = 'op'
                ON CONFLICT DO NOTHING""").update();
        db.sql("""
                INSERT INTO app.user_role
                SELECT id, 'VERIFICATION_OPERATOR' FROM app.app_user WHERE username = 'op'
                ON CONFLICT DO NOTHING""").update();

        personId = UUID.randomUUID();
        enrollmentId = UUID.randomUUID();
        var basisId = UUID.randomUUID();
        db.sql("""
                INSERT INTO app.person (id, external_ref, full_name, status)
                VALUES (?, ?, 'Test Person', 'ACTIVE')""")
                .params(personId, "V-" + personId).update();
        db.sql("""
                INSERT INTO app.legal_basis
                  (id, person_id, basis_type, evidence_ref, recorded_by)
                SELECT ?, ?, 'CONSENT', 'test', id FROM app.app_user WHERE username = 'op'""")
                .params(basisId, personId).update();
        db.sql("""
                INSERT INTO app.enrollment (id, person_id, legal_basis_id, status)
                VALUES (?, ?, ?, 'DRAFT')""")
                .params(enrollmentId, personId, basisId).update();
    }

    @Test
    void faceVerificationReturnsNoMatchForDifferentImage() throws Exception {
        mvc.perform(multipart("/api/v1/enrollments/" + enrollmentId + "/samples")
                .file(new MockMultipartFile("file", "enroll.png", "image/png", image(Color.RED)))
                .param("modality", "FACE")
                .with(csrf()).with(user(users.loadUserByUsername("op"))))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/v1/enrollments/" + enrollmentId + "/activation")
                .with(csrf()).with(user(users.loadUserByUsername("op")))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":0}"))
                .andExpect(status().isOk());

        mvc.perform(multipart("/api/v1/verifications/face")
                .file(new MockMultipartFile("faceImage", "verify.png", "image/png",
                        image(Color.BLUE)))
                .param("personId", personId.toString())
                .header("Idempotency-Key", UUID.randomUUID())
                .with(csrf()).with(user(users.loadUserByUsername("op"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.outcome").value("NO_MATCH"))
                .andExpect(jsonPath("$.attemptId").exists());
    }

    private static byte[] image(Color color) throws Exception {
        var image = new BufferedImage(120, 120, BufferedImage.TYPE_3BYTE_BGR);
        var graphics = image.createGraphics();
        graphics.setColor(color);
        graphics.fillRect(0, 0, 120, 120);
        graphics.dispose();
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(image, "png", bytes);
        return bytes.toByteArray();
    }
}
