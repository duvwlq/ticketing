package com.stageflow.ticketing.common.security.jwt;

import com.stageflow.ticketing.common.security.RestAccessDeniedHandler;
import com.stageflow.ticketing.common.security.RestAuthenticationEntryPoint;
import com.stageflow.ticketing.common.security.SecurityConfig;
import com.stageflow.ticketing.common.security.identity.IdentityActorResolver;
import com.stageflow.ticketing.common.ratelimit.RateLimitFilter;
import com.stageflow.ticketing.common.transport.SecureTransportFilter;
import com.stageflow.ticketing.common.observability.ObservedResourceRetriever;
import io.micrometer.observation.ObservationRegistry;
import java.time.Clock;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.concurrent.TimeUnit;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.source.DefaultJWKSetCache;
import com.nimbusds.jose.jwk.source.RemoteJWKSet;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@Profile("production | jwt-harness")
@EnableConfigurationProperties(IdentityProviderProperties.class)
public class JwtResourceServerSecurityConfig {

    @Bean
    SecurityFilterChain jwtSecurityFilterChain(
            HttpSecurity http,
            Environment environment,
            SecureTransportFilter secureTransportFilter,
            RateLimitFilter rateLimitFilter,
            RestAuthenticationEntryPoint authenticationEntryPoint,
            RestAccessDeniedHandler accessDeniedHandler,
            JwtDecoder jwtDecoder,
            JwtPrincipalConverter principalConverter
    ) throws Exception {
        return SecurityConfig.configureRoutePolicy(
                        http, environment, secureTransportFilter, rateLimitFilter,
                        authenticationEntryPoint, accessDeniedHandler)
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler)
                        .bearerTokenResolver(new BoundedBearerTokenResolver(8192))
                        .jwt(jwt -> jwt
                                .decoder(jwtDecoder)
                                .jwtAuthenticationConverter(principalConverter)))
                .build();
    }

    @Bean
    JwtDecoder jwtDecoder(
            IdentityProviderProperties properties,
            Clock clock,
            ObservationRegistry observationRegistry
    ) throws MalformedURLException {
        ObservedResourceRetriever retriever = new ObservedResourceRetriever(
                Math.toIntExact(properties.getJwksConnectTimeout().toMillis()),
                Math.toIntExact(properties.getJwksReadTimeout().toMillis()),
                properties.getJwksMaxResponseBytes(),
                observationRegistry
        );
        DefaultJWKSetCache cache = new DefaultJWKSetCache(
                properties.getJwksCacheLifetime().toMillis(),
                properties.getJwksRefreshTime().toMillis(),
                TimeUnit.MILLISECONDS
        );
        RemoteJWKSet<SecurityContext> jwkSource = new RemoteJWKSet<>(
                new URL(properties.getJwkSetUri()),
                retriever,
                cache
        );
        DefaultJWTProcessor<SecurityContext> processor = new DefaultJWTProcessor<>();
        processor.setJWSKeySelector(new JWSVerificationKeySelector<>(JWSAlgorithm.RS256, jwkSource));
        NimbusJwtDecoder decoder = new NimbusJwtDecoder(processor);
        decoder.setJwtValidator(new TicketingJwtValidator(properties, clock));
        return token -> {
            try {
                return decoder.decode(token);
            } catch (BadJwtException exception) {
                throw exception;
            } catch (JwtException exception) {
                throw new BadJwtException("JWT validation failed", exception);
            }
        };
    }

    @Bean
    JwtPrincipalConverter jwtPrincipalConverter(
            IdentityProviderProperties properties,
            IdentityActorResolver actorResolver
    ) {
        return new JwtPrincipalConverter(properties, actorResolver);
    }
}
