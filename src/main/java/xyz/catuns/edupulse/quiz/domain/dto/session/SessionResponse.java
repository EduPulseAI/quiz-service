package xyz.catuns.edupulse.quiz.domain.dto.session;

import xyz.catuns.edupulse.quiz.domain.entity.SessionMode;
import com.fasterxml.jackson.annotation.JsonInclude;
import xyz.catuns.edupulse.common.messaging.events.session.SessionEventType;
import xyz.catuns.edupulse.quiz.domain.dto.question.QuizQuestion;

import java.util.UUID;

/** @param currentQuestion only when one session is read, because its text comes from the question bank */
public record SessionResponse(
        UUID id,
        UUID studentId,
        SessionMode mode,
        UUID topicId,
        UUID currentQuestionId,
        Integer currentQuestionVersion,
        Integer currentIntensity,
        SessionEventType status,
        @JsonInclude(JsonInclude.Include.NON_NULL) QuizQuestion currentQuestion
) {
}
