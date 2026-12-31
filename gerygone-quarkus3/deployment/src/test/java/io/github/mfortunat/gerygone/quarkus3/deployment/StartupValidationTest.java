package io.github.mfortunat.gerygone.quarkus3.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfortunat.gerygone.Unsanitised;
import io.quarkus.test.QuarkusExtensionTest;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

class StartupValidationTest {

    public record Broken(@Unsanitised(reason = "") String text) {}

    @RegisterExtension
    static final QuarkusExtensionTest APP = new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClass(Broken.class))
            .assertException(thrown -> assertThat(thrown).hasStackTraceContaining("needs a reason"));

    @Test
    void stopsTheApplicationOnAMistake() {
        Assertions.fail("The application should not have started");
    }
}
