package com.stageflow.ticketing.common.security;

import java.util.Collection;
import java.util.List;
import java.time.Instant;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

public final class TicketingPrincipal implements UserDetails {

    private final Long userId;
    private final String username;
    private final String password;
    private final List<GrantedAuthority> authorities;
    private final Instant authenticatedAt;

    public TicketingPrincipal(
            Long userId,
            String username,
            String password,
            Collection<? extends GrantedAuthority> authorities
    ) {
        this(userId, username, password, authorities, null);
    }

    public TicketingPrincipal(
            Long userId,
            String username,
            String password,
            Collection<? extends GrantedAuthority> authorities,
            Instant authenticatedAt
    ) {
        this.userId = userId;
        this.username = username;
        this.password = password;
        this.authorities = List.copyOf(authorities);
        this.authenticatedAt = authenticatedAt;
    }

    public Long userId() {
        return userId;
    }

    public Instant authenticatedAt() {
        return authenticatedAt;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return username;
    }
}
