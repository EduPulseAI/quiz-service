package xyz.catuns.edupulse.quiz.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import xyz.catuns.edupulse.quiz.domain.entity.QuestionResponse;

import java.util.Set;
import java.util.UUID;

public interface QuestionResponseRepository extends JpaRepository<QuestionResponse, Long> {

    @Query("SELECT r.questionId FROM QuestionResponse r WHERE r.sessionId = :sessionId")
    Set<UUID> findQuestionIdsBySessionId(@Param("sessionId") UUID sessionId);
}
