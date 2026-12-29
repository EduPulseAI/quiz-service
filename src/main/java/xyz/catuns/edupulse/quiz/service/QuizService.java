package xyz.catuns.edupulse.quiz.service;

import java.util.UUID;
import xyz.catuns.edupulse.quiz.domain.dto.quiz.SubmitAnswerRequest;
import xyz.catuns.edupulse.quiz.domain.dto.quiz.SubmitAnswerResponse;

public interface QuizService {
    SubmitAnswerResponse submitAnswer(UUID studentId, SubmitAnswerRequest request);
}
