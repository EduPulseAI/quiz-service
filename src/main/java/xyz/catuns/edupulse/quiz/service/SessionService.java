package xyz.catuns.edupulse.quiz.service;

import xyz.catuns.edupulse.quiz.domain.dto.session.*;

import java.util.List;
import java.util.UUID;

public interface SessionService {

    StartSessionResponse startSession(UUID studentId, StartSessionRequest request);

    List<SessionResponse> getAllSessions(UUID studentId, SessionSearchCriteria criteria);

    SessionResponse getSession(UUID studentId, UUID sessionId);

    SendSessionEventResponse sendSessionEvent(UUID studentId, SendSessionEventRequest request);
}
