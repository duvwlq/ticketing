package com.stageflow.ticketing.common.runtime;

import com.stageflow.ticketing.common.transport.SecureTransportProperties;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.stereotype.Component;

@Component
@Profile("production")
public class ProductionRuntimeValidator implements SmartInitializingSingleton {

    private static final List<String> FORBIDDEN_VALUES = List.of(
            "change-me",
            "changeme",
            "password",
            "secret",
            "ticketing"
    );

    private final Environment environment;
    private final SecureTransportProperties transportProperties;

    public ProductionRuntimeValidator(
            Environment environment,
            SecureTransportProperties transportProperties
    ) {
        this.environment = environment;
        this.transportProperties = transportProperties;
    }

    @Override
    public void afterSingletonsInstantiated() {
        requireExclusiveIdentityProfile();
        requireProductionTransport();
        requireDatabaseConfiguration();
        requireIdentityProviderConfiguration();
        requirePaymentConfiguration();
        requireBasicDisabled();
    }

    private void requireExclusiveIdentityProfile() {
        List<String> activeProfiles = List.of(environment.getActiveProfiles());
        if (activeProfiles.contains("identity-harness")) {
            throw invalid("spring.profiles.active");
        }
    }

    private void requireProductionTransport() {
        if (!transportProperties.isEnforcementEnabled()) {
            throw invalid("ticketing.transport.enforcement-enabled");
        }
        requireNonEmptyList("ticketing.transport.trusted-proxy-cidrs",
                transportProperties.getTrustedProxyCidrs());
        requireNonEmptyList("ticketing.transport.allowed-hosts", transportProperties.getAllowedHosts());
        for (String cidr : transportProperties.getTrustedProxyCidrs()) {
            try {
                new IpAddressMatcher(cidr);
            } catch (IllegalArgumentException exception) {
                throw invalid("ticketing.transport.trusted-proxy-cidrs");
            }
        }
        if (transportProperties.getAllowedHosts().stream().anyMatch(this::invalidHost)) {
            throw invalid("ticketing.transport.allowed-hosts");
        }
    }

    private void requireDatabaseConfiguration() {
        String url = requireValue("spring.datasource.url");
        URI parsed;
        try {
            parsed = URI.create(url.replaceFirst("^jdbc:", ""));
        } catch (IllegalArgumentException exception) {
            throw invalid("spring.datasource.url");
        }
        if (!"mysql".equals(parsed.getScheme()) || parsed.getHost() == null
                || "localhost".equalsIgnoreCase(parsed.getHost())) {
            throw invalid("spring.datasource.url");
        }
        requireNonPlaceholder("spring.datasource.username");
        requireSecret("spring.datasource.password");
    }

    private void requireIdentityProviderConfiguration() {
        requireHttpsUri("ticketing.identity.issuer-uri");
        requireHttpsUri("ticketing.identity.jwk-set-uri");
        if (!"stageflow-ticketing-api".equals(requireValue("ticketing.identity.audience"))) {
            throw invalid("ticketing.identity.audience");
        }
    }

    private void requirePaymentConfiguration() {
        requireSecret("ticketing.payment.provider-credential");
        String current = requireValue("ticketing.payment.webhook-secret");
        if (current.length() < 32 || FORBIDDEN_VALUES.contains(current.toLowerCase())) {
            throw invalid("ticketing.payment.webhook-secret");
        }
        String previous = environment.getProperty(
                "ticketing.payment.previous-webhook-secret", "");
        if (!previous.isBlank() && (previous.length() < 32
                || FORBIDDEN_VALUES.contains(previous.toLowerCase())
                || MessageDigest.isEqual(
                        current.getBytes(StandardCharsets.UTF_8),
                        previous.getBytes(StandardCharsets.UTF_8)))) {
            throw invalid("ticketing.payment.previous-webhook-secret");
        }
    }

    private void requireBasicDisabled() {
        requireBlank("ticketing.security.user-password");
        requireBlank("ticketing.security.operator-password");
        requireBlank("ticketing.security.user-password-hash");
        requireBlank("ticketing.security.operator-password-hash");
        requireBlank("ticketing.security.user-previous-password-hash");
        requireBlank("ticketing.security.operator-previous-password-hash");
    }

    private void requireHttpsUri(String name) {
        String value = requireValue(name);
        URI uri;
        try {
            uri = URI.create(value);
        } catch (IllegalArgumentException exception) {
            throw invalid(name);
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())
                || uri.getHost() == null
                || uri.getUserInfo() != null
                || uri.getQuery() != null
                || uri.getFragment() != null) {
            throw invalid(name);
        }
    }

    private void requireNonEmptyList(String name, List<String> values) {
        if (values == null || values.isEmpty() || values.stream().anyMatch(String::isBlank)) {
            throw invalid(name);
        }
    }

    private boolean invalidHost(String value) {
        return value == null || !value.matches("(?i)^[a-z0-9](?:[a-z0-9.-]*[a-z0-9])?$")
                || value.contains("..") || value.contains("*");
    }

    private String requireValue(String name) {
        String value = environment.getProperty(name);
        if (value == null || value.isBlank() || value.contains("${")) {
            throw invalid(name);
        }
        return value;
    }

    private void requireSecret(String name) {
        String value = requireValue(name);
        if (value.length() < 12 || FORBIDDEN_VALUES.contains(value.toLowerCase())) {
            throw invalid(name);
        }
    }

    private void requireNonPlaceholder(String name) {
        String value = requireValue(name);
        if (FORBIDDEN_VALUES.contains(value.toLowerCase())) {
            throw invalid(name);
        }
    }

    private void requireBlank(String name) {
        String value = environment.getProperty(name, "");
        if (!value.isBlank()) {
            throw invalid(name);
        }
    }

    private IllegalStateException invalid(String propertyName) {
        return new IllegalStateException("Invalid production configuration: " + propertyName);
    }
}
