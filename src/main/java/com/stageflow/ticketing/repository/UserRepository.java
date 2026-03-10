package com.stageflow.ticketing.repository;

import com.stageflow.ticketing.domain.user.User;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {
}