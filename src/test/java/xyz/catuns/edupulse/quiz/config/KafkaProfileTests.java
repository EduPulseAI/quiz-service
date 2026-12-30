package xyz.catuns.edupulse.quiz.config;

import io.confluent.kafka.serializers.KafkaAvroSerializer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.ssl.SslAutoConfiguration;
import org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaAdmin;

import xyz.catuns.spring.base.autoconfigure.KafkaTopicsAutoConfiguration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/** The hosted brokers' settings, up to opening a client. Nothing is contacted. */
class KafkaProfileTests {

    private static final char[] PASSWORD = "changeit".toCharArray();

    private final ApplicationContextRunner contexts = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withConfiguration(AutoConfigurations.of(SslAutoConfiguration.class, KafkaAutoConfiguration.class,
                    KafkaTopicsAutoConfiguration.class))
            .withPropertyValues("BOOTSTRAP_SERVERS=localhost:1", "spring.kafka.admin.auto-create=false",
                    "SCHEMA_REGISTRY_URL=https://registry.test");

    /** As files, the way Aiven hands them out, and as text, the way Secret Manager holds them. */
    @Test
    void aivenUsesTheClientCertificate(@TempDir Path dir) throws Exception {
        writeCertificates(dir);
        var aiven = contexts.withPropertyValues("spring.profiles.active=prod,aiven",
                "SCHEMA_REGISTRY_USER=edupulse", "SCHEMA_REGISTRY_PASSWORD=secret");
        for (var context : new ApplicationContextRunner[]{
                aiven.withPropertyValues("KAFKA_SSL_DIR=" + dir),
                aiven.withPropertyValues("KAFKA_SSL_CERT=" + Files.readString(dir.resolve("service.cert")),
                        "KAFKA_SSL_KEY=" + Files.readString(dir.resolve("service.key")),
                        "KAFKA_SSL_CA=" + Files.readString(dir.resolve("ca.pem")))}) {
            context.run(started -> {
                assertThat(started).hasNotFailed();
                assertThat(started.getEnvironment().getProperty("app.bank-events.enabled")).isEqualTo("true");
                assertThat(started.getBean(KafkaAdmin.NewTopics.class)).extracting("newTopics")
                        .asInstanceOf(InstanceOfAssertFactories.collection(NewTopic.class))
                        .extracting(NewTopic::name, NewTopic::numPartitions, NewTopic::replicationFactor)
                        .containsExactlyInAnyOrder(tuple("quiz.answers", 3, (short) 1), tuple("session.events", 3, (short) 1));
                var producers = started.getBean(DefaultKafkaProducerFactory.class);
                var consumers = started.getBean(DefaultKafkaConsumerFactory.class);
                assertThat(config(producers.getConfigurationProperties()))
                        .containsEntry("security.protocol", "SSL")
                        .containsEntry("basic.auth.credentials.source", "USER_INFO")
                        .containsEntry("basic.auth.user.info", "edupulse:secret")
                        .containsEntry(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, KafkaAvroSerializer.class)
                        .containsKey("ssl.engine.factory.class");
                assertThat(config(consumers.getConfigurationProperties()))
                        .containsEntry("security.protocol", "SSL").containsKey("ssl.engine.factory.class");
                producers.createProducer().close(); // reads the certificates
            });
        }
    }

    @Test
    void confluentUsesApiKeys() {
        contexts.withPropertyValues("spring.profiles.active=prod,confluent", "KAFKA_API_KEY=key", "KAFKA_API_SECRET=secret",
                "SCHEMA_REGISTRY_API_KEY=registry", "SCHEMA_REGISTRY_API_SECRET=hidden").run(started -> {
            assertThat(started).hasNotFailed();
            assertThat(started.getEnvironment().getProperty("app.bank-events.enabled")).isEqualTo("false");
            var producers = started.getBean(DefaultKafkaProducerFactory.class);
            assertThat(config(producers.getConfigurationProperties()))
                    .containsEntry("security.protocol", "SASL_SSL")
                    .containsEntry("sasl.mechanism", "PLAIN")
                    .containsEntry("basic.auth.user.info", "registry:hidden");
            producers.createProducer().close(); // reads the login settings
        });
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> config(Map<?, ?> properties) {
        return (Map<String, Object>) properties;
    }

    private static void writeCertificates(Path dir) throws Exception {
        Path store = dir.resolve("store.p12");
        Process keytool = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "keytool").toString(),
                "-genkeypair", "-alias", "test", "-keyalg", "RSA", "-dname", "CN=edupulse", "-validity", "1",
                "-storetype", "PKCS12", "-keystore", store.toString(), "-storepass", new String(PASSWORD))
                .inheritIO().start();
        assertThat(keytool.waitFor()).isZero();
        KeyStore keys = KeyStore.getInstance(store.toFile(), PASSWORD);
        write(dir.resolve("service.cert"), "CERTIFICATE", keys.getCertificate("test").getEncoded());
        write(dir.resolve("ca.pem"), "CERTIFICATE", keys.getCertificate("test").getEncoded());
        write(dir.resolve("service.key"), "PRIVATE KEY", keys.getKey("test", PASSWORD).getEncoded());
    }

    private static void write(Path file, String type, byte[] content) throws IOException {
        Files.writeString(file, "-----BEGIN %s-----%n%s%n-----END %1$s-----%n".formatted(type,
                Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(content)));
    }
}
