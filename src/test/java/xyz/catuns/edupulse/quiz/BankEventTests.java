package xyz.catuns.edupulse.quiz;

import org.apache.avro.specific.SpecificRecord;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.TestPropertySource;
import xyz.catuns.edupulse.common.messaging.events.EventEnvelope;
import xyz.catuns.edupulse.common.messaging.events.session.SessionEvent;
import xyz.catuns.edupulse.common.messaging.events.session.SessionEventKey;
import xyz.catuns.edupulse.common.messaging.events.session.SessionEventType;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/** With a real broker: the bank's events (case E3), and that this service's own events can be sent. */
@EmbeddedKafka(partitions = 1, bootstrapServersProperty = "spring.kafka.bootstrap-servers", topics = {
        "edu.question.created.v1", "edu.question.version-created.v1", "edu.question.tags-changed.v1",
        "edu.question.retired.v1"})
@TestPropertySource(properties = {"app.bank-events.enabled=true",
        "base.kafka.defaults.create=true", "base.kafka.defaults.partitions=3", "base.kafka.defaults.replicas=1",
        "spring.kafka.properties[schema.registry.url]=mock://bank-event-tests"})
class BankEventTests extends ApiTest {

    @Autowired
    EmbeddedKafkaBroker broker;
    @Autowired
    KafkaAdmin admin;
    @Autowired
    KafkaTemplate<SpecificRecord, SpecificRecord> template;

    /** E3. The value is not Avro: it must not matter. */
    @ParameterizedTest
    @ValueSource(strings = {"created", "version-created", "tags-changed", "retired"})
    void eventsClearTheCachedPools(String event) throws Exception {
        question(3, "spring");
        start(auth0("github|1", "ada@example.com"));
        assertThat(redis.keys("quiz:pool:*")).hasSize(1);

        try (var producer = new KafkaProducer<>(Map.<String, Object>of("bootstrap.servers", broker.getBrokersAsString()),
                new StringSerializer(), new ByteArraySerializer())) {
            producer.send(new ProducerRecord<>("edu.question." + event + ".v1", UUID.randomUUID().toString(),
                    new byte[]{0, 1, 2})).get(10, TimeUnit.SECONDS);
        }
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(redis.keys("quiz:pool:*")).isEmpty());
    }

    @Test
    void createsItsOwnTopics() {
        assertThat(admin.describeTopics("quiz.answers", "session.events").values()).hasSize(2)
                .allSatisfy(topic -> assertThat(topic.partitions()).hasSize(3));
    }

    @Test
    void sendsItsOwnEventsAsAvro() throws Exception {
        String id = UUID.randomUUID().toString();
        SessionEvent event = SessionEvent.newBuilder().setEventType(SessionEventType.STARTED)
                .setEnvelope(EventEnvelope.newBuilder().setId(id).setSource("test").setType("session.started")
                        .setTimestamp(Instant.now()).setSessionId(id).setStudentId(id).build())
                .build();
        assertThat(template.send("session.events", SessionEventKey.newBuilder().setSessionId(id).build(), event)
                .get(10, TimeUnit.SECONDS).getRecordMetadata().hasOffset()).isTrue();
    }
}
