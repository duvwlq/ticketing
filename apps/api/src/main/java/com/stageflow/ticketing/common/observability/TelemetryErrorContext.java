package com.stageflow.ticketing.common.observability;

import com.stageflow.ticketing.common.error.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;

public final class TelemetryErrorContext {

    public static final String ATTRIBUTE =
            TelemetryErrorContext.class.getName() + ".errorCode";

    private TelemetryErrorContext() {
    }

    public static void set(HttpServletRequest request, ErrorCode errorCode) {
        request.setAttribute(ATTRIBUTE, errorCode.name());
    }

    public static String get(HttpServletRequest request) {
        Object value = request.getAttribute(ATTRIBUTE);
        return value instanceof String errorCode ? errorCode : "NONE";
    }
}
