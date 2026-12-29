package xyz.catuns.edupulse.quiz.domain.dto.option;

import xyz.catuns.edupulse.quiz.domain.entity.McqOptionSet;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** For editors only: it names the correct option. */
public record OptionSetResponse(
        UUID questionId,
        int questionVersion,
        List<McqOptionSet.Option> options,
        UUID correctOptionId,
        String explanation,
        McqOptionSet.Source source,
        UUID createdBy,
        Instant createdAt
) {
    public static OptionSetResponse of(McqOptionSet set) {
        return new OptionSetResponse(set.getQuestionId(), set.getQuestionVersion(), set.getOptions(),
                set.getCorrectOptionId(), set.getExplanation(), set.getSource(), set.getCreatedBy(), set.getCreatedAt());
    }
}
