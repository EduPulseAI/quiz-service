package xyz.catuns.edupulse.quiz.domain.dto.session;

import xyz.catuns.edupulse.common.messaging.events.session.SessionEventType;

import java.util.List;

public record SessionSearchCriteria(
        List<SessionEventType> hasStatus,
        List<SessionEventType> ignoreStatus
) {
}
