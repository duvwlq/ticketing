package com.stageflow.ticketing.common.transport;

import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.common.security.SecurityErrorResponseWriter;
import com.stageflow.ticketing.common.observability.TelemetryErrorContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Locale;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

public class SecureTransportFilter extends OncePerRequestFilter {

    static final String HSTS_VALUE = "max-age=31536000; includeSubDomains";

    private final SecureTransportProperties properties;
    private final SecurityErrorResponseWriter errorResponseWriter;

    public SecureTransportFilter(
            SecureTransportProperties properties,
            SecurityErrorResponseWriter errorResponseWriter
    ) {
        this.properties = properties;
        this.errorResponseWriter = errorResponseWriter;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !properties.isEnforcementEnabled();
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        boolean directTls = request.isSecure();
        boolean trustedProxy = isTrustedProxy(request.getRemoteAddr());
        String forwardedProto = singleHeader(request, "X-Forwarded-Proto");
        boolean trustedForwardedTls = trustedProxy && "https".equalsIgnoreCase(forwardedProto);

        if (!directTls && !trustedForwardedTls) {
            TelemetryErrorContext.set(request, ErrorCode.HTTPS_REQUIRED);
            errorResponseWriter.write(response, ErrorCode.HTTPS_REQUIRED);
            return;
        }

        String requestHost = trustedForwardedTls
                ? singleHeader(request, "X-Forwarded-Host")
                : singleHeader(request, "Host");
        if (!isAllowedHost(requestHost)) {
            TelemetryErrorContext.set(request, ErrorCode.INVALID_HOST);
            errorResponseWriter.write(response, ErrorCode.INVALID_HOST);
            return;
        }

        response.setHeader("Strict-Transport-Security", HSTS_VALUE);
        filterChain.doFilter(request, response);
    }

    private boolean isTrustedProxy(String remoteAddress) {
        if (remoteAddress == null || remoteAddress.isBlank()) {
            return false;
        }
        return properties.getTrustedProxyCidrs().stream()
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .anyMatch(cidr -> matchesCidr(cidr, remoteAddress));
    }

    private boolean matchesCidr(String cidr, String remoteAddress) {
        try {
            return new IpAddressMatcher(cidr).matches(remoteAddress);
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private boolean isAllowedHost(String rawHost) {
        String host = normalizeHost(rawHost);
        if (host == null) {
            return false;
        }
        return properties.getAllowedHosts().stream()
                .map(value -> value.trim().toLowerCase(Locale.ROOT))
                .anyMatch(host::equals);
    }

    private String singleHeader(HttpServletRequest request, String name) {
        String value = request.getHeader(name);
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() || trimmed.contains(",") ? null : trimmed;
    }

    private String normalizeHost(String rawHost) {
        if (rawHost == null || rawHost.isBlank() || rawHost.contains("/")
                || rawHost.contains("\\") || rawHost.contains("@")) {
            return null;
        }
        String host = rawHost.trim().toLowerCase(Locale.ROOT);
        if (host.startsWith("[")) {
            int closingBracket = host.indexOf(']');
            if (closingBracket < 0) {
                return null;
            }
            String suffix = host.substring(closingBracket + 1);
            if (!suffix.isEmpty() && !suffix.matches(":\\d{1,5}")) {
                return null;
            }
            if (!suffix.isEmpty() && Integer.parseInt(suffix.substring(1)) > 65535) {
                return null;
            }
            return host.substring(1, closingBracket);
        }
        int colon = host.lastIndexOf(':');
        if (colon >= 0) {
            String port = host.substring(colon + 1);
            if (!port.matches("\\d{1,5}") || host.indexOf(':') != colon) {
                return null;
            }
            if (Integer.parseInt(port) > 65535) {
                return null;
            }
            host = host.substring(0, colon);
        }
        return host.matches("[a-z0-9.-]+") ? host : null;
    }
}
