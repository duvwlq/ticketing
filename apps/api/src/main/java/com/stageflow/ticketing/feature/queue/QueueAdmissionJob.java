package com.stageflow.ticketing.feature.queue;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class QueueAdmissionJob {

    private final QueueAdmissionService queueAdmissionService;
    private final int batchSize;

    public QueueAdmissionJob(
            QueueAdmissionService queueAdmissionService,
            @Value("${ticketing.queue.admission-batch-size:10}") int batchSize
    ) {
        this.queueAdmissionService = queueAdmissionService;
        this.batchSize = batchSize;
    }

    public QueueAdmissionService.AdmissionResult run(long eventId) {
        return queueAdmissionService.allowNext(eventId, batchSize);
    }

    public QueueAdmissionService.AdmissionResult run(long eventId, int limit) {
        return queueAdmissionService.allowNext(eventId, Math.min(limit, batchSize));
    }
}
