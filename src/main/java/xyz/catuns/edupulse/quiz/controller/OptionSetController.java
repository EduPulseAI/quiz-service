package xyz.catuns.edupulse.quiz.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.catuns.edupulse.quiz.domain.dto.option.OptionSetResponse;
import xyz.catuns.edupulse.quiz.domain.dto.option.WriteOptionSetRequest;
import xyz.catuns.edupulse.quiz.service.OptionSetService;
import xyz.catuns.edupulse.quiz.service.StudentService;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/quiz/admin/questions/{id}/versions/{version}/options")
@Tag(name = "Option Set API", description = "Answer options for a question version. Needs options:read or options:write.")
public class OptionSetController {

    private final OptionSetService optionSets;
    private final StudentService students;

    @PutMapping
    @PreAuthorize("hasAuthority('SCOPE_options:write')")
    @Operation(summary = "Write answer options", description = "Becomes the current option set. Earlier ones are kept.")
    public OptionSetResponse write(@PathVariable UUID id, @PathVariable @Positive int version,
                                   @Valid @RequestBody WriteOptionSetRequest request,
                                   @AuthenticationPrincipal Jwt token) {
        return OptionSetResponse.of(optionSets.write(id, version, request, students.currentStudentId(token)));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('SCOPE_options:read')")
    @Operation(summary = "Read the current answer options, with the correct one")
    public OptionSetResponse current(@PathVariable UUID id, @PathVariable @Positive int version) {
        return OptionSetResponse.of(optionSets.current(id, version));
    }
}
