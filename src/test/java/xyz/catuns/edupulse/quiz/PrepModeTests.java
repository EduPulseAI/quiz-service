package xyz.catuns.edupulse.quiz;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Prep review from the student's IMS list, and the response history: cases M3 (prep) and P1 to P4. */
class PrepModeTests extends ApiTest {

    static final String ADA = "github|1";
    String ada;

    @BeforeEach
    void signIn() throws Exception {
        ada = auth0(ADA, "ada@example.com");
    }

    /** M3: none of these has options. */
    @Test
    void walksTheListInOrderAndEnds() throws Exception {
        List<UUID> list = prepList(3);
        String session = startPrep(ada);

        List<UUID> asked = new ArrayList<>();
        for (UUID expected : list) {
            asked.add(current(session));
            rate(session, expected, 3).andExpect(status().isNoContent());
            if (asked.size() < list.size()) {
                next(session).andExpect(status().isOk())
                        .andExpect(jsonPath("$.text").value("Question " + list.get(asked.size())))
                        .andExpect(jsonPath("$.choices").isEmpty());
            }
        }
        assertThat(asked).isEqualTo(list);
        next(session).andExpect(status().isNoContent());
    }

    /** P1 */
    @Test
    void ratingsKeepTheQuestionVersionTheStudentSaw() throws Exception {
        UUID question = prepList(1).getFirst();
        BANK.edit(question, "Second version");
        String session = startPrep(ada);
        BANK.edit(question, "Third version");

        send(get("/api/quiz/sessions/" + session), ada).andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("PREP"))
                .andExpect(jsonPath("$.topicId").value(nullValue()))
                .andExpect(jsonPath("$.currentQuestion.text").value("Second version"));
        rate(session, question, 4).andExpect(status().isNoContent());

