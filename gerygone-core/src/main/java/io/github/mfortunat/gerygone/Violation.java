package io.github.mfortunat.gerygone;

/**
 * A finding. It never holds the offending text, so that logging it can neither leak a secret nor forge a log line.
 *
 * @param check  id of the check that failed
 * @param action what was done about it
 * @param path   JSON pointer to the value, or to the object holding the key
 * @param key    whether the text was an object key instead of a value
 */
public record Violation(String check, Action action, String path, boolean key) {}
