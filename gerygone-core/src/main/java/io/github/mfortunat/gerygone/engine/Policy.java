package io.github.mfortunat.gerygone.engine;

import io.github.mfortunat.gerygone.Action;
import io.github.mfortunat.gerygone.spi.TextCheck;
import java.util.List;

/** Checks plus the action to take. */
public record Policy(List<TextCheck> checks, Action action) {

    /** Checks nothing. */
    public static final Policy NONE = new Policy(List.of(), Action.REPORT);

    public Policy {
        checks = List.copyOf(checks);
    }

    public boolean isEmpty() {
        return checks.isEmpty();
    }
}
