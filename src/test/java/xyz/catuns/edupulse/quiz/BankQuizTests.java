package xyz.catuns.edupulse.quiz;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import xyz.catuns.edupulse.common.messaging.events.quiz.QuizAnswer;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Questions from the bank: cases N1 to N5, M1, M3, M5 and E4 of the test matrix. */
class BankQuizTests extends ApiTest {

    String ada;

    @BeforeEach
    void signIn() throws Exception {
        ada = auth0("github|1", "ada@example.com");
    }

    /** N1 */
    @Test
    void topicTagsMatchAnyOrAll() throws Exception {
        UUID both = question(3, "java", "kafka");
        UUID java = question(3, "java");
        UUID kafka = question(3, "Kafka");
        question(3, "sql");

        assertThat(asked(start(topic("Any", "ANY", "java", "kafka")), 6)).containsExactlyInAnyOrder(both, java, kafka);
        redis.delete(redis.keys("recent_questions:*"));
        assertThat(asked(start(topic("All", "ALL", "java", "kafka")), 3)).containsExactly(both);
    }

    /** N2 */
    @Test
    void adjustmentMovesTheIntensityWithinTheScale() throws Exception {
        List<UUID> byIntensity = IntStream.rangeClosed(1, 5).mapToObj(i -> question(i, "spring")).toList();
        String session = start(ada);
        assertThat(current(session)).isEqualTo(byIntensity.get(2));

        assertThat(next(session, 1)).isEqualTo(byIntensity.get(3));
        assertThat(next(session, 2)).isEqualTo(byIntensity.get(4));
        redis.delete(redis.keys("recent_questions:*"));
        assertThat(next(session, -2)).isEqualTo(byIntensity.get(2));
        assertThat(next(session, -2)).isEqualTo(byIntensity.get(0));

        for (String adjustment : List.of("3", "-3", "x")) {
            send(get("/api/quiz/questions/next").param("sessionId", session).param("adjustment", adjustment), ada)
                    .andExpect(status().isBadRequest());
        }
    }

    /** N3 */
    @Test
    void unrankedQuestionsSitInTheMiddleAndSaySo() throws Exception {
        UUID unranked = question(null, "spring");
        question(1, "spring");
        question(5, "spring");
        String session = start(ada);

        assertThat(current(session)).isEqualTo(unranked);
        send(get("/api/quiz/sessions/" + session), ada)
                .andExpect(jsonPath("$.currentQuestion.intensity").value(nullValue()))
                .andExpect(jsonPath("$.currentIntensity").value(3));
    }

    /** N4 */
    @Test
    void smallPoolsRepeatButNotTwiceInARow() throws Exception {
        question(3, "spring");
        question(3, "spring");
        String session = start(ada);
        UUID previous = current(session);
        for (int i = 0; i < 6; i++) {
            UUID next = next(session, 0);
            assertThat(next).isNotEqualTo(previous);
            previous = next;
        }
        UUID only = question(3, "lonely");
        assertThat(asked(start(topic("Lonely", "ANY", "lonely")), 3)).containsExactly(only);
    }

    /** N5: no wait for the cache to expire. */
    @Test
    void retiredQuestionsStopAtOnce() throws Exception {
        UUID kept = question(3, "spring");
        UUID retired = question(3, "spring");
        String session = start(ada);
        BANK.retire(retired);
        assertThat(asked(session, 4)).containsExactly(kept);
    }

    /** M1 and M3 */
    @Test
    void onlyTheCurrentVersionWithOptionsIsAsked() throws Exception {
        UUID kept = question(3, "spring");
        UUID edited = question(3, "spring");
        BANK.add(3, "spring"); // no options
        String session = start(ada);
        assertThat(asked(session, 4)).containsExactlyInAnyOrder(kept, edited);

        BANK.edit(edited, "New text");
        assertThat(asked(session, 4)).containsExactly(kept);

        send(put("/api/quiz/admin/questions/" + edited + "/versions/2/options").contentType(MediaType.APPLICATION_JSON)
                .content(OPTIONS), auth0("github|2", null, "options:write")).andExpect(status().isOk());
        assertThat(asked(session, 4)).containsExactlyInAnyOrder(kept, edited);
    }

