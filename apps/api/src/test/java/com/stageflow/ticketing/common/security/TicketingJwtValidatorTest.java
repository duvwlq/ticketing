package com.stageflow.ticketing.common.security;

import com.stageflow.ticketing.common.security.jwt.IdentityProviderProperties;
import com.stageflow.ticketing.common.security.jwt.TicketingJwtValidator;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

class TicketingJwtValidatorTest {

    private static final Instant NOW = Instant.parse("2026-07-24T00:00:00Z");
    private TicketingJwtValidator validator;

    @BeforeEach
    void setUp() {
        IdentityProviderProperties properties = new IdentityProviderProperties();
        properties.setIssuerUri("https://issuer.stageflow.test");
        validator = new TicketingJwtValidator(
                properties,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void acceptsExactExpirationAndClockSkewBoundaries() {
        assertThat(validator.validate(jwt(
                NOW.minusSeconds(60),
                NOW,
                null
        )).hasErrors()).isFalse();
        assertThat(validator.validate(jwt(
                NOW.minusSeconds(60),
                NOW.minusSeconds(30),
                NOW.plusSeconds(30)
        )).hasErrors()).isFalse();
    }

    @Test
    void appliesMaximumAgeIncludingSkewAsAnExactBoundary() {
        assertThat(validator.validate(jwt(
                NOW.minusSeconds(15 * 60 + 30),
                NOW.plusSeconds(30),
                null
        )).hasErrors()).isFalse();
        assertThat(validator.validate(jwt(
                NOW.minusSeconds(15 * 60 + 31),
                NOW.plusSeconds(30),
                null
        )).hasErrors()).isTrue();
    }

    private Jwt jwt(Instant issuedAt, Instant expiresAt, Instant notBefore) {
        Jwt.Builder builder = Jwt.withTokenValue("runtime-only")
                .header("alg", "RS256")
                .header("kid", "boundary-key")
                .issuer("https://issuer.stageflow.test")
                .audience(List.of("stageflow-ticketing-api"))
                .subject("stageflow-user-11")
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .claim("https://stageflow.dev/roles", List.of("ticketing:user"));
        if (notBefore != null) {
            builder.notBefore(notBefore);
        }
        return builder.build();
    }
}
