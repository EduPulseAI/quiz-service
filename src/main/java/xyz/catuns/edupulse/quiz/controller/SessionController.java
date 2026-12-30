package xyz.catuns.edupulse.quiz.controller;

import xyz.catuns.edupulse.quiz.config.CandidateAccess;
import xyz.catuns.edupulse.quiz.service.StudentService;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import xyz.catuns.edupulse.quiz.domain.dto.session.*;
import xyz.catuns.edupulse.quiz.service.SessionService;

import java.util.List;
import java.util.UUID;

@RequiredArgsConstructor
@RestController
@CandidateAccess
@RequestMapping("/api/quiz/sessions")
@Tag(name = "Session API")
public class SessionController {

    private final SessionService sessionService;
    private final StudentService studentService;

    @PostMapping(value = "/start")
    @Operation(
            summary = "Start Session",
            description = "Starts Session event")
    @ApiResponse(
            responseCode = "201",
            description = "HTTP Status CREATED")
    public ResponseEntity<StartSessionResponse> startSession(
            @AuthenticationPrincipal Jwt token,
            @Valid @RequestBody StartSessionRequest request
    ){
        StartSessionResponse response = sessionService.startSession(studentService.currentStudentId(token), request, token);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping(value = "")
    @Operation(
            summary = "Get All Sessions",
            description = "Search for Sessions based on criteria")
    @ApiResponse(
            responseCode = "200",
            description = "HTTP Status OK")
    public ResponseEntity<List<SessionResponse>> getAllSessions(
            @AuthenticationPrincipal Jwt token,
            @ModelAttribute SessionSearchCriteria criteria
    ){

        List<SessionResponse> response = sessionService.getAllSessions(studentService.currentStudentId(token), criteria);
        return ResponseEntity.status(HttpStatus.OK).body(response);
    }

    @GetMapping(value = "/{id}")
    @Operation(
            summary = "Get Session by session id",
            description = "REST API to get Session")
    @ApiResponse(
            responseCode = "200",
            description = "HTTP Status OK")
    public ResponseEntity<SessionResponse> getSession(
            @AuthenticationPrincipal Jwt token,
            @PathVariable("id") UUID sessionId
    ){

        SessionResponse response = sessionService.getSession(studentService.currentStudentId(token), sessionId);
        return ResponseEntity.status(HttpStatus.OK).body(response);
    }

    @PostMapping(value = "/event")
    @Operation(
            summary = "Send Session Event",
            description = "REST API Post to SendSessionEvent")
    @ApiResponse(
            responseCode = "202",
            description = "HTTP Status ACCEPTED")
    public ResponseEntity<SendSessionEventResponse> sendSessionEvent(
            @AuthenticationPrincipal Jwt token,
            @RequestBody SendSessionEventRequest request
    ) {
        SendSessionEventResponse response = sessionService.sendSessionEvent(studentService.currentStudentId(token), request);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
    }
}