    /** M5 */
    @Test
    void openQuestionsNeverSayWhichChoiceIsCorrect() throws Exception {
        question(3, "spring");
        for (var request : List.of(
                post("/api/quiz/sessions/start").contentType(MediaType.APPLICATION_JSON).content("{\"topicId\":\"" + topic + "\"}"),
                get("/api/quiz/questions/next").param("sessionId", start(ada)),
                get("/api/quiz/sessions/" + start(ada)))) {
            send(request, ada).andExpect(status().is2xxSuccessful())
                    .andExpect(content().string(containsString("choiceId")))
                    .andExpect(content().string(not(containsString("orrect"))))
                    .andExpect(content().string(not(containsString("because"))));
        }
    }

    @Test
    void choicesKeepTheirOrderWithinASessionOnly() throws Exception {
        question(3, "spring");
        Set<List<String>> orders = new HashSet<>();
        for (int i = 0; i < 12; i++) {
            String token = auth0("github|1" + i, null);
            String session = start(token);
            String path = "$.currentQuestion.choices[*].value";
            List<String> order = JsonPath.read(body("/api/quiz/sessions/" + session, token), path);
            assertThat(JsonPath.<List<String>>read(body("/api/quiz/sessions/" + session, token), path)).isEqualTo(order);
            orders.add(order);
        }
        assertThat(orders).hasSize(2);
    }

    /** E4, and the answer is judged by the options the student saw. */
    @Test
    void answersCountAgainstTheOptionsShown() throws Exception {
        UUID question = question(4, "spring");
        String session = start(ada);
        UUID shown = rightAnswer(session);
        options(question, 1); // an editor saves again meanwhile

        submit(session, ada).andExpect(status().isOk())
                .andExpect(jsonPath("$.isCorrect").value(true))
                .andExpect(jsonPath("$.correctAnswerId").value(shown.toString()))
                .andExpect(jsonPath("$.correctAnswer").value("right"))
                .andExpect(jsonPath("$.explanation").value("because"));

        ArgumentCaptor<QuizAnswer> event = ArgumentCaptor.forClass(QuizAnswer.class);
        verify(producer).publishQuizAnswerEvent(event.capture());
        assertThat(event.getValue().getQuestionId().toString()).isEqualTo(question.toString());
        assertThat(event.getValue().getSkillTag().toString()).isEqualTo("spring-boot");
        assertThat(event.getValue().getDifficultyLevel()).isEqualTo(4);
        assertThat(event.getValue().getTimeSpentMs()).isBetween(0L, 60_000L);
        assertThat(jdbc.queryForObject("SELECT questions_correct FROM student_progress", Integer.class)).isEqualTo(1);

        send(post("/api/quiz/answer/submit").contentType(MediaType.APPLICATION_JSON)
                .content("{\"sessionId\":\"%s\",\"answerId\":\"%s\"}".formatted(session, UUID.randomUUID())), ada)
                .andExpect(status().isBadRequest());
    }

    @Test
    void completedSessionsStayCompletedAndTheNextStartIsNew() throws Exception {
        question(3, "spring");
        String session = start(ada);
        event(session, "PAUSED");
        assertThat(start(ada)).isEqualTo(session);

        event(session, "COMPLETED");
        event(session, "DWELL"); // arrives late
        send(get("/api/quiz/sessions/" + session), ada).andExpect(jsonPath("$.status").value("COMPLETED"));
        assertThat(jdbc.queryForObject("SELECT ended_at IS NOT NULL FROM sessions", Boolean.class)).isTrue();
        send(get("/api/quiz/questions/next").param("sessionId", session), ada).andExpect(status().isConflict());
        assertThat(start(ada)).isNotEqualTo(session);
    }

