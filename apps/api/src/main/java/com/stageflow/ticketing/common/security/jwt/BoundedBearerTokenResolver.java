package com.stageflow.ticketing.common.security.jwt;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;

public final class BoundedBearerTokenResolver implements BearerTokenResolver {

    private static final OAuth2Error INVALID_TOKEN = new OAuth2Error("invalid_token");

    private final DefaultBearerTokenResolver delegate = new DefaultBearerTokenResolver();
    private final int maximumLength;

    public BoundedBearerTokenResolver(int maximumLength) {
        this.maximumLength = maximumLength;
    }

    @Override
    public String resolve(HttpServletRequest request) {
        String token = delegate.resolve(request);
        if (token != null && token.length() > maximumLength) {
            throw new OAuth2AuthenticationException(INVALID_TOKEN);
        }
        return token;
    }
}
