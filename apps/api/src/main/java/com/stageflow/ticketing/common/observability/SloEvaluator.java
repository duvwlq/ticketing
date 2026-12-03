package com.stageflow.ticketing.common.observability;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class SloEvaluator {

    private final SloPolicyProperties policy;

    public SloEvaluator(SloPolicyProperties policy) {
        this.policy = policy;
    }

    public Assessment evaluate(Sample sample) {
        List<String> breaches = new ArrayList<>();
        if (sample.availability() < policy.getAvailability()) {
            breaches.add("AVAILABILITY");
        }
        if (sample.latencyP95().compareTo(policy.getLatencyP95()) > 0) {
            breaches.add("LATENCY_P95");
        }
        if (sample.latencyP99().compareTo(policy.getLatencyP99()) > 0) {
            breaches.add("LATENCY_P99");
        }
        if (sample.admissionLagP95().compareTo(policy.getAdmissionLagP95()) > 0) {
            breaches.add("ADMISSION_LAG_P95");
        }
        if (sample.expirationLagP95().compareTo(policy.getExpirationLagP95()) > 0) {
            breaches.add("EXPIRATION_LAG_P95");
        }
        if (sample.readinessRatio() < policy.getReadiness()) {
            breaches.add("READINESS");
        }

        AlertState state;
        if (!breaches.isEmpty()) {
            state = sample.consecutiveBreachWindows() >= policy.getFiringWindows()
                    ? AlertState.FIRING
                    : AlertState.PENDING;
        } else {
            state = sample.previouslyFiring() ? AlertState.RECOVERED : AlertState.OK;
        }
        return new Assessment(state, List.copyOf(breaches));
    }

    public enum AlertState {
        OK,
        PENDING,
        FIRING,
        RECOVERED
    }

    public record Sample(
            double availability,
            Duration latencyP95,
            Duration latencyP99,
            Duration admissionLagP95,
            Duration expirationLagP95,
            double readinessRatio,
            int consecutiveBreachWindows,
            boolean previouslyFiring
    ) {
    }

    public record Assessment(AlertState state, List<String> breaches) {
    }
}
