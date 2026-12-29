package xyz.catuns.edupulse.quiz;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.flywaydb.core.Flyway;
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

    @Test
    void databaseFromBeforeFlywayStartsAtTheBaseline(@Autowired Flyway flyway, @Autowired JdbcTemplate jdbc) {
        jdbc.execute("DROP TABLE flyway_schema_history");

        flyway.migrate();

        assertThat(jdbc.queryForList("SELECT type FROM flyway_schema_history WHERE version = '1'", String.class))
                .containsExactly("BASELINE");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/actuator/health/readiness", "/actuator/health/liveness", "/v3/api-docs"})
    void probesAndDocsArePublic(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/quiz/topics", "/api/quiz/sessions", "/api/students/anyone", "/actuator/metrics"})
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
    void missingStudentIsAProblemResponse() throws Exception {
        mvc.perform(get("/api/students/nobody").header("Authorization", token("auth-service", SECRET, Duration.ofHours(1))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("No student named nobody"));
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
