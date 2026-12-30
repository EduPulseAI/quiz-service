package xyz.catuns.edupulse.quiz.domain.dto.session;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record StartSessionRequest(
        @NotNull UUID topicId
) {
}
