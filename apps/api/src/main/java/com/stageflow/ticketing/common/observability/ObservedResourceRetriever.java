package com.stageflow.ticketing.common.observability;

import com.nimbusds.jose.util.DefaultResourceRetriever;
import com.nimbusds.jose.util.Resource;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import java.io.IOException;
import java.net.URL;

public class ObservedResourceRetriever extends DefaultResourceRetriever {

    private final ObservationRegistry observationRegistry;

    public ObservedResourceRetriever(
            int connectTimeout,
            int readTimeout,
            int sizeLimit,
            ObservationRegistry observationRegistry
    ) {
        super(connectTimeout, readTimeout, sizeLimit);
        this.observationRegistry = observationRegistry;
    }

    @Override
    public Resource retrieveResource(URL url) throws IOException {
        Observation observation;
        try {
            observation = Observation.start(
                    "stageflow.external.jwks", observationRegistry);
            observation.lowCardinalityKeyValue("provider", "identity");
        } catch (RuntimeException telemetryFailure) {
            return super.retrieveResource(url);
        }

        Observation.Scope scope;
        try {
            scope = observation.openScope();
        } catch (RuntimeException telemetryFailure) {
            safely(observation::stop);
            return super.retrieveResource(url);
        }

        try {
            Resource resource = super.retrieveResource(url);
            safely(() -> observation.lowCardinalityKeyValue("outcome", "success"));
            return resource;
        } catch (IOException exception) {
            safely(() -> observation.lowCardinalityKeyValue("outcome", "failure"));
            throw exception;
        } finally {
            safely(scope::close);
            safely(observation::stop);
        }
    }

    private void safely(Runnable telemetryOperation) {
        try {
            telemetryOperation.run();
        } catch (RuntimeException ignored) {
            // Telemetry must not replace the identity provider result.
        }
    }
}
