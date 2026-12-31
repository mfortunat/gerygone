package io.github.mfortunat.gerygone.jackson2;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import io.github.mfortunat.gerygone.Violation;

/**
 * The payload broke a policy. Spring and Quarkus answer it with 400 Bad Request, like any other binding error. The
 * message names the check and the path, never the offending text.
 */
public final class RejectedValueException extends MismatchedInputException {
    private static final long serialVersionUID = 1L;

    private final transient Violation violation;

    RejectedValueException(JsonParser parser, String message, Violation violation) {
        super(parser, message);
        this.violation = violation;
    }

    public Violation violation() {
        return violation;
    }
}
