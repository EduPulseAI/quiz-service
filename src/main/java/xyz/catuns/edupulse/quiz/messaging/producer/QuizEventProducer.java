package xyz.catuns.edupulse.quiz.messaging.producer;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.avro.specific.SpecificRecord;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import xyz.catuns.edupulse.common.messaging.events.quiz.QuizAnswer;
import xyz.catuns.edupulse.common.messaging.events.quiz.QuizAnswerKey;
import xyz.catuns.edupulse.common.messaging.events.session.SessionEvent;
import xyz.catuns.edupulse.common.messaging.events.session.SessionEventKey;
import xyz.catuns.spring.base.autoconfigure.properties.KafkaTopicProperties;

@Slf4j
@Component
@RequiredArgsConstructor
public class QuizEventProducer {

    private final KafkaTemplate<SpecificRecord, SpecificRecord> template;

    private final KafkaTopicProperties topics;

    public void publishSessionEvent(SessionEvent event) {
        SessionEventKey key = SessionEventKey.newBuilder()
                .setSessionId(event.getEnvelope().getSessionId())
                .build();
        template.send(topics.topic("session"), key, event);
    }

    public void publishQuizAnswerEvent(QuizAnswer quizAnswer) {
        QuizAnswerKey key = QuizAnswerKey.newBuilder()
                .setQuestionId(quizAnswer.getQuestionId())
                .setStudentId(quizAnswer.getEnvelope().getStudentId())
                .build();
        template.send(topics.topic("answer"), key, quizAnswer);
    }
}