        Map<String, Object> row = jdbc.queryForMap("SELECT r.*, s.student_id AS owner FROM question_response r "
                + "JOIN sessions s ON s.id = r.session_id");
        assertThat(row).containsEntry("question_id", question).containsEntry("question_version", 2)
                .containsEntry("kind", "PREP").containsEntry("rating", 4)
                .containsEntry("correct", null).containsEntry("chosen_option_id", null)
                .containsEntry("student_id", row.get("owner")).containsEntry("session_id", UUID.fromString(session));
        assertThat((Long) row.get("time_spent_ms")).isNotNegative();
    }

    /** P2 */
    @Test
    void skippedQuestionsComeBackAndRetiredOnesDoNot() throws Exception {
        List<UUID> list = prepList(4);
        BANK.retire(list.get(1));
        BANK.questions.remove(list.get(3));
        String session = startPrep(ada);
        next(session).andExpect(jsonPath("$.id").value(list.get(2).toString()));
        rate(session, list.get(2), 5);
        next(session).andExpect(jsonPath("$.id").value(list.get(0).toString()));
        next(session).andExpect(jsonPath("$.id").value(list.get(0).toString()));

        // The list is read again each time
        UUID added = BANK.add(null, "new");
        IMS.lists.put(ADA, List.of(added, list.get(2)));
        next(session).andExpect(jsonPath("$.id").value(added.toString()));
        rate(session, added, 1);
        next(session).andExpect(status().isNoContent());
    }

    /** P3: IMS gets the student's own token and no other detail, and the bank never sees that token. */
    @Test
    void imsKnowsTheStudentByTheirToken() throws Exception {
        prepList(2);
        next(startPrep(ada)).andExpect(status().isOk());

        assertThat(IMS.requests).hasSize(2).allSatisfy(request ->
                assertThat(request).containsExactly("/edupulse/prep", "Bearer " + ada));
        assertThat(BANK.requests).isNotEmpty().allSatisfy(request ->
                assertThat(request[1]).startsWith("Bearer ").isNotEqualTo("Bearer " + ada));
    }

    /** P4 */
    @Test
    void saysWhyThereIsNoPrepList() throws Exception {
        start(ada, "{\"mode\":\"PREP\"}").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value(containsString(ADA)));
        IMS.lists.put(ADA, List.of());
        start(ada, "{\"mode\":\"PREP\"}").andExpect(status().isNotFound());
        for (int refused : new int[]{401, 403, 500}) {
            IMS.failure = refused;
            start(ada, "{\"mode\":\"PREP\"}").andExpect(status().isServiceUnavailable());
        }
        int before = IMS.requests.size();
        start(authService(UUID.randomUUID().toString()), "{\"mode\":\"PREP\"}").andExpect(status().isForbidden());
        assertThat(IMS.requests).as("an auth-service token never leaves EduPulse").hasSize(before);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM sessions", Integer.class)).isZero();
    }

    @Test
    void refusesRatingsThatDoNotFitTheSession() throws Exception {
        List<UUID> list = prepList(2);
        String session = startPrep(ada);
        for (int rating : new int[]{0, 6}) {
            rate(session, list.getFirst(), rating).andExpect(status().isBadRequest());
        }
        rate(session, list.get(1), 3).andExpect(status().isConflict());
        String ben = auth0("github|2", null);
        send(rating(session, list.getFirst(), 3), ben).andExpect(status().isNotFound());
        submit(session, ada).andExpect(status().isBadRequest());

        question(3, "spring");
        String quiz = start(ada);
        rate(quiz, UUID.randomUUID(), 3).andExpect(status().isBadRequest());

        complete(session);
        rate(session, list.getFirst(), 3).andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM question_response", Integer.class)).isZero();
    }

    @Test
    void prepResumesUntilCompletedAndIsSeparateFromQuizzes() throws Exception {
        question(3, "spring");
        prepList(2);
        String quiz = start(ada);
        String prep = startPrep(ada);
        assertThat(prep).isNotEqualTo(quiz);
        assertThat(startPrep(ada)).isEqualTo(prep);
        assertThat(start(ada)).isEqualTo(quiz);
        complete(prep);
        next(prep).andExpect(status().isConflict());
        assertThat(startPrep(ada)).isNotEqualTo(prep);

        start(ada, "{}").andExpect(status().isBadRequest());
        start(ada, "{\"mode\":\"MCQ\"}").andExpect(status().isBadRequest());
        start(ada, "{\"mode\":\"OTHER\"}").andExpect(status().isBadRequest());
    }

    @Test
    void quizAnswersAreKeptToo() throws Exception {
        UUID question = question(3, "spring");
        String session = start(ada);
        UUID right = rightAnswer(session);
        submit(session, ada).andExpect(status().isOk());

        assertThat(jdbc.queryForMap("SELECT * FROM question_response")).containsEntry("question_id", question)
                .containsEntry("question_version", 1).containsEntry("kind", "MCQ")
                .containsEntry("chosen_option_id", right).containsEntry("correct", true).containsEntry("rating", null);
    }

    private List<UUID> prepList(int size) {
        List<UUID> list = IntStream.range(0, size).mapToObj(i -> BANK.add(null, "prep")).toList();
        IMS.lists.put(ADA, list);
        return list;
    }

    private String startPrep(String token) throws Exception {
        return JsonPath.read(start(token, "{\"mode\":\"PREP\"}").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.sessionId");
    }

    private ResultActions start(String token, String body) throws Exception {
        return send(post("/api/quiz/sessions/start").contentType(MediaType.APPLICATION_JSON).content(body), token);
    }

    private ResultActions next(String session) throws Exception {
        return send(get("/api/quiz/questions/next").param("sessionId", session), ada);
    }

    private void complete(String session) throws Exception {
        send(post("/api/quiz/sessions/event").contentType(MediaType.APPLICATION_JSON)
                .content("{\"sessionId\":\"%s\",\"eventType\":\"COMPLETED\"}".formatted(session)), ada)
                .andExpect(status().isAccepted());
    }

    private ResultActions rate(String session, UUID question, int rating) throws Exception {
        return send(rating(session, question, rating), ada);
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder rating(
            String session, UUID question, int rating) {
        return post("/api/quiz/prep/ratings").contentType(MediaType.APPLICATION_JSON)
                .content("{\"sessionId\":\"%s\",\"questionId\":\"%s\",\"rating\":%d}".formatted(session, question, rating));
    }

    private UUID current(String session) {
        return jdbc.queryForObject("SELECT current_question_id FROM sessions WHERE id = ?::uuid", UUID.class, session);
    }
}
