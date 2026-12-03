package com.stageflow.ticketing.common.ratelimit;

import com.stageflow.ticketing.common.security.TicketingPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class RateLimitClassifier {

    private final ClientIpResolver clientIpResolver;

    public RateLimitClassifier(ClientIpResolver clientIpResolver) {
        this.clientIpResolver = clientIpResolver;
    }

    public Optional<RateLimitTarget> classify(HttpServletRequest request) {
        String path = request.getRequestURI();
        String method = request.getMethod();
        String clientIp = clientIpResolver.resolve(request);

        if ("GET".equals(method)
                && (path.startsWith("/api/events") || path.startsWith("/api/schedules"))) {
            return target(RateLimitPolicy.PUBLIC_READ, clientIp, boundedResource(path));
        }
        if ("POST".equals(method) && path.equals("/api/members/verifications/consume")) {
            return target(RateLimitPolicy.PUBLIC_TOKEN, clientIp, "verification");
        }
        if ("POST".equals(method) && path.startsWith("/api/payment-webhooks/")) {
            return target(RateLimitPolicy.PUBLIC_TOKEN, clientIp, "payment-webhook");
        }

        String principal = authenticatedPrincipal();
        if (principal == null) {
            return Optional.empty();
        }
        if (path.startsWith("/api/admin/") || path.startsWith("/api/demo/")
                || path.startsWith("/actuator/metrics") || path.equals("/actuator/slo")) {
            int cost = path.startsWith("/actuator/") ? 1 : 2;
            return target(RateLimitPolicy.OPERATOR, cost, principal, routeGroup(path));
        }
        if ("GET".equals(method)
                && (path.startsWith("/api/queue/")
                || path.startsWith("/api/reservations/")
                || path.startsWith("/api/payments/"))) {
            return target(RateLimitPolicy.USER_READ, 1, principal, boundedResource(path));
        }
        if (path.startsWith("/api/queue/") || path.startsWith("/api/reservations")
                || path.startsWith("/api/members/")
                || path.startsWith("/api/payments")) {
            String token = request.getHeader("X-Queue-Token");
            int cost = path.startsWith("/api/queue/") ? 1 : 2;
            return target(
                    RateLimitPolicy.USER_WRITE,
                    cost,
                    principal,
                    routeGroup(path),
                    token == null ? "no-token" : token
            );
        }
        return Optional.empty();
    }

    private Optional<RateLimitTarget> target(RateLimitPolicy policy, String... dimensions) {
        return target(policy, 1, dimensions);
    }

    private Optional<RateLimitTarget> target(
            RateLimitPolicy policy,
            int cost,
            String... dimensions
    ) {
        return Optional.of(new RateLimitTarget(policy, String.join("|", dimensions), cost));
    }

    private String authenticatedPrincipal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof TicketingPrincipal principal)) {
            return null;
        }
        return principal.getUsername();
    }

    private String boundedResource(String path) {
        String[] segments = path.split("/");
        String last = segments.length == 0 ? "root" : segments[segments.length - 1];
        return routeGroup(path) + ":" + (last.length() <= 100 ? last : "oversized");
    }

    private String routeGroup(String path) {
        if (path.startsWith("/api/events")) {
            return "events";
        }
        if (path.startsWith("/api/schedules")) {
            return "schedules";
        }
        if (path.startsWith("/api/queue")) {
            return "queue";
        }
        if (path.startsWith("/api/reservations")) {
            return "reservations";
        }
        if (path.startsWith("/api/payments")
                || path.startsWith("/api/payment-webhooks")) {
            return "payments";
        }
        if (path.startsWith("/api/admin")) {
            return "admin";
        }
        if (path.startsWith("/api/demo")) {
            return "demo";
        }
        if (path.startsWith("/actuator")) {
            return "operations";
        }
        return "members";
    }
}
