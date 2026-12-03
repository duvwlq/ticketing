package com.stageflow.ticketing.common.ratelimit;

import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(RateLimitProperties.class)
public class RateLimitConfig {

    @Bean
    RateLimitFilter rateLimitFilter(
            RateLimitProperties properties,
            RateLimitClassifier classifier,
            RateLimitKeyDigester digester,
            RateLimiter limiter,
            RateLimitResponseWriter responseWriter,
            RateLimitTelemetry telemetry,
            Clock clock
    ) {
        return new RateLimitFilter(
                properties, classifier, digester, limiter, responseWriter, telemetry, clock);
    }

    @Bean
    FilterRegistrationBean<RateLimitFilter> rateLimitFilterRegistration(
            RateLimitFilter filter
    ) {
        FilterRegistrationBean<RateLimitFilter> registration =
                new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }
}
