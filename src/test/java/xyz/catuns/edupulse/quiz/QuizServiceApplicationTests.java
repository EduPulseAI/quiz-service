package xyz.catuns.edupulse.quiz;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "JWT_SECRET=" + QuizServiceApplicationTests.SECRET,
        "KAFKA_API_KEY=test", "KAFKA_API_SECRET=test",
        "SCHEMA_REGISTRY_API_KEY=test", "SCHEMA_REGISTRY_API_SECRET=test",
        "SCHEMA_REGISTRY_URL=http://localhost:1"})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class QuizServiceApplicationTests {

    static final String SECRET = "test-only-signing-key-0123456789-0123456789-0123456789-0123456789";

    @Autowired
    MockMvc mvc;

    /** A database Hibernate created before Flyway was added: the V1 tables, rows, and no history. */
    @Test
    void databaseFromBeforeFlywayKeepsItsDataAndGetsLaterMigrations(@Autowired Flyway flyway, @Autowired JdbcTemplate jdbc) {
        FluentConfiguration old = Flyway.configure().configuration(flyway.getConfiguration()).schemas("old");
        old.target("1").load().migrate();
        jdbc.execute("DROP TABLE old.flyway_schema_history");
        jdbc.execute("INSERT INTO old.students (id, created_at, updated_at, email, pwd_hash) "
                + "VALUES (gen_random_uuid(), now(), now(), 'old@example.com', 'x')");

        old.target("latest").load().migrate();

        assertThat(jdbc.queryForList("SELECT type FROM old.flyway_schema_history ORDER BY installed_rank", String.class))
                .startsWith("BASELINE", "SQL").doesNotContain("SCHEMA");
        assertThat(jdbc.queryForObject("SELECT email FROM old.students WHERE idp_subject IS NULL", String.class))
                .isEqualTo("old@example.com");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/actuator/health/readiness", "/actuator/health/liveness", "/v3/api-docs"})
    void probesAndDocsArePublic(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/quiz/topics", "/api/quiz/sessions", "/api/quiz/questions/next", "/actuator/metrics"})
    void everythingElseNeedsAToken(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
    }

    @Test
    void acceptsAuthServiceTokens() throws Exception {
        mvc.perform(get("/api/quiz/topics").header("Authorization", token("auth-service", SECRET, Duration.ofHours(1))))
                .andExpect(status().isOk());
    }

    @Test
    void rejectsExpiredForgedAndUnknownIssuerTokens() throws Exception {
        for (String token : new String[]{
                token("auth-service", SECRET, Duration.ofHours(-1)),
                token("auth-service", SECRET.replace('t', 'x'), Duration.ofHours(1)),
                token("someone-else", SECRET, Duration.ofHours(1))}) {
            mvc.perform(get("/api/quiz/topics").header("Authorization", token)).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void missingSessionIsAProblemResponse() throws Exception {
        mvc.perform(get("/api/quiz/sessions/" + UUID.randomUUID())
                        .header("Authorization", token("auth-service", SECRET, Duration.ofHours(1))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("No session with id"));
    }

    @Test
    void questionGenerationIsPaused() throws Exception {
        mvc.perform(post("/api/quiz/questions/generate")
                        .header("Authorization", token("auth-service", SECRET, Duration.ofHours(1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"topic\":\"Java\",\"questionCount\":1,\"difficultyLevel\":\"EASY\"}"))
                .andExpect(status().isServiceUnavailable());
    }

    private static String token(String issuer, String secret, Duration validFor) throws Exception {
        Instant expires = Instant.now().plus(validFor);
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS512), new JWTClaimsSet.Builder()
                .issuer(issuer).subject("student@example.com")
                .issueTime(Date.from(expires.minus(Duration.ofHours(2))))
                .expirationTime(Date.from(expires))
                .build());
        jwt.sign(new MACSigner(secret));
        return "Bearer " + jwt.serialize();
    }
}
