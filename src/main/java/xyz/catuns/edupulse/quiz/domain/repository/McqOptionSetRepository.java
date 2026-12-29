package xyz.catuns.edupulse.quiz.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import xyz.catuns.edupulse.quiz.domain.entity.McqOptionSet;

import java.util.Optional;
import java.util.UUID;

public interface McqOptionSetRepository extends JpaRepository<McqOptionSet, Long> {

    /** The current option set of a question version. */
    Optional<McqOptionSet> findFirstByQuestionIdAndQuestionVersionOrderByIdDesc(UUID questionId, int questionVersion);
}
