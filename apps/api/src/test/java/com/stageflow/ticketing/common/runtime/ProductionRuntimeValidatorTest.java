package com.stageflow.ticketing.common.runtime;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.stageflow.ticketing.common.transport.SecureTransportProperties;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class ProductionRuntimeValidatorTest {

    private MockEnvironment environment;
    private SecureTransportProperties transportProperties;
    @BeforeEach
    void setUp() {
        environment = new MockEnvironment()
                .withProperty("spring.datasource.url", "jdbc:mysql://db.internal:3306/ticketing")
                .withProperty("spring.datasource.username", "ticketing_runtime")
                .withProperty("spring.datasource.password", "random-database-credential")
                .withProperty("ticketing.security.user-password", "")
                .withProperty("ticketing.security.operator-password", "")
                .withProperty("ticketing.security.user-password-hash", "")
                .withProperty("ticketing.security.operator-password-hash", "")
                .withProperty("ticketing.identity.issuer-uri", "https://issuer.stageflow.test")
                .withProperty("ticketing.identity.audience", "stageflow-ticketing-api")
                .withProperty("ticketing.identity.jwk-set-uri", "https://issuer.stageflow.test/jwks")
                .withProperty("ticketing.payment.provider-credential",
                        "random-payment-provider-credential")
                .withProperty("ticketing.payment.webhook-secret",
                        "random-webhook-secret-with-at-least-32-characters")
                .withProperty("ticketing.payment.previous-webhook-secret", "");

        transportProperties = new SecureTransportProperties();
        transportProperties.setEnforcementEnabled(true);
        transportProperties.setTrustedProxyCidrs(List.of("10.20.0.0/16"));
        transportProperties.setAllowedHosts(List.of("api.stageflow.test"));
    }

    @Test
    void acceptsCompleteExternallyInjectedConfiguration() {
        assertThatCode(this::validate).doesNotThrowAnyException();
    }

    @Test
    void failsClosedWhenRequiredSecretIsMissingWithoutDisclosingValues() {
        environment.setProperty("spring.datasource.password", "");

        assertThatThrownBy(this::validate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Invalid production configuration: spring.datasource.password")
                .hasMessageNotContaining("random-database-credential");
    }

    @Test
    void rejectsLocalDatabaseAndBasicHarnessCredential() {
        environment.setProperty("spring.datasource.url",
                "jdbc:mysql://localhost:3306/ticketing");
        assertThatThrownBy(this::validate)
                .hasMessage("Invalid production configuration: spring.datasource.url");

        environment.setProperty("spring.datasource.url",
                "jdbc:mysql://db.internal:3306/ticketing");
        environment.setProperty("ticketing.security.user-password", "plaintext-runtime-value");
        assertThatThrownBy(this::validate)
                .hasMessage("Invalid production configuration: ticketing.security.user-password")
                .hasMessageNotContaining("plaintext-runtime-value");
    }

    @Test
    void rejectsMissingTransportTrustConfigurationAndInvalidIdentityUri() {
        transportProperties.setTrustedProxyCidrs(List.of());
        assertThatThrownBy(this::validate)
                .hasMessage("Invalid production configuration: ticketing.transport.trusted-proxy-cidrs");

        transportProperties.setTrustedProxyCidrs(List.of("10.20.0.0/16"));
        environment.setProperty("ticketing.identity.jwk-set-uri", "http://issuer.stageflow.test/jwks");
        assertThatThrownBy(this::validate)
                .hasMessage("Invalid production configuration: ticketing.identity.jwk-set-uri")
                .hasMessageNotContaining("http://issuer.stageflow.test/jwks");
    }

    @Test
    void rejectsMalformedProxyRangeAndHostAtStartup() {
        transportProperties.setTrustedProxyCidrs(List.of("not-a-cidr"));
        assertThatThrownBy(this::validate)
                .hasMessage("Invalid production configuration: ticketing.transport.trusted-proxy-cidrs");

        transportProperties.setTrustedProxyCidrs(List.of("10.20.0.0/16"));
        transportProperties.setAllowedHosts(List.of("*.stageflow.test"));
        assertThatThrownBy(this::validate)
                .hasMessage("Invalid production configuration: ticketing.transport.allowed-hosts");
    }

    @Test
    void rejectsBasicHarnessProfileInProductionRuntime() {
        environment.setActiveProfiles("production", "identity-harness");

        assertThatThrownBy(this::validate)
                .hasMessage("Invalid production configuration: spring.profiles.active");
    }

    @Test
    void rejectsMissingOrDuplicatedPaymentSecretsWithoutDisclosingValues() {
        environment.setProperty("ticketing.payment.provider-credential", "");
        assertThatThrownBy(this::validate)
                .hasMessage(
                        "Invalid production configuration: ticketing.payment.provider-credential");

        environment.setProperty(
                "ticketing.payment.provider-credential",
                "random-payment-provider-credential");
        environment.setProperty(
                "ticketing.payment.previous-webhook-secret",
                "random-webhook-secret-with-at-least-32-characters");
        assertThatThrownBy(this::validate)
                .hasMessage(
                        "Invalid production configuration: ticketing.payment.previous-webhook-secret")
                .hasMessageNotContaining("random-webhook-secret-with-at-least-32-characters");
    }

    private void validate() {
        new ProductionRuntimeValidator(environment, transportProperties)
                .afterSingletonsInstantiated();
    }
}
