package xyz.catuns.edupulse.quiz.controller;

import xyz.catuns.edupulse.quiz.config.CandidateAccess;
import xyz.catuns.edupulse.quiz.service.StudentService;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import xyz.catuns.edupulse.quiz.domain.dto.question.GenerateQuestionsRequest;
import xyz.catuns.edupulse.quiz.domain.dto.question.GenerateQuestionsResponse;
import xyz.catuns.edupulse.quiz.domain.dto.question.QuizQuestion;
import xyz.catuns.edupulse.quiz.service.QuestionGenerationService;
import xyz.catuns.edupulse.quiz.service.QuestionService;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

@RequiredArgsConstructor
@RestController
@CandidateAccess
@RequestMapping("/api/quiz/questions")
@Tag(name = "Question API")
public class QuestionController {

    private final QuestionGenerationService questionGenerationService;
    private final QuestionService questionService;
    private final StudentService studentService;

    
    @PostMapping(value = "/generate")
    @Operation(
            summary = "Generate Questions",
            description = "REST API Generates Questions")
    @ApiResponse(
            responseCode = "201",
            description = "HTTP Status CREATED")
    public ResponseEntity<CompletableFuture<GenerateQuestionsResponse>> generateQuestions(
            @RequestBody GenerateQuestionsRequest request
    ){
        questionGenerationService.requireEnabled();
        CompletableFuture<GenerateQuestionsResponse> response = questionGenerationService.generateQuestions(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping(value = "/next")
    @Operation(
            summary = "Get Next Question",
            description = "In a prep session, 204 when every question on the list has been rated")
    @ApiResponse(
            responseCode = "200",
            description = "HTTP Status OK")
    public ResponseEntity<QuizQuestion> getNextQuestion(
            @AuthenticationPrincipal Jwt token,
            @RequestParam("sessionId") UUID sessionId,
            @Parameter(description = "How much harder (up to 2) or easier (down to -2) than the current question")
            @RequestParam(name = "adjustment", defaultValue = "0") @Min(-2) @Max(2) int adjustment
    ) {
        return questionService.getNextQuestion(studentService.currentStudentId(token), sessionId, adjustment, token)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

}
