package xyz.catuns.edupulse.quiz.domain.dto.topic;

import xyz.catuns.edupulse.quiz.domain.entity.TagMode;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TopicResponse(
        UUID id,
        String skill,
        List<String> tagLabels,
        TagMode tagMode,
        Instant createdAt,
        Instant updatedAt
) {
}
