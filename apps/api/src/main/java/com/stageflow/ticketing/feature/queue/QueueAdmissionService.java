package com.stageflow.ticketing.feature.queue;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.feature.event.EventRepository;
import com.stageflow.ticketing.common.observability.DomainTelemetry;
import java.time.Duration;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

@Service
public class QueueAdmissionService {

    private final QueueEntryRepository queueEntryRepository;
    private final EventRepository eventRepository;
    private final Clock clock;
    private final DomainTelemetry telemetry;

    @Autowired
    public QueueAdmissionService(
            QueueEntryRepository queueEntryRepository,
            EventRepository eventRepository,
            Clock clock,
            DomainTelemetry telemetry
    ) {
        this.queueEntryRepository = queueEntryRepository;
        this.eventRepository = eventRepository;
        this.clock = clock;
        this.telemetry = telemetry;
    }

    public QueueAdmissionService(
            QueueEntryRepository queueEntryRepository,
            EventRepository eventRepository,
            Clock clock
    ) {
        this(queueEntryRepository, eventRepository, clock, DomainTelemetry.noop());
    }

    @Transactional
    public AdmissionResult allowNext(long eventId, int limit) {
        if (limit <= 0) {
            throw new IllegalArgumentException("Admission limit must be positive");
        }
        if (eventRepository.findById(eventId).isEmpty()) {
            throw new ApiException(ErrorCode.EVENT_NOT_FOUND);
        }

        Instant now = Instant.now(clock);
        try {
            List<String> allowedTokens = new ArrayList<>();
            List<Duration> lags = new ArrayList<>();
            for (QueueEntry entry : queueEntryRepository.findWaitingByEventId(eventId, now, limit)) {
                queueEntryRepository.changeStatus(
                                entry.token(), QueueEntryStatus.WAITING, QueueEntryStatus.ALLOWED)
                        .ifPresent(allowed -> {
                            allowedTokens.add(allowed.token());
                            lags.add(Duration.between(allowed.enteredAt(), now));
                        });
            }
            telemetry.admissionSucceeded(allowedTokens.size(), lags);
            return new AdmissionResult(eventId, now, List.copyOf(allowedTokens));
        } catch (RuntimeException exception) {
            telemetry.admissionFailed();
            throw exception;
        }
    }

    public record AdmissionResult(long eventId, Instant processedAt, List<String> allowedTokens) {
        public int allowedCount() {
            return allowedTokens.size();
        }
    }
}
