package io.github.mfortunat.gerygone;

/** What happens when a check finds a violation. */
public enum Action {
    /** Stop reading the payload and fail the request. */
    REJECT,
    /** Replace the value with a cleaned one. Map keys are rejected instead, because two keys could collapse into one. */
    CLEAN,
    /** Leave the value unchanged and tell the {@link ViolationListener}s. */
    REPORT
}
