package io.github.mfortunat.gerygone.quarkus;

import io.github.mfortunat.gerygone.jackson3.GerygoneModule;
import io.quarkus.arc.Arc;
import io.quarkus.runtime.annotations.Recorder;
import java.util.List;
import tools.jackson.databind.ObjectMapper;

@Recorder
public class GerygoneRecorder {

    /** Stops the application if an annotation cannot be honoured. */
    public void validate(List<Class<?>> types) {
        var container = Arc.container();
        container.instance(GerygoneModule.class).get().validate(container.instance(ObjectMapper.class).get(), types);
    }
}
