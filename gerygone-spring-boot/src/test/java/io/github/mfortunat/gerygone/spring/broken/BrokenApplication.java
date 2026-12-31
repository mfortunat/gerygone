package io.github.mfortunat.gerygone.spring.broken;

import io.github.mfortunat.gerygone.Unsanitised;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class BrokenApplication {

    /** Only a field is annotated, which is the harder case to find. */
    public record Broken(@Unsanitised(reason = "") String text) {}
}
