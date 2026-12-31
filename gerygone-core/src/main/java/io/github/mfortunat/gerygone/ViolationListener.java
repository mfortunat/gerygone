package io.github.mfortunat.gerygone;

/** Receives every violation, whatever the action. Called on the request thread, so it must be fast and must not throw. */
@FunctionalInterface
public interface ViolationListener {
    void onViolation(Violation violation);
}
