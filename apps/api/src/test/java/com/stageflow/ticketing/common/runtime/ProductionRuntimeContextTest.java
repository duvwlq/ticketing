package com.stageflow.ticketing.common.runtime;

import static org.assertj.core.api.Assertions.assertThat;

import com.stageflow.ticketing.common.transport.SecureTransportProperties;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

class ProductionRuntimeContextTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(ValidatorConfiguration.class)
            .withPropertyValues(
                    "spring.datasource.url=jdbc:mysql://db.internal:3306/ticketing",
                    "spring.datasource.username=ticketing_runtime",
                    "spring.datasource.password=random-database-credential",
                    "ticketing.security.user-password=",
                    "ticketing.security.operator-password=",
                    "ticketing.security.user-password-hash=",
                    "ticketing.security.operator-password-hash=",
                    "ticketing.identity.issuer-uri=https://issuer.stageflow.test",
                    "ticketing.identity.audience=stageflow-ticketing-api",
                    "ticketing.identity.jwk-set-uri=https://issuer.stageflow.test/jwks",
                    "ticketing.payment.provider-credential=random-payment-provider-credential",
                    "ticketing.payment.webhook-secret=random-webhook-secret-with-at-least-32-characters",
                    "ticketing.payment.previous-webhook-secret="
            );

    @Test
    void startsContextWhenProductionContractIsComplete() {
        contextRunner.run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void failsContextBeforeItCanServeTrafficWhenSecretIsBlank() {
        contextRunner
                .withPropertyValues("spring.datasource.password=")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .hasMessage(
                                    "Invalid production configuration: spring.datasource.password");
                });
    }

    @Configuration(proxyBeanMethods = false)
    static class ValidatorConfiguration {

        @Bean
        SecureTransportProperties secureTransportProperties() {
            SecureTransportProperties properties = new SecureTransportProperties();
            properties.setEnforcementEnabled(true);
            properties.setTrustedProxyCidrs(List.of("10.20.0.0/16"));
            properties.setAllowedHosts(List.of("api.stageflow.test"));
            return properties;
        }

        @Bean
        ProductionRuntimeValidator productionRuntimeValidator(
                Environment environment,
                SecureTransportProperties properties
        ) {
            return new ProductionRuntimeValidator(environment, properties);
        }
    }
}
