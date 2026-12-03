package com.stageflow.ticketing.feature.queue;

import com.stageflow.ticketing.common.security.TicketingPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/queue/entries")
public class QueueEntryController {

    private final QueueEntryService queueEntryService;

    public QueueEntryController(QueueEntryService queueEntryService) {
        this.queueEntryService = queueEntryService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public QueueEntryResponse enter(
            @AuthenticationPrincipal TicketingPrincipal principal,
            @Valid @RequestBody CreateQueueEntryRequest request
    ) {
        return QueueEntryResponse.from(queueEntryService.enter(request.eventId(), principal.userId()));
    }

    @GetMapping("/{token}")
    public QueueEntryResponse findByToken(
            @AuthenticationPrincipal TicketingPrincipal principal,
            @PathVariable String token
    ) {
        return QueueEntryResponse.from(queueEntryService.findByToken(token, principal.userId()));
    }

    public record CreateQueueEntryRequest(
            @Positive long eventId
    ) {
    }

    public record QueueEntryResponse(
            String token,
            long eventId,
            long userId,
            long position,
            QueueEntryStatus status,
            boolean allowed,
            Instant expiresAt
    ) {
        static QueueEntryResponse from(QueueEntry entry) {
            return new QueueEntryResponse(
                    entry.token(),
                    entry.eventId(),
                    entry.userId(),
                    entry.position(),
                    entry.status(),
                    entry.allowed(),
                    entry.expiresAt()
            );
        }
    }
}
