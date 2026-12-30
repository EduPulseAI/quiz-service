package xyz.catuns.edupulse.quiz.domain.dto.topic;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import xyz.catuns.edupulse.quiz.domain.entity.TagMode;

import java.util.List;

/**
 * @param tagLabels question bank tags; the skill itself when left out. The bank takes at most 20, separated by commas.
 * @param tagMode   whether questions need any (the default) or all of the tags
 */
public record CreateTopicRequest(
        @NotBlank @Size(max = 255) String skill,
        @NotEmpty @Size(max = 20) List<@NotBlank @Pattern(regexp = "[^,]*", message = "must not contain a comma") String> tagLabels,
        TagMode tagMode
) {
    public CreateTopicRequest {
        tagLabels = tagLabels == null && skill != null ? List.of(skill) : tagLabels;
        tagMode = tagMode == null ? TagMode.ANY : tagMode;
    }
}
