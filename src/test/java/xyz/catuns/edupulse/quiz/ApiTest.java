package xyz.catuns.edupulse.quiz;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import xyz.catuns.edupulse.common.messaging.events.quiz.QuizAnswer;
import xyz.catuns.edupulse.quiz.messaging.producer.QuizEventProducer;
import xyz.catuns.edupulse.quiz.service.StudentService;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.time.Instant;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The API with a stand-in for Auth0's keys and for the question bank. */
@SpringBootTest(properties = {
        "JWT_SECRET=" + QuizServiceApplicationTests.SECRET,
        "AUTH0_ISSUER=" + ApiTest.AUTH0, "AUTH0_AUDIENCE=" + ApiTest.AUDIENCE,
        "KAFKA_API_KEY=test", "KAFKA_API_SECRET=test",
        "SCHEMA_REGISTRY_API_KEY=test", "SCHEMA_REGISTRY_API_SECRET=test",
        "SCHEMA_REGISTRY_URL=http://localhost:1"})
@ActiveProfiles({"dev", "auth0"})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
abstract class ApiTest {

    static final String AUTH0 = "https://tenant.example.auth0.com/";
    static final String AUDIENCE = "https://api.edupulse.test";

    static final String OPTIONS = "{\"options\":[{\"text\":\"Heap\",\"correct\":true},{\"text\":\"Stack\"}]}";

    static final RSAKey KEY = key();
    /* both live as long as the application context, which the test classes share */
    static final HttpServer JWKS = jwks();
    static final FakeBank BANK = new FakeBank();
    static final FakeIms IMS = new FakeIms();

    @DynamicPropertySource
    static void servers(DynamicPropertyRegistry registry) {
        registry.add("AUTH0_JWKS_URI", () -> "http://localhost:" + JWKS.getAddress().getPort() + "/jwks.json");
        registry.add("QUESTION_BANK_URL", BANK::url);
        registry.add("IMS_URL", IMS::url);
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    StringRedisTemplate redis;
    @MockitoBean
    QuizEventProducer producer;

    /** Writes the option sets. Not a signed-in student. */
    UUID author;
    UUID topic;

    @BeforeEach
    void cleanData() {
        jdbc.execute("TRUNCATE students, sessions, student_progress, mcq_option_set, topics CASCADE");
        redis.execute((org.springframework.data.redis.core.RedisCallback<Void>) c -> { c.serverCommands().flushAll(); return null; });
        BANK.reset();
        IMS.reset();
        author = UUID.randomUUID();
        jdbc.update("INSERT INTO students (id, created_at, updated_at) VALUES (?, now(), now())", author);
        topic = topic("Spring Boot", "ANY", "spring");
    }

    UUID topic(String skill, String mode, String... tags) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO topics (id, created_at, updated_at, skill, tag_labels, tag_mode) "
                + "VALUES (?, now(), now(), ?, to_jsonb(?::text[]), ?)", id, skill, "{" + String.join(",", tags) + "}", mode);
        return id;
    }

    /** A bank question with options for its current version: "right" is correct, "wrong" is not. */
    UUID question(Integer intensity, String... tags) {
        UUID id = BANK.add(intensity, tags);
        options(id, 1);
        return id;
    }

    void options(UUID question, int version) {
        UUID right = UUID.randomUUID();
        jdbc.update("INSERT INTO mcq_option_set (question_id, question_version, options, correct_option_id, explanation, "
                        + "source, created_by, created_at) VALUES (?, ?, ?::jsonb, ?, 'because', 'MANUAL', ?, now())",
                question, version, "[{\"id\":\"%s\",\"text\":\"right\"},{\"id\":\"%s\",\"text\":\"wrong\"}]"
                        .formatted(right, UUID.randomUUID()), right, author);
    }

    /** The correct answer to the question a session is on, or a made-up one. */
    UUID rightAnswer(String session) {
        return jdbc.queryForList("SELECT o.correct_option_id FROM sessions s JOIN mcq_option_set o "
                + "ON o.id = s.current_option_set_id WHERE s.id = ?::uuid", UUID.class, session)
                .stream().findFirst().orElseGet(UUID::randomUUID);
    }

    ResultActions submit(String session, String token) throws Exception {
        return send(post("/api/quiz/answer/submit").contentType(MediaType.APPLICATION_JSON)
                .content("{\"sessionId\":\"%s\",\"answerId\":\"%s\"}".formatted(session, rightAnswer(session))), token);
    }

    String start(String token) throws Exception {
        String body = send(post("/api/quiz/sessions/start").contentType(MediaType.APPLICATION_JSON)
                .content("{\"topicId\":\"%s\"}".formatted(topic)), token)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.sessionId");
    }

    ResultActions send(MockHttpServletRequestBuilder request, String token) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + token));
    }

    Integer studentCount() {
        return jdbc.queryForObject("SELECT count(*) FROM students WHERE idp_issuer IS NOT NULL", Integer.class);
    }

    static String auth0(String subject, String email, String... permissions) throws Exception {
        return sign(claims(AUTH0, subject).audience(AUDIENCE).claim("email", email)
                .claim("permissions", permissions.length == 0 ? List.of("quiz:take") : List.of(permissions))
                .expirationTime(Date.from(Instant.now().plusSeconds(600))), KEY);
    }

    static String authService(String subject) throws Exception {
        return sign(claims("auth-service", subject).expirationTime(Date.from(Instant.now().plusSeconds(600))),
                new JWSHeader(JWSAlgorithm.HS512), new MACSigner(QuizServiceApplicationTests.SECRET));
    }

    static JWTClaimsSet.Builder claims(String issuer, String subject) {
        return new JWTClaimsSet.Builder().issuer(issuer).subject(subject);
    }

    static String sign(JWTClaimsSet.Builder claims, RSAKey key) throws Exception {
        return sign(claims, new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), new RSASSASigner(key));
    }

    static String sign(JWTClaimsSet.Builder claims, JWSHeader header, JWSSigner signer) throws Exception {
        SignedJWT jwt = new SignedJWT(header, claims.build());
        jwt.sign(signer);
        return jwt.serialize();
    }

    static RSAKey key() {
        try {
            return new RSAKeyGenerator(2048).keyID("test").generate();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static HttpServer jwks() {
        try {
            byte[] body = new JWKSet(KEY.toPublicJWK()).toString().getBytes();
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.createContext("/jwks.json", exchange -> {
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            return server;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
