package io.github.mfortunat.gerygone;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;

/** Logs violations as warnings, through the platform logger. */
public final class LoggingViolationListener implements ViolationListener {

    private static final Logger LOG = System.getLogger("io.github.mfortunat.gerygone");

    @Override
    public void onViolation(Violation violation) {
        LOG.log(Level.WARNING, "Gerygone {0}: {1} found by {2} at ''{3}''",
                violation.action(), violation.key() ? "key" : "value", violation.check(), violation.path());
    }
}
