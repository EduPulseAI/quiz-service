package xyz.catuns.edupulse.quiz.domain.specification;

import jakarta.persistence.criteria.Path;
import org.springframework.data.jpa.domain.Specification;
import xyz.catuns.edupulse.common.messaging.events.session.SessionEventType;
import xyz.catuns.edupulse.quiz.domain.dto.session.SessionSearchCriteria;
import xyz.catuns.edupulse.quiz.domain.entity.DifficultyLevel;
import xyz.catuns.edupulse.quiz.domain.entity.Session;

import java.util.List;
import java.util.UUID;

public final class SessionSpecification {

    private SessionSpecification() {}

    public static Specification<Session> of(UUID studentId, SessionSearchCriteria criteria) {
        Specification<Session> spec = hasStudentId(studentId);

        // difficulty between min and max (always present in your record)
//        spec = spec.and(hasDifficultyBetween(criteria.minDifficultyLevel(), criteria.maxDifficultyLevel()));

        // include by status list (IN)
        if (criteria.hasStatus() != null && !criteria.hasStatus().isEmpty()) {
            spec = spec.and(hasAnyStatusIn(criteria.hasStatus()));
        }

        // exclude by status list (NOT IN)
        if (criteria.ignoreStatus() != null && !criteria.ignoreStatus().isEmpty()) {
            spec = spec.and(doesNotHaveAnyStatusIn(criteria.ignoreStatus()));
        }

        return spec;
    }

    private static Specification<Session> hasDifficultyBetween(DifficultyLevel min, DifficultyLevel max) {
        return (root, query, cb) -> {
            Path<DifficultyLevel> levelPath = root.get("currentDifficulty");
            return cb.between(levelPath, min, max);
        };
    }


    private static Specification<Session> hasStudentId(UUID studentId) {
        return (root, query, cb) -> cb.equal(root.get("studentId"), studentId);
    }

    private static Specification<Session> hasAnyStatusIn(List<SessionEventType> statuses) {
        return (root, query, cb) -> root.get("status").in(statuses);
    }

    private static Specification<Session> doesNotHaveAnyStatusIn(List<SessionEventType> statuses) {
        return (root, query, cb) -> cb.not(root.get("status").in(statuses));
    }
}

