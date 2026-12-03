package com.stageflow.ticketing.common.observability;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class SloEvaluatorTest {

    private final SloEvaluator evaluator = new SloEvaluator(new SloPolicyProperties());

    @Test
    void movesFromPendingToFiringAndRecoversWithoutSingleWindowPaging() {
        SloEvaluator.Sample firstBreach = sample(0.98, 1, false);
        SloEvaluator.Sample sustainedBreach = sample(0.98, 2, false);
        SloEvaluator.Sample healthy = sample(1.0, 0, true);

        assertThat(evaluator.evaluate(firstBreach).state())
                .isEqualTo(SloEvaluator.AlertState.PENDING);
        assertThat(evaluator.evaluate(sustainedBreach).state())
                .isEqualTo(SloEvaluator.AlertState.FIRING);
        assertThat(evaluator.evaluate(sustainedBreach).breaches())
                .containsExactly("AVAILABILITY");
        assertThat(evaluator.evaluate(healthy).state())
                .isEqualTo(SloEvaluator.AlertState.RECOVERED);
    }

    @Test
    void separatesLatencyLagAndReadinessBreaches() {
        SloEvaluator.Assessment assessment = evaluator.evaluate(new SloEvaluator.Sample(
                1.0,
                Duration.ofMillis(501),
                Duration.ofMillis(1001),
                Duration.ofMillis(5001),
                Duration.ofMillis(5001),
                0.98,
                2,
                false
        ));

        assertThat(assessment.state()).isEqualTo(SloEvaluator.AlertState.FIRING);
        assertThat(assessment.breaches()).containsExactly(
                "LATENCY_P95",
                "LATENCY_P99",
                "ADMISSION_LAG_P95",
                "EXPIRATION_LAG_P95",
                "READINESS"
        );
    }

    private SloEvaluator.Sample sample(
            double availability,
            int consecutiveWindows,
            boolean previouslyFiring
    ) {
        return new SloEvaluator.Sample(
                availability,
                Duration.ofMillis(100),
                Duration.ofMillis(200),
                Duration.ofSeconds(1),
                Duration.ofSeconds(1),
                1.0,
                consecutiveWindows,
                previouslyFiring
        );
    }
}
