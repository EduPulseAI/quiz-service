package xyz.catuns.edupulse.quiz.domain.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import xyz.catuns.edupulse.quiz.service.QuestionPool;
import xyz.catuns.edupulse.common.messaging.events.session.SessionEventType;

import java.time.Instant;
import java.util.UUID;


@Getter
@Setter
@Entity
@Table(name = "sessions",
    indexes = @Index(name = "idx_student_session", columnList = "student_id"))
public class Session extends BaseEntity {

    @Column(name = "student_id", nullable = false)
    private UUID studentId;

    @Column(name = "instructor_id")
    private UUID instructorId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "topic_id")
    private Topic topic;

    /** A question in the bank. Sessions from before the bank have no version or option set. */
    @Column(name = "current_question_id")
    private UUID currentQuestionId;

    @Column(name = "current_question_version")
    private Integer currentQuestionVersion;

    /** Exactly what the student was shown, even if an editor writes newer options meanwhile. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "current_option_set_id")
    private McqOptionSet currentOptionSet;

    /** Of the current question, on the bank's scale. The next question is chosen relative to it. */
    @Column(name = "current_intensity")
    private Integer currentIntensity;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status")
    private SessionEventType status;

    public void ask(QuestionPool.Choice choice) {
        this.currentQuestionId = choice.question().id();
        this.currentQuestionVersion = choice.question().version();
        this.currentOptionSet = choice.optionSet();
        this.currentIntensity = choice.intensity();
    }
}
