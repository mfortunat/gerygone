package io.github.mfortunat.gerygone.quarkus3;

import io.github.mfortunat.gerygone.LoggingViolationListener;
import io.github.mfortunat.gerygone.ViolationListener;
import io.github.mfortunat.gerygone.jackson2.GerygoneModule;
import io.quarkus.arc.All;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import java.util.List;

/** Creates the Jackson module. Declare a {@link ViolationListener} bean to replace logging. */
@Singleton
public class GerygoneProducer {

    @Produces
    @Singleton
    GerygoneModule module(GerygoneConfig config, @All List<ViolationListener> listeners) {
        return new GerygoneModule(
                config.reportOnly(), listeners.isEmpty() ? List.of(new LoggingViolationListener()) : listeners);
    }
}