    private void event(String session, String type) throws Exception {
        send(post("/api/quiz/sessions/event").contentType(MediaType.APPLICATION_JSON)
                .content("{\"sessionId\":\"%s\",\"eventType\":\"%s\"}".formatted(session, type)), ada)
                .andExpect(status().isAccepted());
    }

    /** More questions than one page or one batch holds. */
    @Test
    void readsLargePoolsInParts() throws Exception {
        for (int i = 0; i < 204; i++) {
            question(1, "spring");
        }
        UUID last = question(3, "spring");
        assertThat(current(start(ada))).isEqualTo(last);
        assertThat(BANK.requests).filteredOn(r -> r[0].equals("questions")).hasSize(3);
        assertThat(BANK.requests).filteredOn(r -> r[0].equals("questions:batch-get")).hasSize(3); // 2 + the check

        BANK.requests.clear();
        next(start(ada), 0);
        assertThat(BANK.requests).filteredOn(r -> r[0].equals("questions")).isEmpty();
    }

    @Test
    void callsTheBankAsItselfAndNeverAsTheStudent() throws Exception {
        question(3, "spring");
        start(ada);
        JWKSet keys = JWKSet.parse(mvc.perform(get("/.well-known/jwks.json")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(keys.getKeys()).noneMatch(key -> key.isPrivate());

        assertThat(BANK.requests).isNotEmpty();
        for (String[] request : BANK.requests) {
            SignedJWT token = SignedJWT.parse(request[1].substring("Bearer ".length()));
            assertThat(token.verify(new RSASSAVerifier(keys.getKeys().getFirst().toRSAKey()))).isTrue();
            assertThat(token.getJWTClaimsSet().getIssuer()).isEqualTo("quiz-service");
            assertThat(token.getJWTClaimsSet().getAudience()).containsExactly("question-bank");
            assertThat(token.getJWTClaimsSet().getExpirationTime().toInstant())
                    .isBefore(Instant.now().plus(Duration.ofMinutes(6)));
            assertThat(token.getJWTClaimsSet().toString()).doesNotContain("github|1", "ada@example.com");
            send(get("/api/quiz/topics"), token.serialize()).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void bankOutageIsATemporaryProblem() throws Exception {
        question(3, "spring");
        String session = start(ada);
        BANK.down = true;
        send(get("/api/quiz/questions/next").param("sessionId", session), ada).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("Questions are not available right now. Try again later."));
        submit(session, ada).andExpect(status().isOk());
        send(get("/api/quiz/sessions"), ada).andExpect(status().isOk());
        BANK.down = false;
        next(session, 0);
    }

    @Test
    void topicWithNoReadyQuestionsIsNotFoundAndLeavesNoSession() throws Exception {
        BANK.add(3, "spring");
        send(post("/api/quiz/sessions/start").contentType(MediaType.APPLICATION_JSON)
                .content("{\"topicId\":\"%s\"}".formatted(topic)), ada).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM sessions", Integer.class)).isZero();
    }

    @Test
    void optionsNeedAVersionTheBankHas() throws Exception {
        UUID question = BANK.add(3, "spring");
        String editor = auth0("github|2", null, "options:write");
        for (String path : List.of(question + "/versions/2", UUID.randomUUID() + "/versions/1")) {
            send(put("/api/quiz/admin/questions/" + path + "/options").contentType(MediaType.APPLICATION_JSON)
                    .content(OPTIONS), editor).andExpect(status().isNotFound());
        }
    }

    @Test
    void editorsFindQuestionsAndSeeWhichHaveOptions() throws Exception {
        String editor = auth0("github|2", null, "options:write");
        UUID ready = question(3, "java", "kafka");
        UUID edited = question(3, "java");
        BANK.edit(edited, "Compare C++ & Java, 100% honestly");
        UUID retired = question(3, "java");
        BANK.retire(retired);
        UUID sql = BANK.add(null, "sql");

        search(editor).andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items[*].id", containsInAnyOrder(ready.toString(), edited.toString(), sql.toString())));
        search(editor, "tags", "java,kafka").andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(ready.toString()))
                .andExpect(jsonPath("$.items[0].text").value("Question " + ready))
                .andExpect(jsonPath("$.items[0].tags.length()").value(2))
                .andExpect(jsonPath("$.items[0].hasOptions").value(true));
        search(editor, "tags", "sql,kafka", "tagMode", "ANY").andExpect(jsonPath("$.total").value(2));
        // Its options are for version 1
        search(editor, "q", "c++ & java, 100%").andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].version").value(2))
                .andExpect(jsonPath("$.items[0].hasOptions").value(false));
        search(editor, "q", "nothing like this").andExpect(jsonPath("$.items").isEmpty());
        search(editor, "page", "1", "size", "2").andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.page").value(1)).andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.total").value(3));
    }

    /** S4 */
    @Test
    void onlyEditorsSearchTheBank() throws Exception {
        for (String token : List.of(ada, auth0("github|2", null, "quiz:take", "options:read"), authService("a@b.c"))) {
            send(get("/api/quiz/admin/questions"), token).andExpect(status().isForbidden());
        }
        assertThat(BANK.requests).isEmpty();
    }

    @Test
    void searchesTheBankWouldRefuseAreBadRequests() throws Exception {
        String editor = auth0("github|2", null, "options:write");
        String manyTags = String.join(",", java.util.Collections.nCopies(21, "a"));
        for (String[] param : new String[][]{{"page", "-1"}, {"size", "0"}, {"size", "101"}, {"tagMode", "some"},
                {"q", "x".repeat(201)}, {"tags", "x".repeat(101)}, {"tags", manyTags}}) {
            send(get("/api/quiz/admin/questions").param(param[0], param[1]), editor).andExpect(status().isBadRequest());
        }
        assertThat(BANK.requests).isEmpty();
        BANK.down = true;
        send(get("/api/quiz/admin/questions"), editor).andExpect(status().isServiceUnavailable());
    }

    private org.springframework.test.web.servlet.ResultActions search(String token, String... params) throws Exception {
        var request = get("/api/quiz/admin/questions");
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return send(request, token).andExpect(status().isOk());
    }

    @Test
    void topicsAreTagFilters() throws Exception {
        create("{\"skill\":\"Kafka\"}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.tagLabels[0]").value("Kafka")).andExpect(jsonPath("$.tagMode").value("ANY"));
        create("{\"skill\":\"Streams\",\"tagLabels\":[\"kafka\",\"java\"],\"tagMode\":\"ALL\"}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.tagLabels.length()").value(2)).andExpect(jsonPath("$.tagMode").value("ALL"));
        for (String body : List.of("{}", "{\"skill\":\"A\",\"tagLabels\":[]}", "{\"skill\":\"A\",\"tagLabels\":[\"a,b\"]}",
                "{\"skill\":\"A\",\"tagLabels\":[\" \"]}")) {
            create(body).andExpect(status().isBadRequest());
        }
    }

    private org.springframework.test.web.servlet.ResultActions create(String body) throws Exception {
        return send(post("/api/quiz/topics").contentType(MediaType.APPLICATION_JSON).content(body), ada);
    }

    private String start(UUID topicId) throws Exception {
        topic = topicId;
        return start(ada);
    }

    private Set<UUID> asked(String session, int times) throws Exception {
        Set<UUID> ids = new HashSet<>();
        for (int i = 0; i < times; i++) {
            ids.add(next(session, 0));
        }
        return ids;
    }

    private UUID next(String session, int adjustment) throws Exception {
        return UUID.fromString(JsonPath.read(send(get("/api/quiz/questions/next").param("sessionId", session)
                .param("adjustment", "" + adjustment), ada).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.id"));
    }

    private UUID current(String session) throws Exception {
        return UUID.fromString(JsonPath.read(body("/api/quiz/sessions/" + session, ada), "$.currentQuestion.id"));
    }

    private String body(String path, String token) throws Exception {
        return send(get(path), token).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }
}
