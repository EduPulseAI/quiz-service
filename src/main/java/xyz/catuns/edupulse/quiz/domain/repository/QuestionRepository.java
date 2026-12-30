package xyz.catuns.edupulse.quiz.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import xyz.catuns.edupulse.quiz.domain.entity.Question;

import java.util.UUID;

/** Questions from before the bank. Only the paused generator uses them, and phase 4 drops the table. */
public interface QuestionRepository extends JpaRepository<Question, UUID> {
}
