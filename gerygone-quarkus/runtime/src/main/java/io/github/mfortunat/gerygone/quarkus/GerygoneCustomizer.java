package io.github.mfortunat.gerygone.quarkus;

import io.github.mfortunat.gerygone.jackson3.GerygoneModule;
import io.quarkus.jackson.JsonMapperBuilderCustomizer;
import jakarta.inject.Singleton;
import tools.jackson.databind.json.JsonMapper;

/** Adds Gerygone to the application's mapper, after every other module so that it wraps what they contribute. */
@Singleton
public class GerygoneCustomizer implements JsonMapperBuilderCustomizer {

    private final GerygoneModule module;

    public GerygoneCustomizer(GerygoneModule module) {
        this.module = module;
    }

    @Override
    public void customize(JsonMapper.Builder builder) {
        builder.addModule(module);
    }

    @Override
    public int priority() {
        return Integer.MIN_VALUE;
    }
}
