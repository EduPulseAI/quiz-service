package xyz.catuns.edupulse.quiz.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import xyz.catuns.spring.jwt.autoconfigure.properties.JwtSecurityProperties;
import xyz.catuns.spring.jwt.security.configurer.JwtSecurityConfigurer;

@Configuration
class SecurityConfig {

    /**
     * The starter's own chain backs off when Actuator is present, because Actuator registers its
     * default chain first. That one ignores jwt.security.public-paths and bearer tokens.
     */
    @Bean
    SecurityFilterChain apiSecurityFilterChain(HttpSecurity http, JwtSecurityProperties properties) {
        http.with(JwtSecurityConfigurer.jwt(), Customizer.withDefaults());
        http.authorizeHttpRequests(requests -> requests
                .requestMatchers(properties.publicPaths().toArray(String[]::new)).permitAll()
                .anyRequest().authenticated());
        return http.build();
    }
}
