package xyz.catuns.edupulse.quiz.domain.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;
import org.springframework.beans.factory.annotation.Value;
import xyz.catuns.edupulse.common.messaging.events.EventEnvelope;
import xyz.catuns.edupulse.common.messaging.events.session.SessionEvent;
import xyz.catuns.edupulse.quiz.domain.dto.session.SendSessionEventResponse;
import xyz.catuns.edupulse.quiz.domain.dto.session.SessionResponse;
import xyz.catuns.edupulse.quiz.domain.dto.question.QuizQuestion;
import xyz.catuns.edupulse.quiz.domain.entity.Session;

import java.util.UUID;

import static org.mapstruct.InjectionStrategy.CONSTRUCTOR;
import static org.mapstruct.MappingConstants.ComponentModel.SPRING;
import static org.mapstruct.ReportingPolicy.IGNORE;

@Mapper(
        componentModel = SPRING,
        injectionStrategy = CONSTRUCTOR,
        unmappedTargetPolicy = IGNORE)
public abstract class SessionMapper {

    @Value("${spring.application.name}")
    private String applicationName;


    public SessionEvent toSessionEvent(Session session) {
        EventEnvelope eventEnvelope = buildEventEnvelope(session);
        return SessionEvent.newBuilder()
                .setEnvelope(eventEnvelope)
                .setEventType(session.getStatus())
                .build();
    }

    @Named("buildEventEnvelope")
    protected EventEnvelope buildEventEnvelope(Session session) {
        return EventEnvelope.newBuilder()
                .setId(UUID.randomUUID().toString())
                .setSource(applicationName)
                .setType("session." + session.getStatus().name().toLowerCase())
                .setTimestamp(session.getStartedAt())
                .setStudentId(session.getStudentId().toString())
                .setSessionId(session.getId().toString())
                .build();
    }

    @Mapping(target = "topicId", source = "session.topic.id")
    @Mapping(target = "id", source = "session.id")
    @Mapping(target = "currentQuestion", source = "question")
    public abstract SessionResponse toResponse(Session session, QuizQuestion question);

    @Mapping(target = "eventId", source = "envelope.id")
    public abstract SendSessionEventResponse toSessionEventResponse(SessionEvent sessionEvent);
}
