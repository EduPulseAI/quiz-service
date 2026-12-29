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

/** Sign-in cases S1, S3, S4 and L3 of the test matrix, session ownership, and option sets (M4). */
@SpringBootTest(properties = {
        "JWT_SECRET=" + QuizServiceApplicationTests.SECRET,
        "AUTH0_ISSUER=" + StudentIdentityTests.AUTH0, "AUTH0_AUDIENCE=" + StudentIdentityTests.AUDIENCE,
        "KAFKA_API_KEY=test", "KAFKA_API_SECRET=test",
        "SCHEMA_REGISTRY_API_KEY=test", "SCHEMA_REGISTRY_API_SECRET=test",
        "SCHEMA_REGISTRY_URL=http://localhost:1"})
@ActiveProfiles({"dev", "auth0"})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class StudentIdentityTests {

    static final String AUTH0 = "https://tenant.example.auth0.com/";
    static final String AUDIENCE = "https://api.edupulse.test";

    static final String OPTIONS = "{\"options\":[{\"text\":\"Heap\",\"correct\":true},{\"text\":\"Stack\"}]}";

    static final RSAKey KEY = key();
    static final HttpServer JWKS = jwks();

    @DynamicPropertySource
    static void auth0Keys(DynamicPropertyRegistry registry) {
        registry.add("AUTH0_JWKS_URI", () -> "http://localhost:" + JWKS.getAddress().getPort() + "/jwks.json");
    }

    @AfterAll
    static void stopJwks() {
        JWKS.stop(0);
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    StudentService students;
    @MockitoBean
    QuizEventProducer producer;

    UUID topic;
    UUID rightAnswer;

    @BeforeEach
    void data() {
        jdbc.execute("TRUNCATE students, sessions, student_progress, questions, answer_choices, topics CASCADE");
        topic = UUID.randomUUID();
        jdbc.update("INSERT INTO topics (id, created_at, updated_at, skill) VALUES (?, now(), now(), 'Spring Boot')", topic);
        rightAnswer = question();
        question();
    }

    @Test
    void signingInRepeatedlyCreatesOneStudent() throws Exception {
        String token = auth0("github|1", "ada@example.com");
        String first = start(token);
        String second = start(token);

        assertThat(second).isEqualTo(first);
        assertThat(jdbc.queryForList("SELECT idp_issuer || idp_subject FROM students", String.class))
                .containsExactly(AUTH0 + "github|1");
    }

    @Test
    void simultaneousFirstRequestsCreateOneStudent() throws Exception {
        Jwt token = Jwt.withTokenValue("t").header("alg", "none").claim("iss", AUTH0).subject("github|1").build();
        Callable<UUID> request = () -> students.currentStudentId(token);
        try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
            List<Future<UUID>> ids = pool.invokeAll(Collections.nCopies(8, request));
            assertThat(ids).extracting(Future::get).containsOnly(ids.getFirst().get());
        }
        assertThat(studentCount()).isEqualTo(1);
    }

    @Test
    void sameEmailIsNotTheSameStudent() throws Exception {
        assertThat(start(auth0("github|1", "shared@example.com")))
                .isNotEqualTo(start(auth0("github|2", "shared@example.com")));
        assertThat(studentCount()).isEqualTo(2);
    }

    @Test
    void sameSubjectFromAnotherIssuerIsNotTheSameStudent() throws Exception {
        start(auth0("shared", null));
        start(authService("shared"));
        assertThat(studentCount()).isEqualTo(2);
    }

    @Test
    void refusesTokensAuth0DidNotIssueForThisApi() throws Exception {
        Instant later = Instant.now().plusSeconds(600);
        RSAKey otherKey = new RSAKeyGenerator(2048).keyID(KEY.getKeyID()).generate();
        for (String token : List.of(
                sign(claims(AUTH0, "github|1").audience("another-api").expirationTime(Date.from(later)), KEY),
                sign(claims(AUTH0, "github|1").expirationTime(Date.from(later)), KEY),
                sign(claims(AUTH0, "github|1").audience(AUDIENCE).expirationTime(Date.from(Instant.now().minusSeconds(600))), KEY),
                sign(claims(AUTH0, "github|1").audience(AUDIENCE).expirationTime(Date.from(later)), otherKey),
                sign(claims("https://other.auth0.com/", "github|1").audience(AUDIENCE).expirationTime(Date.from(later)), KEY))) {
            send(get("/api/quiz/sessions"), token).andExpect(status().isUnauthorized());
        }
        assertThat(studentCount()).isZero();
    }

    @Test
    void studentIdInTheRequestIsIgnored() throws Exception {
        String ada = auth0("github|1", null);
        String mallory = auth0("github|2", null);
        start(ada);
        UUID adaId = jdbc.queryForObject("SELECT id FROM students", UUID.class);

        send(post("/api/quiz/sessions/start").contentType(MediaType.APPLICATION_JSON)
                .content("{\"studentId\":\"%s\",\"topicId\":\"%s\"}".formatted(adaId, topic)), mallory)
                .andExpect(status().isCreated());
        send(get("/api/quiz/sessions").param("studentId", adaId.toString()), mallory)
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].studentId").value(org.hamcrest.Matchers.not(adaId.toString())));
    }

    @Test
    void anotherStudentsSessionLooksMissing() throws Exception {
        String ada = auth0("github|1", null);
        String mallory = auth0("github|2", null);
        String session = start(ada);

        send(get("/api/quiz/sessions/" + session), ada).andExpect(status().isOk());
        send(get("/api/quiz/sessions/" + session), mallory).andExpect(status().isNotFound());
        send(get("/api/quiz/questions/next").param("sessionId", session).param("difficulty", "EASY"), mallory)
                .andExpect(status().isNotFound());
        send(post("/api/quiz/sessions/event").contentType(MediaType.APPLICATION_JSON)
                .content("{\"sessionId\":\"%s\",\"eventType\":\"COMPLETED\"}".formatted(session)), mallory)
                .andExpect(status().isNotFound());
        submit(session, mallory).andExpect(status().isBadRequest());
    }

    @Test
    void answersQuestionsWithoutATag() throws Exception {
        String ada = auth0("github|1", null);
        String session = start(ada);
        jdbc.update("UPDATE sessions SET current_question_id = (SELECT id FROM questions WHERE correct_answer_id = ?)", rightAnswer);

        submit(session, ada).andExpect(status().isOk()).andExpect(jsonPath("$.isCorrect").value(true));
        jdbc.update("UPDATE questions SET tag = 'Auto Config'");
        submit(session, ada).andExpect(status().isOk());

        ArgumentCaptor<QuizAnswer> events = ArgumentCaptor.forClass(QuizAnswer.class);
        verify(producer, org.mockito.Mockito.times(2)).publishQuizAnswerEvent(events.capture());
        assertThat(events.getAllValues()).extracting(e -> e.getSkillTag().toString())
                .containsExactly("spring-boot", "spring-boot.auto-config");
    }

    @Test
    void optionSetsNeedTheirOwnPermissions() throws Exception {
        String path = "/api/quiz/admin/questions/" + UUID.randomUUID() + "/versions/1/options";
        for (String token : List.of(auth0("github|1", null), authService("a"), auth0("github|1", null, "options:read"))) {
            send(put(path).contentType(MediaType.APPLICATION_JSON).content(OPTIONS), token).andExpect(status().isForbidden());
        }
        for (String token : List.of(auth0("github|1", null), authService("a"))) {
            send(get(path), token).andExpect(status().isForbidden());
        }
        send(put(path).contentType(MediaType.APPLICATION_JSON).content(OPTIONS), auth0("github|2", null, "options:write"))
                .andExpect(status().isOk());
        send(get(path), auth0("github|3", null, "options:read")).andExpect(status().isOk());
    }

    @Test
    void quizNeedsThePermissionToTakeIt() throws Exception {
        String token = auth0("github|1", null, "options:read");
        for (String path : List.of("/api/quiz/sessions", "/api/quiz/topics",
                "/api/quiz/questions/next?difficulty=EASY&sessionId=" + UUID.randomUUID())) {
            send(get(path), token).andExpect(status().isForbidden());
        }
        submit(UUID.randomUUID().toString(), token).andExpect(status().isForbidden());
        assertThat(studentCount()).isZero();
    }

    @Test
    void newestOptionSetIsCurrentAndTheOlderOneStays() throws Exception {
        UUID question = UUID.randomUUID();
        String path = "/api/quiz/admin/questions/" + question + "/versions/2/options";
        String editor = auth0("github|1", null, "options:read", "options:write");
        send(get(path), editor).andExpect(status().isNotFound());

        send(put(path).contentType(MediaType.APPLICATION_JSON).content(OPTIONS), editor)
                .andExpect(jsonPath("$.source").value("MANUAL"));
        send(put(path).contentType(MediaType.APPLICATION_JSON).content(OPTIONS
                .replace("Heap", "Metaspace").replace("}]", "}],\"source\":\"AI\"")), editor).andExpect(status().isOk());

        String body = send(get(path), editor).andExpect(status().isOk())
                .andExpect(jsonPath("$.options.length()").value(2))
                .andExpect(jsonPath("$.source").value("AI"))
                .andReturn().getResponse().getContentAsString();
        String correct = JsonPath.read(body, "$.correctOptionId");
        assertThat(JsonPath.<List<String>>read(body, "$.options[?(@.id == '" + correct + "')].text")).containsExactly("Metaspace");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM mcq_option_set WHERE question_id = ?", Integer.class, question))
                .isEqualTo(2);
        send(get(path.replace("/2/", "/3/")), editor).andExpect(status().isNotFound());
    }

    @Test
    void refusesOptionSetsThatCannotBeAnswered() throws Exception {
        String path = "/api/quiz/admin/questions/" + UUID.randomUUID() + "/versions/1/options";
        String editor = auth0("github|1", null, "options:read", "options:write");
        for (String body : List.of(
                "{}",
                "{\"options\":[{\"text\":\"Only\",\"correct\":true}]}",
                "{\"options\":[{\"text\":\"A\"},{\"text\":\"B\"}]}",
                "{\"options\":[{\"text\":\"A\",\"correct\":true},{\"text\":\"B\",\"correct\":true}]}",
                "{\"options\":[{\"text\":\"A\",\"correct\":true},{\"text\":\" A \"}]}",
                "{\"options\":[{\"text\":\"A\",\"correct\":true},{\"text\":\" \"}]}",
                "{\"options\":[{\"text\":\"A\",\"correct\":true},null]}")) {
            send(put(path).contentType(MediaType.APPLICATION_JSON).content(body), editor).andExpect(status().isBadRequest());
        }
        send(put(path.replace("/1/", "/0/")).contentType(MediaType.APPLICATION_JSON).content(OPTIONS), editor)
                .andExpect(status().isBadRequest());
    }

    private ResultActions submit(String session, String token) throws Exception {
        return send(post("/api/quiz/answer/submit").contentType(MediaType.APPLICATION_JSON)
                .content("{\"sessionId\":\"%s\",\"answerId\":\"%s\"}".formatted(session, rightAnswer)), token);
    }

    private String start(String token) throws Exception {
        String body = send(post("/api/quiz/sessions/start").contentType(MediaType.APPLICATION_JSON)
                .content("{\"topicId\":\"%s\"}".formatted(topic)), token)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.sessionId");
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String token) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + token));
    }

    private Integer studentCount() {
        return jdbc.queryForObject("SELECT count(*) FROM students", Integer.class);
    }

    private UUID question() {
        UUID question = UUID.randomUUID();
        UUID right = UUID.randomUUID();
        jdbc.update("INSERT INTO questions (id, created_at, updated_at, difficulty_level, question_text, topic_id) "
                + "VALUES (?, now(), now(), 2, 'Question', ?)", question, topic);
        jdbc.update("INSERT INTO answer_choices (id, created_at, updated_at, value, question_id) "
                + "VALUES (?, now(), now(), 'right', ?)", right, question);
        jdbc.update("UPDATE questions SET correct_answer_id = ? WHERE id = ?", right, question);
        return right;
    }

    private static String auth0(String subject, String email, String... permissions) throws Exception {
        return sign(claims(AUTH0, subject).audience(AUDIENCE).claim("email", email)
                .claim("permissions", permissions.length == 0 ? List.of("quiz:take") : List.of(permissions))
                .expirationTime(Date.from(Instant.now().plusSeconds(600))), KEY);
    }

    private static String authService(String subject) throws Exception {
        return sign(claims("auth-service", subject).expirationTime(Date.from(Instant.now().plusSeconds(600))),
                new JWSHeader(JWSAlgorithm.HS512), new MACSigner(QuizServiceApplicationTests.SECRET));
    }

    private static JWTClaimsSet.Builder claims(String issuer, String subject) {
        return new JWTClaimsSet.Builder().issuer(issuer).subject(subject);
    }

    private static String sign(JWTClaimsSet.Builder claims, RSAKey key) throws Exception {
        return sign(claims, new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), new RSASSASigner(key));
    }

    private static String sign(JWTClaimsSet.Builder claims, JWSHeader header, JWSSigner signer) throws Exception {
        SignedJWT jwt = new SignedJWT(header, claims.build());
        jwt.sign(signer);
        return jwt.serialize();
    }

    private static RSAKey key() {
        try {
            return new RSAKeyGenerator(2048).keyID("test").generate();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static HttpServer jwks() {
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
