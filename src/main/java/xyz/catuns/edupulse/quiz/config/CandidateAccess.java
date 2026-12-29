package xyz.catuns.edupulse.quiz.config;

import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Needs the {@code quiz:take} permission, which Auth0 roles grant. auth-service tokens have no permissions
 * and are let in until phase 4 removes that issuer.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@PreAuthorize("hasAuthority('SCOPE_quiz:take') or authentication.token.claims['iss'] == 'auth-service'")
public @interface CandidateAccess {
}
