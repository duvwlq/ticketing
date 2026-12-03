package com.stageflow.ticketing.common.security;

import com.stageflow.ticketing.common.ratelimit.RateLimitFilter;
import com.stageflow.ticketing.common.transport.SecureTransportFilter;
import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.access.channel.ChannelProcessingFilter;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;

@Configuration
public class SecurityConfig {

    public static HttpSecurity configureRoutePolicy(
            HttpSecurity http,
            Environment environment,
            SecureTransportFilter secureTransportFilter,
            RateLimitFilter rateLimitFilter,
            RestAuthenticationEntryPoint authenticationEntryPoint,
            RestAccessDeniedHandler accessDeniedHandler
    ) throws Exception {
        boolean demoProfileActive = List.of(environment.getActiveProfiles()).contains("demo");
        return http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> {
                    authorize.requestMatchers(
                                "/api/events/**",
                                "/api/schedules/**",
                                "/api/payment-webhooks/**",
                                "/api/health",
                                "/actuator/health/**",
                                "/actuator/info",
                                "/error"
                        ).permitAll();
                    authorize.requestMatchers("/actuator/metrics/**", "/actuator/slo")
                            .hasRole("OPERATOR");
                    if (demoProfileActive) {
                        authorize.requestMatchers("/api/demo/**").hasRole("OPERATOR");
                    } else {
                        // Let MVC return 404 when the demo controller is absent.
                        authorize.requestMatchers("/api/demo/**").permitAll();
                    }
                    authorize.requestMatchers("/api/members/verifications/consume").permitAll()
                            .requestMatchers("/api/admin/payments/**").hasRole("OPERATOR")
                            .requestMatchers("/api/admin/members/**").hasRole("OPERATOR")
                            .requestMatchers("/api/members/**").hasRole("USER");
                    authorize.requestMatchers(
                                    "/api/queue/**",
                                    "/api/reservations/**",
                                    "/api/payments/**"
                            ).hasRole("USER")
                            .anyRequest().denyAll();
                })
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .addFilterBefore(secureTransportFilter, ChannelProcessingFilter.class)
                .addFilterAfter(rateLimitFilter, AnonymousAuthenticationFilter.class);
    }
}
