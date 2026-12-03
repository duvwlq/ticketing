package com.stageflow.ticketing.feature.queue;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.feature.event.EventRepository;
import com.stageflow.ticketing.feature.member.MemberEligibilityPolicy;
import com.stageflow.ticketing.feature.member.MemberTransactionExecutor;
import com.stageflow.ticketing.feature.user.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;

@Service
public class QueueEntryService {

    private static final Duration TOKEN_TTL = Duration.ofMinutes(15);

    private final EventRepository eventRepository;
    private final UserRepository userRepository;
    private final QueueEntryRepository queueEntryRepository;
    private final Clock clock;
    private final MemberEligibilityPolicy eligibility;
    private final MemberTransactionExecutor transactions;

    @Autowired
    public QueueEntryService(
            EventRepository eventRepository,
            UserRepository userRepository,
            QueueEntryRepository queueEntryRepository,
            Clock clock,
            MemberEligibilityPolicy eligibility,
            MemberTransactionExecutor transactions
    ) {
        this.eventRepository = eventRepository;
        this.userRepository = userRepository;
        this.queueEntryRepository = queueEntryRepository;
        this.clock = clock;
        this.eligibility = eligibility;
        this.transactions = transactions;
    }

    public QueueEntryService(
            EventRepository eventRepository,
            UserRepository userRepository,
            QueueEntryRepository queueEntryRepository,
            Clock clock
    ) {
        this.eventRepository = eventRepository;
        this.userRepository = userRepository;
        this.queueEntryRepository = queueEntryRepository;
        this.clock = clock;
        this.eligibility = MemberEligibilityPolicy.unrestricted();
        this.transactions = new MemberTransactionExecutor() {
            @Override
            public <T> T execute(java.util.function.Supplier<T> operation) {
                return operation.get();
            }
        };
    }

    public QueueEntry enter(long eventId, long userId) {
        return transactions.execute(() -> enterAtomically(eventId, userId));
    }

    private QueueEntry enterAtomically(long eventId, long userId) {
        eligibility.requireActiveForWrite(userId);
        if (eventRepository.findById(eventId).isEmpty()) {
            throw new ApiException(ErrorCode.EVENT_NOT_FOUND);
        }
        if (!userRepository.existsById(userId)) {
            throw new ApiException(ErrorCode.USER_NOT_FOUND);
        }

        Instant now = Instant.now(clock);
        QueueEntry entry = new QueueEntry(
                UUID.randomUUID().toString(),
                eventId,
                userId,
                0L,
                QueueEntryStatus.WAITING,
                now,
                now.plus(TOKEN_TTL)
        );
        return queueEntryRepository.createIfNoActiveEntry(entry, now)
                .orElseThrow(() -> new ApiException(ErrorCode.DUPLICATE_ACTIVE_QUEUE_ENTRY));
    }

    public QueueEntry findByToken(String token, long actorUserId) {
        eligibility.requireReadable(actorUserId);
        QueueEntry entry = queueEntryRepository.findByToken(token)
                .orElseThrow(() -> new ApiException(ErrorCode.QUEUE_ENTRY_NOT_FOUND));
        if (entry.userId() != actorUserId) {
            throw new ApiException(ErrorCode.QUEUE_ENTRY_NOT_FOUND);
        }
        if (entry.isExpiredAt(Instant.now(clock))) {
            return queueEntryRepository.changeStatus(
                    token,
                    entry.status(),
                    QueueEntryStatus.EXPIRED
            ).orElseGet(() -> queueEntryRepository.findByToken(token)
                    .orElseThrow(() -> new ApiException(ErrorCode.QUEUE_ENTRY_NOT_FOUND)));
        }
        return entry;
    }
}
