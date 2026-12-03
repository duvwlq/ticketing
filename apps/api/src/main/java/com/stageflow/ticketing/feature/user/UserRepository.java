package com.stageflow.ticketing.feature.user;

public interface UserRepository {

    boolean existsById(long userId);
}
