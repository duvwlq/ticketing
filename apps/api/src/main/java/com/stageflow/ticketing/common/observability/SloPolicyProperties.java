package com.stageflow.ticketing.common.observability;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "ticketing.observability.slo")
public class SloPolicyProperties {

    private double availability = 0.995;
    private Duration latencyP95 = Duration.ofMillis(500);
    private Duration latencyP99 = Duration.ofSeconds(1);
    private Duration admissionLagP95 = Duration.ofSeconds(5);
    private Duration expirationLagP95 = Duration.ofSeconds(5);
    private double readiness = 0.999;
    private int firingWindows = 2;

    public double getAvailability() {
        return availability;
    }

    public void setAvailability(double availability) {
        this.availability = availability;
    }

    public Duration getLatencyP95() {
        return latencyP95;
    }

    public void setLatencyP95(Duration latencyP95) {
        this.latencyP95 = latencyP95;
    }

    public Duration getLatencyP99() {
        return latencyP99;
    }

    public void setLatencyP99(Duration latencyP99) {
        this.latencyP99 = latencyP99;
    }

    public Duration getAdmissionLagP95() {
        return admissionLagP95;
    }

    public void setAdmissionLagP95(Duration admissionLagP95) {
        this.admissionLagP95 = admissionLagP95;
    }

    public Duration getExpirationLagP95() {
        return expirationLagP95;
    }

    public void setExpirationLagP95(Duration expirationLagP95) {
        this.expirationLagP95 = expirationLagP95;
    }

    public double getReadiness() {
        return readiness;
    }

    public void setReadiness(double readiness) {
        this.readiness = readiness;
    }

    public int getFiringWindows() {
        return firingWindows;
    }

    public void setFiringWindows(int firingWindows) {
        this.firingWindows = firingWindows;
    }
}
