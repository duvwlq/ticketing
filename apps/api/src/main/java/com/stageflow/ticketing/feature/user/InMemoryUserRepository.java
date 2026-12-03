package com.stageflow.ticketing.feature.user;

import java.util.Set;
public class InMemoryUserRepository implements UserRepository {

    private static final Set<Long> USER_IDS = Set.of(11L, 12L, 13L);

    @Override
    public boolean existsById(long userId) {
        return USER_IDS.contains(userId);
    }
}
