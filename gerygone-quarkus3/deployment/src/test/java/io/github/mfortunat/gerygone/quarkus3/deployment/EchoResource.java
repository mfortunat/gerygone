package io.github.mfortunat.gerygone.quarkus3.deployment;

import io.github.mfortunat.gerygone.Action;
import io.github.mfortunat.gerygone.Check;
import io.github.mfortunat.gerygone.Sanitised;
import io.github.mfortunat.gerygone.Unsanitised;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import java.util.List;
import java.util.Map;

@Path("/")
public class EchoResource {

    @Sanitised
    public record Request(
            String name,
            @Sanitised(checks = Check.HTML, onViolation = Action.CLEAN) String comment,
            @Unsanitised(reason = "hashed, never rendered") String password,
            List<Line> lines,
            Map<String, Object> metadata) {}

    public record Line(String text) {}

    @Sanitised
    public record Small(String text, @Unsanitised(reason = "test") String raw, Line line) {}

    @Sanitised
    public record Tiny(String text) {}

    @Sanitised
    public static class Bean {
        private String text;
        @Unsanitised(reason = "test")
        private String raw;
        private Line line;

        public String getText() {
            return text;
        }

        public void setText(String text) {
            this.text = text;
        }

        public String getRaw() {
            return raw;
        }

        public void setRaw(String raw) {
            this.raw = raw;
        }

        public Line getLine() {
            return line;
        }

        public void setLine(Line line) {
            this.line = line;
        }
    }

    @POST
    @Path("requests")
    public Request echo(Request request) {
        return request;
    }

    @POST
    @Path("small")
    public Small echo(Small small) {
        return small;
    }

    @POST
    @Path("tiny")
    public Tiny echo(Tiny tiny) {
        return tiny;
    }

    @POST
    @Path("beans")
    public Bean echo(Bean bean) {
        return bean;
    }
}
