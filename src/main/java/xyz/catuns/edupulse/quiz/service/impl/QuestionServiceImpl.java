package xyz.catuns.edupulse.quiz.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import xyz.catuns.edupulse.quiz.domain.dto.question.QuestionResponse;
import xyz.catuns.edupulse.quiz.domain.entity.DifficultyLevel;
import xyz.catuns.edupulse.quiz.domain.entity.Question;
import xyz.catuns.edupulse.quiz.domain.entity.Session;
import xyz.catuns.edupulse.quiz.domain.entity.Topic;
import xyz.catuns.edupulse.quiz.domain.mapper.QuestionMapper;
import xyz.catuns.edupulse.quiz.domain.repository.QuestionRepository;
import xyz.catuns.edupulse.quiz.domain.repository.SessionRepository;
import xyz.catuns.edupulse.quiz.service.QuestionService;
import xyz.catuns.spring.base.exception.controller.NotFoundException;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class QuestionServiceImpl implements QuestionService {

    private final QuestionRepository questionRepository;
    private final SessionRepository sessionRepository;
    private final RedisTemplate<String, String> redis;
    private final QuestionMapper questionMapper;

    @Override
    public QuestionResponse getNextQuestion(UUID studentId, UUID sessionId, DifficultyLevel difficulty) {
        Session session = sessionRepository.findByIdAndStudentId(sessionId, studentId)
                .orElseThrow(() -> new NotFoundException(("No session with id")));

        // Get recent question ids from redis
        String key = "recent_questions:" + session.getStudentId();

        List<String> recentStrIds = redis.opsForList()
                .range(key, 0, -1);

        Question lastQuestion = session.getCurrentQuestion();
        List<UUID> recentIds;
        if (recentStrIds == null || recentStrIds.isEmpty()) {
            recentIds = List.of(lastQuestion.getId());
        } else {
            recentIds = recentStrIds.stream()
                    .map(UUID::fromString)
                    .toList();
        }

        Question nextQuestion = findNextQuestion(
                lastQuestion.getTopic(),
                lastQuestion.getDifficultyLevel(),
                recentIds);

        // update session
        session.setCurrentQuestion(nextQuestion);
        session.setCurrentDifficulty(nextQuestion.getDifficultyLevel());
        sessionRepository.save(session);

        // Add to recent list
        redis.opsForList().leftPush(key, nextQuestion.getId().toString());
        redis.opsForList().trim(key, 0, 4);  // Keep last 5
        redis.expire(key, Duration.ofHours(1));

        return questionMapper.toResponse(nextQuestion);
    }

    private Question findNextQuestion(Topic topic, DifficultyLevel difficultyLevel, List<UUID> recentIds) {
        return questionRepository
                .findNextQuestion(
                        topic.getId(),
                        difficultyLevel.ordinal(),
                        recentIds)
                .orElseThrow(() -> new NotFoundException(
                        "No next question for skill %s and difficulty %s "
                                .formatted(
                                        topic.getSkill(),
                                        difficultyLevel.getDescription())));
    }
}
