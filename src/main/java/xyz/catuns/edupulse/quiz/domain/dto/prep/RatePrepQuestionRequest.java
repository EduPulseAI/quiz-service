package xyz.catuns.edupulse.quiz.domain.dto.prep;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * @param questionId the question the student saw; refused when the session has moved on to another
 * @param rating     how well the student could answer: 1 (not at all) to 5 (confidently)
 */
public record RatePrepQuestionRequest(
        @NotNull UUID sessionId,
        @NotNull UUID questionId,
        @NotNull @Min(1) @Max(5) Integer rating
) {
}
