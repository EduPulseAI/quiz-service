package xyz.catuns.edupulse.quiz.domain.dto.session;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import xyz.catuns.edupulse.quiz.domain.entity.SessionMode;

import java.util.UUID;

/**
 * @param topicId needed for MCQ, not used for PREP
 * @param mode    MCQ when left out
 */
public record StartSessionRequest(
        UUID topicId,
        SessionMode mode
) {
    public StartSessionRequest {
        mode = mode == null ? SessionMode.MCQ : mode;
    }

    @Schema(hidden = true)
    @AssertTrue(message = "topicId is required")
    boolean isTopicIdPresent() {
        return mode == SessionMode.PREP || topicId != null;
    }
}
