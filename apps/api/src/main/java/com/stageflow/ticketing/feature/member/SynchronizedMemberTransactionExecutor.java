package com.stageflow.ticketing.feature.member;

import java.util.function.Supplier;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("memory")
public class SynchronizedMemberTransactionExecutor implements MemberTransactionExecutor {

    @Override
    public synchronized <T> T execute(Supplier<T> operation) {
        return operation.get();
    }
}
