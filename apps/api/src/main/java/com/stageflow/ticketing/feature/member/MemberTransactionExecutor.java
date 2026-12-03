package com.stageflow.ticketing.feature.member;

import java.util.function.Supplier;

public interface MemberTransactionExecutor {

    <T> T execute(Supplier<T> operation);
}
