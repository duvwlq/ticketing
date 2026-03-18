package com.stageflow.ticketing.controller;

import com.stageflow.ticketing.dto.QueueEnterResponse;
import com.stageflow.ticketing.dto.QueueJoinResponse;
import com.stageflow.ticketing.dto.QueuePositionResponse;
import com.stageflow.ticketing.service.QueueService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Queue", description = "Queue join and entry control APIs")
@RestController
@RequestMapping("/events/{eventId}/queue")
@RequiredArgsConstructor
public class QueueController {

    private final QueueService queueService;

    @Operation(summary = "Join event queue")
    @PostMapping
    public QueueJoinResponse joinQueue(
            @PathVariable Long eventId,
            @RequestParam Long userId
    ) {
        return queueService.joinQueue(eventId, userId);
    }

    @Operation(summary = "Get queue position by token")
    @GetMapping("/position")
    public QueuePositionResponse getQueuePosition(
            @PathVariable Long eventId,
            @RequestParam String queueToken
    ) {
        return queueService.getPosition(eventId, queueToken);
    }

    @Operation(summary = "Allow the next waiting users to enter")
    @PostMapping("/allow")
    public List<QueueEnterResponse> allowNextUsers(
            @PathVariable Long eventId,
            @RequestParam(defaultValue = "1") long count
    ) {
        return queueService.allowNextUsers(eventId, count);
    }

    @Operation(summary = "Check whether a queue token can enter")
    @GetMapping("/enter")
    public QueueEnterResponse canEnter(
            @PathVariable Long eventId,
            @RequestParam String queueToken
    ) {
        return queueService.canEnter(eventId, queueToken);
    }
}
