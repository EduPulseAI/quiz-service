package xyz.catuns.edupulse.quiz.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.catuns.edupulse.quiz.domain.repository.StudentRepository;
import xyz.catuns.edupulse.quiz.service.StudentService;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class StudentServiceImpl implements StudentService {

    private final StudentRepository repository;

    @Override
    @Transactional
    public UUID currentStudentId(Jwt token) {
        // Not getIssuer(), which needs a URL: auth-service's issuer is a plain name
        String issuer = token.getClaimAsString("iss");
        String subject = token.getSubject();
        return repository.findIdByIdentity(issuer, subject).orElseGet(() -> {
            repository.createIfMissing(issuer, subject, token.getClaimAsString("email"), token.getClaimAsString("name"));
            return repository.findIdByIdentity(issuer, subject).orElseThrow();
        });
    }
}
