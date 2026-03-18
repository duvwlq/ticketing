package com.stageflow.ticketing.exception;

import lombok.Getter;

@Getter
public class StageFlowException extends RuntimeException {

    private final ErrorCode errorCode;

    public StageFlowException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }
}
