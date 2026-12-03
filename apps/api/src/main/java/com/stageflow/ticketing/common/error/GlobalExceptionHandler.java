package com.stageflow.ticketing.common.error;

import com.stageflow.ticketing.common.api.ErrorResponse;
import com.stageflow.ticketing.common.observability.TelemetryErrorContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.time.Clock;
import java.time.Instant;
import org.springframework.http.ResponseEntity;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private final Clock clock;

    public GlobalExceptionHandler(Clock clock) {
        this.clock = clock;
    }

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApiException(
            ApiException exception,
            HttpServletRequest request
    ) {
        ErrorCode errorCode = exception.errorCode();
        TelemetryErrorContext.set(request, errorCode);
        return apiErrorResponse(exception, errorCode);
    }

    ResponseEntity<ErrorResponse> handleApiException(ApiException exception) {
        return apiErrorResponse(exception, exception.errorCode());
    }

    @ExceptionHandler(PessimisticLockingFailureException.class)
    public ResponseEntity<ErrorResponse> handleTransientLockConflict(
            PessimisticLockingFailureException exception,
            HttpServletRequest request
    ) {
        ErrorCode errorCode = ErrorCode.PAYMENT_TRANSIENT_CONFLICT;
        TelemetryErrorContext.set(request, errorCode);
        return transientConflictResponse(errorCode);
    }

    ResponseEntity<ErrorResponse> handleTransientLockConflict(
            PessimisticLockingFailureException exception
    ) {
        return transientConflictResponse(ErrorCode.PAYMENT_TRANSIENT_CONFLICT);
    }

    private ResponseEntity<ErrorResponse> transientConflictResponse(
            ErrorCode errorCode
    ) {
        return ResponseEntity.status(errorCode.status())
                .header("Retry-After", "1")
                .body(new ErrorResponse(
                        errorCode.name(),
                        errorCode.message(),
                        Instant.now(clock)
                ));
    }

    private ResponseEntity<ErrorResponse> apiErrorResponse(
            ApiException exception,
            ErrorCode errorCode
    ) {
        ErrorResponse response = new ErrorResponse(
                errorCode.name(),
                exception.getMessage(),
                Instant.now(clock)
        );

        return ResponseEntity.status(errorCode.status()).body(response);
    }

    @ExceptionHandler({
            BindException.class,
            ConstraintViolationException.class,
            HandlerMethodValidationException.class,
            HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class
    })
    public ResponseEntity<ErrorResponse> handleInvalidRequest(
            Exception exception,
            HttpServletRequest request
    ) {
        ErrorCode errorCode = ErrorCode.INVALID_REQUEST;
        TelemetryErrorContext.set(request, errorCode);
        ErrorResponse response = new ErrorResponse(
                errorCode.name(),
                errorCode.message(),
                Instant.now(clock)
        );
        return ResponseEntity.status(errorCode.status()).body(response);
    }
}
