package com.stageflow.ticketing.common.security;

import com.stageflow.ticketing.common.ratelimit.RateLimitFilter;
import com.stageflow.ticketing.common.transport.SecureTransportFilter;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@Profile("identity-harness")
public class HarnessBasicSecurityConfig {

    @Bean
    SecurityFilterChain harnessSecurityFilterChain(
            HttpSecurity http,
            Environment environment,
            SecureTransportFilter secureTransportFilter,
            RateLimitFilter rateLimitFilter,
            RestAuthenticationEntryPoint authenticationEntryPoint,
            RestAccessDeniedHandler accessDeniedHandler
    ) throws Exception {
        return SecurityConfig.configureRoutePolicy(
                        http, environment, secureTransportFilter, rateLimitFilter,
                        authenticationEntryPoint, accessDeniedHandler)
                .httpBasic(basic -> basic.authenticationEntryPoint(authenticationEntryPoint))
                .build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new RotatingPasswordEncoder();
    }

    @Bean
    UserDetailsService userDetailsService(
            PasswordEncoder passwordEncoder,
            @Value("${ticketing.security.user-password}") String userPassword,
            @Value("${ticketing.security.operator-password}") String operatorPassword,
            @Value("${ticketing.security.user-password-hash}") String userPasswordHash,
            @Value("${ticketing.security.operator-password-hash}") String operatorPasswordHash,
            @Value("${ticketing.security.user-previous-password-hash:}") String userPreviousPasswordHash,
            @Value("${ticketing.security.operator-previous-password-hash:}") String operatorPreviousPasswordHash
    ) {
        RotatingPasswordEncoder encoder = (RotatingPasswordEncoder) passwordEncoder;
        String resolvedUserHash = encoder.rotationWindow(
                resolvePasswordHash(passwordEncoder, userPassword, userPasswordHash),
                userPreviousPasswordHash
        );
        String resolvedOperatorHash = encoder.rotationWindow(
                resolvePasswordHash(passwordEncoder, operatorPassword, operatorPasswordHash),
                operatorPreviousPasswordHash
        );
        List<SimpleGrantedAuthority> userAuthorities = List.of(new SimpleGrantedAuthority("ROLE_USER"));
        TicketingPrincipal user11 = new TicketingPrincipal(11L, "user11", resolvedUserHash, userAuthorities);
        TicketingPrincipal user12 = new TicketingPrincipal(12L, "user12", resolvedUserHash, userAuthorities);
        TicketingPrincipal user13 = new TicketingPrincipal(13L, "user13", resolvedUserHash, userAuthorities);
        TicketingPrincipal operator = new TicketingPrincipal(
                null,
                "operator",
                resolvedOperatorHash,
                List.of(new SimpleGrantedAuthority("ROLE_OPERATOR"))
        );
        Map<String, TicketingPrincipal> principals = Map.of(
                user11.getUsername(), user11,
                user12.getUsername(), user12,
                user13.getUsername(), user13,
                operator.getUsername(), operator
        );
        return username -> {
            TicketingPrincipal principal = principals.get(username);
            if (principal == null) {
                throw new UsernameNotFoundException("Unknown principal");
            }
            return principal;
        };
    }

    private String resolvePasswordHash(PasswordEncoder encoder, String password, String passwordHash) {
        return password.isBlank() ? passwordHash : encoder.encode(password);
    }
}
