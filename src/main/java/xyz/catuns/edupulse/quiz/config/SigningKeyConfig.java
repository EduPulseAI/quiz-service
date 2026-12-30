package xyz.catuns.edupulse.quiz.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;
import xyz.catuns.spring.jwt.core.key.JwtKeys;
import xyz.catuns.spring.jwt.core.key.PemKeys;

import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;

/**
 * The key that signs this service's tokens for the question bank, which checks them with the public key at
 * {@code /.well-known/jwks.json}. Instances must share one key, so production needs {@code JWT_PRIVATE_KEY}.
 * Other profiles may use a key made at startup.
 */
@Slf4j
@Configuration(proxyBeanMethods = false)
class SigningKeyConfig {

    @Bean
    JwtKeys jwtKeys(@Value("${app.signing-key.private-key:}") String privateKey,
                    @Value("${app.signing-key.ephemeral:false}") boolean ephemeral) throws NoSuchAlgorithmException {
        if (StringUtils.hasText(privateKey)) {
            return JwtKeys.keyPair(PemKeys.keyPair(privateKey, null), null);
        }
        if (!ephemeral) {
            throw new IllegalStateException("Set JWT_PRIVATE_KEY to a PKCS#8 PEM RSA private key");
        }
        log.warn("No JWT_PRIVATE_KEY: signing with a key made at startup");
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return JwtKeys.keyPair(generator.generateKeyPair(), null);
    }
}
