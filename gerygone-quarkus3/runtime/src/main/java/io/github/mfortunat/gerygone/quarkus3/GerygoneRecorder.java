package io.github.mfortunat.gerygone.quarkus3;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.mfortunat.gerygone.jackson2.GerygoneModule;
import io.quarkus.arc.Arc;
import io.quarkus.runtime.annotations.Recorder;
import java.util.List;

@Recorder
public class GerygoneRecorder {

    /** Stops the application if an annotation cannot be honoured. */
    public void validate(List<Class<?>> types) {
        var container = Arc.container();
        container.instance(GerygoneModule.class).get().validate(container.instance(ObjectMapper.class).get(), types);
    }
}
