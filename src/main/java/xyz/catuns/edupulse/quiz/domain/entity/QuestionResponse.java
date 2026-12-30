package xyz.catuns.edupulse.quiz.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** What a student answered, or how they rated themselves, on one version of a bank question. Never updated. */
@Getter
@Entity
@Immutable
@NoArgsConstructor
@Table(name = "question_response")
public class QuestionResponse {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_id", nullable = false)
    private UUID studentId;

    @Column(name = "session_id", nullable = false)
    private UUID sessionId;

    @Column(name = "question_id", nullable = false)
    private UUID questionId;

    @Column(name = "question_version", nullable = false)
    private int questionVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false)
    private SessionMode kind;

    /** MCQ only. */
    @Column(name = "chosen_option_id")
    private UUID chosenOptionId;

    /** MCQ only. */
    @Column(name = "correct")
    private Boolean correct;

    /** Prep only: 1 (could not answer) to 5 (confident). */
    @Column(name = "rating")
    private Integer rating;

    @Column(name = "time_spent_ms", nullable = false)
    private long timeSpentMs;

    @Column(name = "answered_at", nullable = false)
    private Instant answeredAt;

    public static QuestionResponse answer(Session session, UUID chosenOptionId, boolean correct) {
        QuestionResponse response = new QuestionResponse(session, SessionMode.MCQ);
        response.chosenOptionId = chosenOptionId;
        response.correct = correct;
        return response;
    }

    public static QuestionResponse rating(Session session, int rating) {
        QuestionResponse response = new QuestionResponse(session, SessionMode.PREP);
        response.rating = rating;
        return response;
    }

    /** About the question the session is on, which it has been on since it was last saved. */
    private QuestionResponse(Session session, SessionMode kind) {
        this.studentId = session.getStudentId();
        this.sessionId = session.getId();
        this.questionId = session.getCurrentQuestionId();
        this.questionVersion = session.getCurrentQuestionVersion();
        this.kind = kind;
        this.answeredAt = Instant.now();
        this.timeSpentMs = Math.max(0, Duration.between(session.getUpdatedAt(), answeredAt).toMillis());
    }
}
