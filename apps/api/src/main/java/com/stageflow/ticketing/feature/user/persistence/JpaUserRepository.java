package com.stageflow.ticketing.feature.user.persistence;

import com.stageflow.ticketing.feature.user.UserRepository;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
public class JpaUserRepository implements UserRepository {

    private final UserJpaRepository userJpaRepository;

    public JpaUserRepository(UserJpaRepository userJpaRepository) {
        this.userJpaRepository = userJpaRepository;
    }

    @Override
    public boolean existsById(long userId) {
        return userJpaRepository.existsById(userId);
    }
}
