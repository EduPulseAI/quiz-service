package xyz.catuns.edupulse.quiz.service;

import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

public interface StudentService {

    /** The student the token belongs to, created on their first request. */
    UUID currentStudentId(Jwt token);
}
