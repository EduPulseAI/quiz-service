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
class StudentIdentityTests extends ApiTest {

    @Autowired
    StudentService students;

    @BeforeEach
    void questions() {
        question(3, "spring");
        question(3, "spring");
    }

    @Test
    void signingInRepeatedlyCreatesOneStudent() throws Exception {
        String token = auth0("github|1", "ada@example.com");
        String first = start(token);
        String second = start(token);

        assertThat(second).isEqualTo(first);
        assertThat(jdbc.queryForList("SELECT idp_issuer || idp_subject FROM students WHERE idp_issuer IS NOT NULL", String.class))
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
        UUID adaId = jdbc.queryForObject("SELECT id FROM students WHERE idp_issuer IS NOT NULL", UUID.class);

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
        send(get("/api/quiz/questions/next").param("sessionId", session), mallory)
                .andExpect(status().isNotFound());
        send(post("/api/quiz/sessions/event").contentType(MediaType.APPLICATION_JSON)
                .content("{\"sessionId\":\"%s\",\"eventType\":\"COMPLETED\"}".formatted(session)), mallory)
                .andExpect(status().isNotFound());
        submit(session, mallory).andExpect(status().isBadRequest());
    }

    @Test
    void optionSetsNeedTheirOwnPermissions() throws Exception {
        String path = "/api/quiz/admin/questions/" + BANK.add(null, "spring") + "/versions/1/options";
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
                "/api/quiz/questions/next?sessionId=" + UUID.randomUUID())) {
            send(get(path), token).andExpect(status().isForbidden());
        }
        submit(UUID.randomUUID().toString(), token).andExpect(status().isForbidden());
        assertThat(studentCount()).isZero();
    }

    @Test
    void newestOptionSetIsCurrentAndTheOlderOneStays() throws Exception {
        UUID question = BANK.add(null, "spring");
        BANK.edit(question, "Second version");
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
        String path = "/api/quiz/admin/questions/" + BANK.add(null, "spring") + "/versions/1/options";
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
}
