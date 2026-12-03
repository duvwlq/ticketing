package com.stageflow.ticketing.common.security.jwt;

import com.stageflow.ticketing.common.security.TicketingPrincipal;
import com.stageflow.ticketing.common.security.identity.ExternalIdentityKey;
import com.stageflow.ticketing.common.security.identity.IdentityActorResolver;
import com.stageflow.ticketing.common.security.identity.PrincipalType;
import com.stageflow.ticketing.common.security.identity.ResolvedIdentityActor;
import java.util.Collection;
import java.util.List;
import java.time.Instant;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.authentication.AbstractAuthenticationToken;

public final class JwtPrincipalConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private static final OAuth2Error INVALID_TOKEN = new OAuth2Error("invalid_token");

    private final IdentityProviderProperties properties;
    private final IdentityActorResolver actorResolver;

    public JwtPrincipalConverter(
            IdentityProviderProperties properties,
            IdentityActorResolver actorResolver
    ) {
        this.properties = properties;
        this.actorResolver = actorResolver;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        String role = singleRole(jwt.getClaims().get(properties.getRolesClaim()));
        PrincipalType expectedType = switch (role) {
            case "ticketing:user" -> PrincipalType.USER;
            case "ticketing:operator" -> PrincipalType.OPERATOR;
            default -> throw invalidToken();
        };
        ResolvedIdentityActor actor = actorResolver.resolve(
                new ExternalIdentityKey(jwt.getIssuer().toString(), jwt.getSubject()),
                expectedType
        ).orElseThrow(this::invalidToken);
        TicketingPrincipal principal = new TicketingPrincipal(
                actor.userId(),
                actor.key().subject(),
                "",
                List.of(new SimpleGrantedAuthority("ROLE_" + expectedType.name())),
                authenticationTime(jwt)
        );
        return new TicketingJwtAuthenticationToken(principal, jwt);
    }

    private Instant authenticationTime(Jwt jwt) {
        Object value = jwt.getClaims().get("auth_time");
        if (value instanceof Instant instant) {
            return instant;
        }
        if (value instanceof Number seconds) {
            return Instant.ofEpochSecond(seconds.longValue());
        }
        return null;
    }

    private String singleRole(Object value) {
        if (!(value instanceof Collection<?> roles) || roles.size() != 1) {
            throw invalidToken();
        }
        Object role = roles.iterator().next();
        if (!(role instanceof String roleValue)) {
            throw invalidToken();
        }
        return roleValue;
    }

    private OAuth2AuthenticationException invalidToken() {
        return new OAuth2AuthenticationException(INVALID_TOKEN);
    }
}
