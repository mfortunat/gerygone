package io.github.mfortunat.gerygone;

/** An annotation that cannot be honoured, such as {@link Action#CLEAN} on a check that cannot clean. */
public class GerygoneConfigurationException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public GerygoneConfigurationException(String message) {
        super(message);
    }

    public GerygoneConfigurationException(String message, Throwable cause) {
        super(message, cause);
    }
}
