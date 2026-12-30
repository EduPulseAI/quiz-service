package xyz.catuns.edupulse.quiz.messaging.consumer;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import xyz.catuns.edupulse.quiz.service.QuestionPool;

import java.util.List;

/**
 * Clears the cached question pools when the question bank changes, so new and retagged questions are asked at once.
 * An event only means "read the bank again": its value, Avro from the bank's own schemas, is never decoded, and
 * repeats or a lost order do no harm.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class BankEventListener {

    static final String CREATED = "edu.question.created.v1";
    static final String VERSION_CREATED = "edu.question.version-created.v1";
    static final String TAGS_CHANGED = "edu.question.tags-changed.v1";
    static final String RETIRED = "edu.question.retired.v1";

    private final QuestionPool pool;

    /** In batches, so an import of many questions clears the pools a few times and not once per question. */
    @KafkaListener(id = "bank-events", idIsGroup = false, groupId = "${app.bank-events.group-id}",
            autoStartup = "${app.bank-events.enabled}", batch = "true",
            topics = {CREATED, VERSION_CREATED, TAGS_CHANGED, RETIRED},
            properties = {
                    "key.deserializer=org.apache.kafka.common.serialization.StringDeserializer",
                    "value.deserializer=org.apache.kafka.common.serialization.ByteArrayDeserializer",
                    "auto.offset.reset=earliest",
                    // finds topics the bank creates later within 30 seconds, not 5 minutes
                    "metadata.max.age.ms=30000"})
    void onEvents(List<ConsumerRecord<String, byte[]>> events) {
        pool.clear();
        log.debug("{} question bank events cleared the question pools", events.size());
    }
}
