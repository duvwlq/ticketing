package com.stageflow.ticketing.common.security.jwt;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;

public final class TicketingJwtValidator implements OAuth2TokenValidator<Jwt> {

    private static final OAuth2Error INVALID_TOKEN = new OAuth2Error("invalid_token");
    private static final int MAX_SUBJECT_LENGTH = 200;

    private final IdentityProviderProperties properties;
    private final Clock clock;
    private final OAuth2TokenValidator<Jwt> delegate;

    public TicketingJwtValidator(IdentityProviderProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
        JwtTimestampValidator timestampValidator = new JwtTimestampValidator(properties.getClockSkew());
        timestampValidator.setClock(clock);
        this.delegate = new DelegatingOAuth2TokenValidator<>(
                timestampValidator,
                new JwtIssuerValidator(properties.getIssuerUri()),
                this::validateContract
        );
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        return delegate.validate(jwt);
    }

    private OAuth2TokenValidatorResult validateContract(Jwt jwt) {
        String subject = jwt.getSubject();
        Instant issuedAt = jwt.getIssuedAt();
        Instant expiresAt = jwt.getExpiresAt();
        Object roles = jwt.getClaims().get(properties.getRolesClaim());
        Object keyId = jwt.getHeaders().get("kid");
        List<String> audience = jwt.getAudience();
        if (!(keyId instanceof String kid) || kid.isBlank()
                || subject == null || subject.isBlank() || subject.length() > MAX_SUBJECT_LENGTH
                || issuedAt == null || expiresAt == null
                || !expiresAt.isAfter(issuedAt)
                || audience == null || !audience.contains(properties.getAudience())
                || !validRoles(roles)
                || tooOld(issuedAt)
                || tooFarInFuture(issuedAt)) {
            return OAuth2TokenValidatorResult.failure(INVALID_TOKEN);
        }
        return OAuth2TokenValidatorResult.success();
    }

    private boolean validRoles(Object value) {
        if (!(value instanceof Collection<?> roles) || roles.size() != 1) {
            return false;
        }
        Object role = roles.iterator().next();
        return "ticketing:user".equals(role) || "ticketing:operator".equals(role);
    }

    private boolean tooOld(Instant issuedAt) {
        Duration age = Duration.between(issuedAt, clock.instant());
        return age.compareTo(properties.getMaxTokenAge().plus(properties.getClockSkew())) > 0;
    }

    private boolean tooFarInFuture(Instant issuedAt) {
        return issuedAt.isAfter(clock.instant().plus(properties.getClockSkew()));
    }
}
