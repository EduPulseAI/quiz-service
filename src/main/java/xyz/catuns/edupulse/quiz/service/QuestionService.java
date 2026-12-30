package xyz.catuns.edupulse.quiz.service;

import xyz.catuns.edupulse.quiz.domain.dto.question.QuizQuestion;
import xyz.catuns.edupulse.quiz.domain.entity.Session;

import java.util.UUID;

public interface QuestionService {

    /** @param adjustment how much harder (positive) or easier (negative) than the current question */
    QuizQuestion getNextQuestion(UUID studentId, UUID sessionId, int adjustment);

    /** Chooses a question, makes it the session's current one and saves the session. */
    QuizQuestion askNext(Session session, int adjustment);

    /** The question the session is on, at the version it was asked. Null for sessions from before the bank. */
    QuizQuestion getCurrentQuestion(Session session);
}
