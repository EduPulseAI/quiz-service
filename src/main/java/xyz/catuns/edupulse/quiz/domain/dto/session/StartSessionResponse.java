package xyz.catuns.edupulse.quiz.domain.dto.session;

import xyz.catuns.edupulse.quiz.domain.dto.question.QuizQuestion;

import java.util.UUID;

/** @param question the first question, or the open one when the session is resumed */
public record StartSessionResponse(
        UUID sessionId,
        long startedAt,
        QuizQuestion question
) {
}
