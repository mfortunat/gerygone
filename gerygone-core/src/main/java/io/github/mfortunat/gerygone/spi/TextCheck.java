package io.github.mfortunat.gerygone.spi;

/**
 * A single check. Implementations are found with {@link java.util.ServiceLoader}, must be thread safe, and must run in
 * time proportional to the length of the text, because the text is chosen by the caller of the API.
 */
public interface TextCheck {

    /** Unique id: the {@link io.github.mfortunat.gerygone.Check} name, or any other name for a custom check. */
    String id();

    /** Whether the text violates this check. */
    boolean violates(String text);

    /** Whether {@link #clean} is supported. */
    default boolean canClean() {
        return false;
    }

    /** Returns text without the violation, or the same text when there is nothing to clean. */
    default String clean(String text) {
        throw new UnsupportedOperationException(id() + " cannot clean");
    }

    /** Whether values are examined. */
    default boolean appliesToValues() {
        return true;
    }

    /** Whether map and tree keys are examined. */
    default boolean appliesToKeys() {
        return true;
    }
}
