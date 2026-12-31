package io.github.mfortunat.gerygone.quarkus3;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.mfortunat.gerygone.jackson2.GerygoneModule;
import io.quarkus.jackson.ObjectMapperCustomizer;
import jakarta.inject.Singleton;

/** Adds Gerygone to the application's mapper, after every other module so that it wraps what they contribute. */
@Singleton
public class GerygoneCustomizer implements ObjectMapperCustomizer {

    private final GerygoneModule module;

    public GerygoneCustomizer(GerygoneModule module) {
        this.module = module;
    }

    @Override
    public void customize(ObjectMapper mapper) {
        mapper.registerModule(module);
    }

    @Override
    public int priority() {
        return Integer.MIN_VALUE;
    }
}
