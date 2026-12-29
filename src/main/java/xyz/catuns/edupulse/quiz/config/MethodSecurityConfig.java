package xyz.catuns.edupulse.quiz.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

/** Turns on {@code @PreAuthorize}. The security chain itself comes from the jwt starter. */
@Configuration
@EnableMethodSecurity
class MethodSecurityConfig {
}
