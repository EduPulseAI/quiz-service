package xyz.catuns.edupulse.quiz.prep;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.service.registry.ImportHttpServices;

/** The IMS HTTP service group. Its address and timeouts are {@code spring.http.serviceclient.ims}. */
@Configuration(proxyBeanMethods = false)
@ImportHttpServices(group = "ims", types = ImsClient.class)
class ImsConfig {
}
