package com.stageflow.ticketing.feature.demo;

import com.stageflow.ticketing.feature.queue.QueueAdmissionJob;
import com.stageflow.ticketing.feature.queue.QueueAdmissionService;
import com.stageflow.ticketing.feature.reservation.ReservationExpirationJob;
import com.stageflow.ticketing.feature.reservation.ReservationExpirationService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import java.time.Instant;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@Profile("demo")
@RequestMapping("/api/demo")
public class DemoControlController {

    private final QueueAdmissionJob queueAdmissionJob;
    private final ReservationExpirationJob reservationExpirationJob;

    public DemoControlController(
            QueueAdmissionJob queueAdmissionJob,
            ReservationExpirationJob reservationExpirationJob
    ) {
        this.queueAdmissionJob = queueAdmissionJob;
        this.reservationExpirationJob = reservationExpirationJob;
    }

    @PostMapping("/events/{eventId}/admit")
    public AdmissionResponse admit(
            @PathVariable @Positive long eventId,
            @RequestParam(defaultValue = "10") @Min(1) @Max(10) int limit
    ) {
        return AdmissionResponse.from(queueAdmissionJob.run(eventId, limit));
    }

    @PostMapping("/reservations/expire")
    public ExpirationResponse expireReservations() {
        return ExpirationResponse.from(reservationExpirationJob.run());
    }

    public record AdmissionResponse(
            long eventId,
            Instant processedAt,
            int allowedCount,
            List<String> allowedTokens
    ) {
        static AdmissionResponse from(QueueAdmissionService.AdmissionResult result) {
            return new AdmissionResponse(
                    result.eventId(),
                    result.processedAt(),
                    result.allowedCount(),
                    result.allowedTokens()
            );
        }
    }

    public record ExpirationResponse(
            Instant processedAt,
            int expiredCount,
            List<Long> expiredReservationIds
    ) {
        static ExpirationResponse from(ReservationExpirationService.ExpirationResult result) {
            return new ExpirationResponse(
                    result.processedAt(),
                    result.expiredCount(),
                    result.expiredReservationIds()
            );
        }
    }
}
