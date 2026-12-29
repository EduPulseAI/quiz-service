package xyz.catuns.edupulse.quiz.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.google.genai.GoogleGenAiChatModel;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import xyz.catuns.edupulse.quiz.advisor.TokenUsageAuditAdvisor;

/**
 * Gemini client for question generation. Generation is paused, so spring.ai.model.chat is "none"
 * by default: the Google client needs credentials as soon as it is created.
 */
@Configuration
@ConditionalOnProperty(name = "spring.ai.model.chat", havingValue = "google-genai")
public class GeminiConfig {

    @Bean
    public ChatClient chatClient(GoogleGenAiChatModel chatModel) {
        return ChatClient.builder(chatModel)
                .defaultAdvisors(new TokenUsageAuditAdvisor(), SimpleLoggerAdvisor.builder().build())
                .build();
    }
}
