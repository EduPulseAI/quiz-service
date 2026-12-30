package xyz.catuns.edupulse.quiz.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import xyz.catuns.edupulse.quiz.config.CandidateAccess;
import xyz.catuns.edupulse.quiz.domain.dto.prep.RatePrepQuestionRequest;
import xyz.catuns.edupulse.quiz.prep.PrepService;
import xyz.catuns.edupulse.quiz.service.StudentService;

@RequiredArgsConstructor
@RestController
@CandidateAccess
@RequestMapping("/api/quiz/prep")
@Tag(name = "Prep API")
public class PrepController {

    private final PrepService prepService;
    private final StudentService studentService;

    @PostMapping("/ratings")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Rate the prep question a session is on, from 1 (could not answer) to 5 (confident)")
    public void rate(@AuthenticationPrincipal Jwt token, @Valid @RequestBody RatePrepQuestionRequest request) {
        prepService.rate(studentService.currentStudentId(token), request);
    }
}
