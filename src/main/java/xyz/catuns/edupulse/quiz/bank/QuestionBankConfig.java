package xyz.catuns.edupulse.quiz.bank;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.service.registry.ImportHttpServices;

/**
 * The question-bank HTTP service group. Its address and timeouts are {@code spring.http.serviceclient.question-bank},
 * and its token comes from {@code jwt.client.registrations.question-bank}.
 */
@Configuration(proxyBeanMethods = false)
@ImportHttpServices(group = "question-bank", types = QuestionBankClient.class)
class QuestionBankConfig {
}
