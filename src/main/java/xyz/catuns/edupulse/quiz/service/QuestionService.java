package xyz.catuns.edupulse.quiz.service;

import org.springframework.security.oauth2.jwt.Jwt;
import xyz.catuns.edupulse.quiz.domain.dto.question.QuizQuestion;
import xyz.catuns.edupulse.quiz.domain.entity.Session;

import java.util.Optional;
import java.util.UUID;

public interface QuestionService {

    /**
     * @param adjustment how much harder (positive) or easier (negative) than the current question; not used in prep
     * @param token      the student's, with which prep mode reads their prep list
     * @return empty when a prep session has no unrated question left
     */
    Optional<QuizQuestion> getNextQuestion(UUID studentId, UUID sessionId, int adjustment, Jwt token);

    /** For an MCQ session: chooses a question, makes it the session's current one and saves the session. */
    QuizQuestion askNext(Session session, int adjustment);

    /** The question the session is on, at the version it was asked. Null for sessions from before the bank. */
    QuizQuestion getCurrentQuestion(Session session);
}
