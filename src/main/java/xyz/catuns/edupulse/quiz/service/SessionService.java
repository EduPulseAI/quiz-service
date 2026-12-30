package xyz.catuns.edupulse.quiz.service;

import org.springframework.security.oauth2.jwt.Jwt;
import xyz.catuns.edupulse.quiz.domain.dto.session.*;

import java.util.List;
import java.util.UUID;

public interface SessionService {

    /** @param token the student's, with which prep mode reads their prep list */
    StartSessionResponse startSession(UUID studentId, StartSessionRequest request, Jwt token);

    List<SessionResponse> getAllSessions(UUID studentId, SessionSearchCriteria criteria);

    SessionResponse getSession(UUID studentId, UUID sessionId);

    SendSessionEventResponse sendSessionEvent(UUID studentId, SendSessionEventRequest request);
}
