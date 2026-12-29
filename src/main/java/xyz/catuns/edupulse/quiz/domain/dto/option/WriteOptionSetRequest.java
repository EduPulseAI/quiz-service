package xyz.catuns.edupulse.quiz.domain.dto.option;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import xyz.catuns.edupulse.quiz.domain.entity.McqOptionSet.Source;

import java.util.List;
import java.util.Objects;

/** @param source MANUAL when a person wrote the options (the default), AI when a model did */
public record WriteOptionSetRequest(
        @NotNull @Size(min = 2, max = 6) List<@NotNull @Valid Option> options,
        @Size(max = 4000) String explanation,
        Source source
) {
    public record Option(@NotBlank @Size(max = 1000) String text, Boolean correct) {

        public Option {
            correct = correct != null && correct;
        }
    }

    public WriteOptionSetRequest {
        source = source == null ? Source.MANUAL : source;
    }

    @AssertTrue(message = "Mark exactly one option as correct")
    boolean isOneCorrect() {
        return options == null || options.stream().filter(Objects::nonNull).filter(Option::correct).count() == 1;
    }

    @AssertTrue(message = "Options must differ")
    boolean isDistinct() {
        if (options == null) {
            return true;
        }
        List<String> texts = options.stream().filter(Objects::nonNull).map(Option::text)
                .filter(Objects::nonNull).map(String::strip).toList();
        return texts.stream().distinct().count() == texts.size();
    }
}
