package io.github.mfortunat.gerygone;

/** The checks that Gerygone knows. Each one has a matching {@link io.github.mfortunat.gerygone.spi.TextCheck}. */
public enum Check {
    /** Zero-width, bidirectional and other invisible characters, except where emoji and scripts need them. */
    HIDDEN_CHARS,
    /** Control characters other than tab and line breaks, and malformed Unicode. */
    CONTROL_CHARS,
    /** Map or tree keys that start with {@code $}. Values are not examined. */
    MONGO_OPERATORS,
    /** Line breaks, for fields that hold a single line. */
    LINE_BREAKS,
    /** Characters that imitate others. For identifiers, not free text. Needs {@code gerygone-unicode}. */
    LOOKALIKES,
    /** HTML markup. Needs {@code gerygone-html}. */
    HTML,
    /**
     * Text shaped like SQL injection. <strong>Experimental:</strong> it misses attacks and flags harmless text.
     * It never replaces parameterised queries.
     */
    SQL
}
