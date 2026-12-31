package xyz.catuns.edupulse.quiz.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import xyz.catuns.edupulse.quiz.domain.entity.McqOptionSet;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface McqOptionSetRepository extends JpaRepository<McqOptionSet, Long> {

    /** The current option set of a question version. */
    Optional<McqOptionSet> findFirstByQuestionIdAndQuestionVersionOrderByIdDesc(UUID questionId, int questionVersion);

    record VersionRef(UUID questionId, int version) {
    }

    /** Every question version that can be asked as multiple choice. */
    @Query("SELECT DISTINCT o.questionId, o.questionVersion FROM McqOptionSet o")
    List<VersionRef> findVersionsWithOptions();

    /** The versions of these questions that have options. */
    @Query("SELECT DISTINCT o.questionId, o.questionVersion FROM McqOptionSet o WHERE o.questionId IN :questionIds")
    List<VersionRef> findVersionsWithOptions(Collection<UUID> questionIds);
}
