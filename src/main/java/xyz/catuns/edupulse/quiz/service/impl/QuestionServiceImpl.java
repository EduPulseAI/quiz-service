package xyz.catuns.edupulse.quiz.service.impl;

import xyz.catuns.edupulse.quiz.prep.PrepService;
import xyz.catuns.edupulse.quiz.domain.entity.SessionMode;
import org.springframework.security.oauth2.jwt.Jwt;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import xyz.catuns.edupulse.common.messaging.events.session.SessionEventType;
import xyz.catuns.edupulse.quiz.bank.QuestionBank;
import xyz.catuns.edupulse.quiz.domain.dto.question.QuizQuestion;
import xyz.catuns.edupulse.quiz.domain.entity.Session;
import xyz.catuns.edupulse.quiz.domain.repository.SessionRepository;
import xyz.catuns.edupulse.quiz.service.QuestionPool;
import xyz.catuns.edupulse.quiz.service.QuestionService;
import xyz.catuns.spring.base.exception.controller.ConflictException;
import xyz.catuns.spring.base.exception.controller.NotFoundException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class QuestionServiceImpl implements QuestionService {

    private static final int RECENT = 5;

    private final SessionRepository sessionRepository;
    private final StringRedisTemplate redis;
    private final QuestionPool pool;
    private final QuestionBank bank;
    private final PrepService prep;

    @Override
    public Optional<QuizQuestion> getNextQuestion(UUID studentId, UUID sessionId, int adjustment, Jwt token) {
        Session session = sessionRepository.findByIdAndStudentId(sessionId, studentId)
                .orElseThrow(() -> new NotFoundException("No session with id"));
        if (session.getStatus() == SessionEventType.COMPLETED) {
            throw new ConflictException("This session is completed. Start a new one.");
        }
        return session.getMode() == SessionMode.PREP
                ? prep.askNext(session, token)
                : Optional.of(askNext(session, adjustment));
    }

    @Override
    public QuizQuestion askNext(Session session, int adjustment) {
        String key = "recent_questions:" + session.getStudentId();
        List<UUID> recent = new ArrayList<>();
        if (session.getCurrentQuestionId() != null) {
            recent.add(session.getCurrentQuestionId());
        }
        List<String> stored = redis.opsForList().range(key, 0, -1);
        if (stored != null) {
            stored.stream().map(UUID::fromString).forEach(recent::add);
        }

        QuestionPool.Choice choice = pool.choose(session.getTopic(), session.getCurrentIntensity(), adjustment, recent);
        session.ask(choice);
        UUID sessionId = sessionRepository.save(session).getId();

        redis.opsForList().leftPush(key, choice.question().id().toString());
        redis.opsForList().trim(key, 0, RECENT - 1);
        redis.expire(key, Duration.ofHours(1));

        return QuizQuestion.of(choice.question(), choice.optionSet(), sessionId);
    }

    @Override
    public QuizQuestion getCurrentQuestion(Session session) {
        boolean open = session.getMode() == SessionMode.PREP;
        if (!open && session.getCurrentOptionSet() == null) {
            return null;
        }
        return bank.version(session.getCurrentQuestionId(), session.getCurrentQuestionVersion())
                .map(question -> open
                        ? QuizQuestion.open(question)
                        : QuizQuestion.of(question, session.getCurrentOptionSet(), session.getId()))
                .orElseThrow(() -> new NotFoundException("The question bank no longer has this question"));
    }
}
