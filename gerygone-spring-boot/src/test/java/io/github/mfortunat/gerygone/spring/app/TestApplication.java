package io.github.mfortunat.gerygone.spring.app;

import io.github.mfortunat.gerygone.Action;
import io.github.mfortunat.gerygone.Check;
import io.github.mfortunat.gerygone.Sanitised;
import io.github.mfortunat.gerygone.Unsanitised;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@SpringBootApplication
@RestController
public class TestApplication {

    @Sanitised
    public record Request(
            String name,
            @Sanitised(checks = Check.HTML, onViolation = Action.CLEAN) String comment,
            @Unsanitised(reason = "hashed, never rendered") String password,
            List<Line> lines,
            Map<String, Object> metadata) {}

    public record Line(String text) {}

    @PostMapping("/requests")
    Request echo(@RequestBody Request request) {
        return request;
    }
}
