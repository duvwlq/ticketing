package com.stageflow.ticketing.common.security.jwt;

import com.stageflow.ticketing.common.security.TicketingPrincipal;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;

public final class TicketingJwtAuthenticationToken extends AbstractAuthenticationToken {

    private final TicketingPrincipal principal;
    private final Jwt jwt;

    public TicketingJwtAuthenticationToken(TicketingPrincipal principal, Jwt jwt) {
        super(principal.getAuthorities());
        this.principal = principal;
        this.jwt = jwt;
        setAuthenticated(true);
    }

    @Override
    public Object getCredentials() {
        return jwt.getTokenValue();
    }

    @Override
    public TicketingPrincipal getPrincipal() {
        return principal;
    }

    @Override
    public String getName() {
        return principal.getUsername();
    }
}
