package xyz.catuns.edupulse.quiz.service.impl;

import xyz.catuns.edupulse.quiz.prep.PrepService;
import xyz.catuns.edupulse.quiz.domain.entity.SessionMode;
import org.springframework.security.oauth2.jwt.Jwt;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import xyz.catuns.edupulse.common.messaging.events.session.SessionEvent;
import xyz.catuns.edupulse.common.messaging.events.session.SessionEventType;
import xyz.catuns.edupulse.quiz.domain.dto.question.QuizQuestion;
import xyz.catuns.edupulse.quiz.domain.dto.session.*;
import xyz.catuns.edupulse.quiz.domain.entity.Session;
import xyz.catuns.edupulse.quiz.domain.mapper.SessionMapper;
import xyz.catuns.edupulse.quiz.domain.repository.SessionRepository;
import xyz.catuns.edupulse.quiz.domain.repository.TopicRepository;
import xyz.catuns.edupulse.quiz.domain.specification.SessionSpecification;
import xyz.catuns.edupulse.quiz.messaging.producer.QuizEventProducer;
import xyz.catuns.edupulse.quiz.service.QuestionService;
import xyz.catuns.edupulse.quiz.service.SessionService;
import xyz.catuns.spring.base.exception.controller.NotFoundException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class SessionServiceImpl implements SessionService {

    private final SessionMapper mapper;

    private final QuizEventProducer producer;

    private final SessionRepository repository;
    private final TopicRepository topicRepository;
    private final QuestionService questions;
    private final PrepService prep;

    @Override
    public StartSessionResponse startSession(UUID studentId, StartSessionRequest request, Jwt token) {
        boolean prepMode = request.mode() == SessionMode.PREP;
        List<Session> activeSessions = prepMode
                ? repository.findFirstByStudentIdAndModeAndStatusNotOrderByUpdatedAtDesc(
                        studentId, SessionMode.PREP, SessionEventType.COMPLETED).stream().toList()
                : repository.findActiveByStudentIdAndTopicId(studentId, request.topicId());
        Session session;
        QuizQuestion question;
        if (!activeSessions.isEmpty()) {
            log.debug("Found existing sessions");
            session = activeSessions.getFirst();
            question = questions.getCurrentQuestion(session);
            session.setStatus(SessionEventType.RESUMED);
            session = repository.save(session);
        } else {
            session = new Session();
            session.setStudentId(studentId);
            session.setMode(request.mode());
            if (!prepMode) {
                session.setTopic(topicRepository.findById(request.topicId())
                        .orElseThrow(() -> new NotFoundException("No skill tag with id %s"
                                .formatted(request.topicId()))));
            }
            session.setStartedAt(Instant.now());
            session.setStatus(SessionEventType.STARTED);
            question = prepMode
                    ? prep.askNext(session, token)
                            .orElseThrow(() -> new NotFoundException("There is nothing on your prep list right now"))
                    : questions.askNext(session, 0);
        }

        producer.publishSessionEvent(mapper.toSessionEvent(session));

        return new StartSessionResponse(session.getId(), session.getStartedAt().toEpochMilli(), question);
    }

    @Override
    public List<SessionResponse> getAllSessions(UUID studentId, SessionSearchCriteria criteria) {
        return repository.findAll(SessionSpecification.of(studentId, criteria)).stream()
                .map(session -> mapper.toResponse(session, null))
                .toList();
    }

    @Override
    public SessionResponse getSession(UUID studentId, UUID sessionId) {
        Session session = repository.findByIdAndStudentId(sessionId, studentId)
                .orElseThrow(() -> new NotFoundException("No session with id"));

        return mapper.toResponse(session, questions.getCurrentQuestion(session));
    }

    @Override
    public SendSessionEventResponse sendSessionEvent(UUID studentId, SendSessionEventRequest request) {
        Session session = repository.findByIdAndStudentId(request.sessionId(), studentId)
                .orElseThrow(() -> new NotFoundException("No session with id"));
        session.setStatus(request.eventType());
        // Other events are only published: saving them would restart the time spent on the current question
        if (request.eventType() == SessionEventType.COMPLETED && session.getEndedAt() == null) {
            session.setEndedAt(Instant.now());
            session = repository.save(session);
        }
        SessionEvent sessionEvent = mapper.toSessionEvent(session);
        producer.publishSessionEvent(sessionEvent);
        return mapper.toSessionEventResponse(sessionEvent);
    }
}
