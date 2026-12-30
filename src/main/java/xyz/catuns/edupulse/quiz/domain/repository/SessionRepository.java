package xyz.catuns.edupulse.quiz.domain.repository;

import xyz.catuns.edupulse.common.messaging.events.session.SessionEventType;
import xyz.catuns.edupulse.quiz.domain.entity.SessionMode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import xyz.catuns.edupulse.quiz.domain.entity.Session;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SessionRepository extends JpaRepository<Session, UUID>, JpaSpecificationExecutor<Session> {

    /** Empty for another student's session, so callers cannot tell it exists. */
    Optional<Session> findByIdAndStudentId(UUID id, UUID studentId);

    /** The student's open session in a mode without topics. */
    Optional<Session> findFirstByStudentIdAndModeAndStatusNotOrderByUpdatedAtDesc(
            UUID studentId, SessionMode mode, SessionEventType status);

    @Query("SELECT s FROM Session s " +
            "WHERE s.studentId = :studentId " +
            "   AND s.topic.id = :topicId " +
            "   AND s.status != 'COMPLETED' " +
            "ORDER BY s.updatedAt DESC ")
    List<Session> findActiveByStudentIdAndTopicId(
            @Param("studentId") UUID studentId,
            @Param("topicId") UUID topicId);
}
