package com.stageflow.ticketing.common.observability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Collection;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"memory", "identity-harness"})
@ExtendWith(OutputCaptureExtension.class)
class TelemetryApiIntegrationTest {

    private static final String TRACE_ID = "0123456789abcdef0123456789abcdef";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MeterRegistry registry;

    @Test
    void propagatesSafeContextAndEmitsRedactedStructuredLog(CapturedOutput output) throws Exception {
        String secret = "do-not-log-this-credential";
        mockMvc.perform(get("/api/events/999")
                        .queryParam("email", "private-person@example.test")
                        .header("Authorization", "Bearer " + secret)
                        .header("X-Correlation-ID", "client-correlation-123")
                        .header("traceparent", "00-" + TRACE_ID + "-0123456789abcdef-01"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("X-Correlation-ID", "client-correlation-123"))
                .andExpect(header().string("traceparent",
                        org.hamcrest.Matchers.matchesPattern(
                                "00-" + TRACE_ID + "-[0-9a-f]{16}-01")))
                .andExpect(jsonPath("$.code").value("EVENT_NOT_FOUND"));

        assertThat(output).contains("\"event\":\"http.request.completed\"")
                .contains("\"route\":\"/api/events/{eventId}\"")
                .contains("\"errorCode\":\"EVENT_NOT_FOUND\"")
                .contains("\"correlationId\":\"client-correlation-123\"")
                .contains("\"traceId\":\"" + TRACE_ID + "\"")
                .doesNotContain(secret)
                .doesNotContain("private-person@example.test")
                .doesNotContain("Authorization");
        assertThat(MDC.get("correlationId")).isNull();
        assertThat(MDC.get("traceId")).isNull();
    }

    @Test
    void replacesMalformedContextAndKeepsMetricTagsBounded() throws Exception {
        mockMvc.perform(get("/api/events/998")
                        .header("X-Correlation-ID", "bad value")
                        .header("traceparent", "malformed"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("X-Correlation-ID",
                        org.hamcrest.Matchers.matchesPattern("[0-9a-f-]{36}")))
                .andExpect(header().string("traceparent",
                        org.hamcrest.Matchers.matchesPattern(
                                "00-[0-9a-f]{32}-[0-9a-f]{16}-01")));

        Collection<Meter> meters = registry.find("stageflow.http.requests").meters();
        assertThat(meters).isNotEmpty();
        assertThat(meters).anySatisfy(meter ->
                assertThat(meter.getId().getTag("route")).isEqualTo("/api/events/{eventId}"));
        assertThat(meters).allSatisfy(meter ->
                assertThat(meter.getId().getTags()).allSatisfy(tag ->
                        assertThat(tag.getValue()).doesNotContain("998")));
    }

    @Test
    void recordsSecurityReasonAndProtectsOperationsEndpoints() throws Exception {
        double unauthenticatedBefore = securityCount("UNAUTHENTICATED");

        mockMvc.perform(get("/api/queue/entries/unknown"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/slo")
                        .with(httpBasic("user11", "stageflow-user")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/actuator/slo")
                        .with(httpBasic("operator", "stageflow-operator")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.evidence").value("LOCAL_PROCESS_ONLY"))
                .andExpect(jsonPath("$.policy.availability").value(0.995));
        mockMvc.perform(get("/actuator/metrics/stageflow.http.requests")
                        .with(httpBasic("operator", "stageflow-operator")))
                .andExpect(status().isOk());

        assertThat(securityCount("UNAUTHENTICATED")).isEqualTo(unauthenticatedBefore + 1);
        assertThat(securityCount("ACCESS_DENIED")).isGreaterThanOrEqualTo(1);
    }

    private double securityCount(String reason) {
        var counter = registry.find("stageflow.security.events")
                .tag("reason", reason)
                .counter();
        return counter == null ? 0 : counter.count();
    }
}
