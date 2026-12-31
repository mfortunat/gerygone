package io.github.mfortunat.gerygone.engine;

import io.github.mfortunat.gerygone.Violation;

/** Raised by the engine and translated by each adapter into a Jackson exception. */
public final class RejectedException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    private final transient Violation violation;

    RejectedException(Violation violation) {
        super(describe(violation), null, false, false);
        this.violation = violation;
    }

    public Violation violation() {
        return violation;
    }

    private static String describe(Violation v) {
        return "%s rejected by %s at '%s'".formatted(v.key() ? "Key" : "Value", v.check(), v.path());
    }
}
