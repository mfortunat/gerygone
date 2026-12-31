package io.github.mfortunat.gerygone.quarkus3;

import io.quarkus.runtime.annotations.ConfigPhase;
import io.quarkus.runtime.annotations.ConfigRoot;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

/** Settings under {@code gerygone}. */
@ConfigMapping(prefix = "gerygone")
@ConfigRoot(phase = ConfigPhase.RUN_TIME)
public interface GerygoneConfig {

    /** Let everything through and only report violations, for measuring before enforcing. */
    @WithDefault("false")
    boolean reportOnly();
}
