package xyz.catuns.edupulse.quiz.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import xyz.catuns.edupulse.quiz.domain.dto.option.QuestionSearchResponse;
import xyz.catuns.edupulse.quiz.domain.entity.TagMode;
import xyz.catuns.edupulse.quiz.service.OptionSetService;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/quiz/admin/questions")
@Tag(name = "Question Search API", description = "Finds bank questions to write options for. Needs options:write.")
public class QuestionSearchController {

    private final OptionSetService optionSets;

    /* The limits on q and tags keep the bank from refusing the search */
    @GetMapping
    @PreAuthorize("hasAuthority('SCOPE_options:write')")
    @Operation(summary = "Search the question bank",
            description = "By text, tags or both, best match first. Without text, newest first.")
    public QuestionSearchResponse search(
            @RequestParam(required = false) @Size(max = 200) String q,
            @RequestParam(defaultValue = "") @Size(max = 20) List<@Size(max = 100) String> tags,
            @RequestParam(defaultValue = "ALL") TagMode tagMode,
            @RequestParam(defaultValue = "0") @PositiveOrZero int page,
            @RequestParam(defaultValue = "20") @Positive @Max(100) int size) {
        return optionSets.search(q, tags, tagMode, page, size);
    }
}
