package com.stageflow.ticketing.common.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.stageflow.ticketing.common.security.SecurityErrorResponseWriter;
import com.stageflow.ticketing.common.security.TicketingPrincipal;
import com.stageflow.ticketing.common.transport.SecureTransportProperties;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

class RateLimitFilterTest {

    private final Clock clock =
            Clock.fixed(Instant.parse("2026-07-24T00:00:00.100Z"), ZoneOffset.UTC);

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void writesRateLimitedContractBeforeCallingApplication() throws Exception {
        RateLimitFilter filter = filter((rule, key, now) ->
                RateLimitDecision.rejected(java.time.Duration.ofMillis(901)));
        MockHttpServletRequest request = publicRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilterInternal(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getHeader("Retry-After")).isEqualTo("1");
        assertThat(response.getContentAsString()).contains("\"code\":\"RATE_LIMITED\"");
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void publicReadFailsOpenWhenStoreIsUnavailable() throws Exception {
        RateLimitFilter filter = filter(failingLimiter());
        MockFilterChain chain = new MockFilterChain();

        filter.doFilterInternal(
                publicRequest(), new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void userMutationFailsClosedWhenStoreIsUnavailable() throws Exception {
        authenticateUser();
        RateLimitFilter filter = filter(failingLimiter());
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/reservations");
        request.setRemoteAddr("203.0.113.10");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilterInternal(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(response.getContentAsString())
                .contains("\"code\":\"RATE_LIMIT_UNAVAILABLE\"");
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void operatorHasNoStoreFailureBypass() throws Exception {
        authenticateOperator();
        RateLimitFilter filter = filter(failingLimiter());
        MockHttpServletRequest request =
                new MockHttpServletRequest("GET", "/actuator/metrics");
        request.setRemoteAddr("203.0.113.10");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(response.getContentAsString())
                .contains("\"code\":\"RATE_LIMIT_UNAVAILABLE\"");
    }

    private RateLimitFilter filter(RateLimiter limiter) {
        SecureTransportProperties transport = new SecureTransportProperties();
        transport.setTrustedProxyCidrs(List.of("10.0.0.0/8"));
        RateLimitProperties properties = new RateLimitProperties();
        properties.setEnabled(true);
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        SecurityErrorResponseWriter errorWriter =
                new SecurityErrorResponseWriter(new ObjectMapper().findAndRegisterModules(), clock);
        return new RateLimitFilter(
                properties,
                new RateLimitClassifier(new ClientIpResolver(transport)),
                new RateLimitKeyDigester(),
                limiter,
                new RateLimitResponseWriter(errorWriter),
                new RateLimitTelemetry(registry),
                clock
        );
    }

    private RateLimiter failingLimiter() {
        return (rule, key, now) -> {
            throw new RateLimitStoreException("unavailable", new IllegalStateException());
        };
    }

    private MockHttpServletRequest publicRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/events/1");
        request.setRemoteAddr("203.0.113.10");
        return request;
    }

    private void authenticateUser() {
        TicketingPrincipal principal = new TicketingPrincipal(
                11L,
                "user11",
                "",
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                        principal, "", principal.getAuthorities()));
    }

    private void authenticateOperator() {
        TicketingPrincipal principal = new TicketingPrincipal(
                null,
                "operator",
                "",
                List.of(new SimpleGrantedAuthority("ROLE_OPERATOR"))
        );
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                        principal, "", principal.getAuthorities()));
    }
}
