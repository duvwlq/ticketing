package com.stageflow.ticketing.common.security.jwt;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("ticketing.identity")
public class IdentityProviderProperties {

    private String issuerUri;
    private String audience = "stageflow-ticketing-api";
    private String jwkSetUri;
    private String rolesClaim = "https://stageflow.dev/roles";
    private Duration clockSkew = Duration.ofSeconds(30);
    private Duration maxTokenAge = Duration.ofMinutes(15);
    private Duration jwksConnectTimeout = Duration.ofSeconds(2);
    private Duration jwksReadTimeout = Duration.ofSeconds(2);
    private Duration jwksCacheLifetime = Duration.ofMinutes(5);
    private Duration jwksRefreshTime = Duration.ofMinutes(4);
    private int jwksMaxResponseBytes = 262_144;

    public String getIssuerUri() {
        return issuerUri;
    }

    public void setIssuerUri(String issuerUri) {
        this.issuerUri = issuerUri;
    }

    public String getAudience() {
        return audience;
    }

    public void setAudience(String audience) {
        this.audience = audience;
    }

    public String getJwkSetUri() {
        return jwkSetUri;
    }

    public void setJwkSetUri(String jwkSetUri) {
        this.jwkSetUri = jwkSetUri;
    }

    public String getRolesClaim() {
        return rolesClaim;
    }

    public void setRolesClaim(String rolesClaim) {
        this.rolesClaim = rolesClaim;
    }

    public Duration getClockSkew() {
        return clockSkew;
    }

    public void setClockSkew(Duration clockSkew) {
        this.clockSkew = clockSkew;
    }

    public Duration getMaxTokenAge() {
        return maxTokenAge;
    }

    public void setMaxTokenAge(Duration maxTokenAge) {
        this.maxTokenAge = maxTokenAge;
    }

    public Duration getJwksConnectTimeout() {
        return jwksConnectTimeout;
    }

    public void setJwksConnectTimeout(Duration jwksConnectTimeout) {
        this.jwksConnectTimeout = jwksConnectTimeout;
    }

    public Duration getJwksReadTimeout() {
        return jwksReadTimeout;
    }

    public void setJwksReadTimeout(Duration jwksReadTimeout) {
        this.jwksReadTimeout = jwksReadTimeout;
    }

    public Duration getJwksCacheLifetime() {
        return jwksCacheLifetime;
    }

    public void setJwksCacheLifetime(Duration jwksCacheLifetime) {
        this.jwksCacheLifetime = jwksCacheLifetime;
    }

    public Duration getJwksRefreshTime() {
        return jwksRefreshTime;
    }

    public void setJwksRefreshTime(Duration jwksRefreshTime) {
        this.jwksRefreshTime = jwksRefreshTime;
    }

    public int getJwksMaxResponseBytes() {
        return jwksMaxResponseBytes;
    }

    public void setJwksMaxResponseBytes(int jwksMaxResponseBytes) {
        this.jwksMaxResponseBytes = jwksMaxResponseBytes;
    }
}
