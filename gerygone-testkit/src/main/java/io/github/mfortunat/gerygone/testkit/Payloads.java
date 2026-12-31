package io.github.mfortunat.gerygone.testkit;

import static io.github.mfortunat.gerygone.Action.CLEAN;
import static io.github.mfortunat.gerygone.Action.REJECT;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import io.github.mfortunat.gerygone.Check;
import io.github.mfortunat.gerygone.Sanitised;
import io.github.mfortunat.gerygone.Unsanitised;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Request classes for the contract tests. {@code shout} cleans {@code !}, which makes coverage visible. */
@SuppressWarnings("checkstyle:VisibilityModifier")
public interface Payloads {

    // --- Realistic policies

    @Sanitised
    record Defaults(String text, Map<String, Object> free, List<String> list) {}

    @Sanitised
    record Comment(
            @Sanitised(checks = Check.LOOKALIKES) String username,
            @Sanitised(checks = {Check.HTML, Check.HIDDEN_CHARS}, onViolation = CLEAN) String comment,
            @Sanitised(checks = Check.LINE_BREAKS) String title,
            @Sanitised(checks = Check.SQL) String search,
            @Unsanitised(reason = "hashed, never rendered") String password) {}

    @Sanitised(onViolation = CLEAN)
    record CleanDefaults(String text, Map<String, Object> free) {}

    // --- Coverage: everything that holds text loses its exclamation marks

    @Sanitised(checks = {}, custom = "shout", onViolation = CLEAN)
    record Everything(
            String text, List<String> list, String[] array, char[] chars, StringBuilder builder, Object any,
            Map<String, String> map, Map<String, Object> free, Optional<String> optional, Nested nested,
            List<Nested> nestedList, Map<String, Nested> nestedMap, Plain plain, Email email, Colour colour, int number) {}

    record Nested(String text, List<Nested> children) {}

    class Plain {
        public String text;
        private String viaSetter;

        public String getViaSetter() {
            return viaSetter;
        }

        public void setViaSetter(String viaSetter) {
            this.viaSetter = viaSetter;
        }
    }

    record Email(String value) {
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        public Email {}
    }

    enum Colour { RED }

    // --- Overlapping policies

    @Sanitised(checks = {}, custom = "shout", onViolation = CLEAN)
    record Outer(
            String before,
            @Unsanitised(reason = "test") String raw,
            @Unsanitised(reason = "test") Nested rawNested,
            @Unsanitised(reason = "test") List<Map<String, Object>> rawTree,
            @Sanitised(checks = {}, custom = "shout", onViolation = REJECT) String strict,
            @Unsanitised(reason = "test") Inner innerInRaw,
            Inner inner,
            String after) {}

    @Sanitised(checks = {}, custom = "shout", onViolation = CLEAN)
    record Inner(String text, @Unsanitised(reason = "test") String raw, Inner next, String last) {}

    record OnlyFieldPolicy(String free, @Sanitised(checks = {}, custom = "shout", onViolation = CLEAN) String clean) {}

    // --- Names

    @Sanitised(checks = {}, custom = "shout", onViolation = CLEAN)
    class Renamed {
        @JsonProperty("secret-key") @JsonAlias({"secret", "sk"}) @Unsanitised(reason = "test") public String key;
        public String text;
    }

    @Sanitised(checks = {}, custom = "shout", onViolation = CLEAN)
    @JsonFormat(with = JsonFormat.Feature.ACCEPT_CASE_INSENSITIVE_PROPERTIES)
    class AnyCase {
        @Unsanitised(reason = "test") public String password;
        public String text;
    }

    @Sanitised
    class DollarName {
        @JsonProperty("$ref") public String ref;
        public DollarName child;
    }

    @Sanitised
    class Extras {
        public String text;
        private final Map<String, Object> extras = new LinkedHashMap<>();

        @JsonAnySetter
        public void put(String name, Object value) {
            extras.put(name, value);
        }

        public Map<String, Object> extras() {
            return extras;
        }
    }

    // --- Polymorphism: the type id can come after the text it governs

    @Sanitised(checks = {}, custom = "shout", onViolation = CLEAN)
    record Drawing(String title, Shape shape, String after) {}

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
    @JsonSubTypes({
        @JsonSubTypes.Type(value = Circle.class, name = "circle"),
        @JsonSubTypes.Type(value = Square.class, name = "square")
    })
    interface Shape {}

    record Circle(String label, List<Nested> parts) implements Shape {}

    @Sanitised(checks = {}, custom = "shout", onViolation = REJECT)
    record Square(@Unsanitised(reason = "test") String raw, String label, Shape inside) implements Shape {}

    @Sanitised(checks = {}, custom = "shout", onViolation = CLEAN)
    abstract class Animal {
        public String name;
    }

    class Dog extends Animal {
        public String trick;
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
    @JsonSubTypes(@JsonSubTypes.Type(value = Open.class, name = "open"))
    interface Root {}

    @Sanitised
    class Open extends Extras implements Root {}

    // --- Mistakes

    @Sanitised(checks = Check.SQL, onViolation = CLEAN)
    record CleansSql(String text) {}

    @Sanitised(checks = {})
    record NoChecks(String text) {}

    @Sanitised(checks = {}, custom = "nope")
    record UnknownCheck(String text) {}

    @Sanitised
    record BlankReason(@Unsanitised(reason = " ") String text) {}

    @Sanitised
    record Both(@Sanitised @Unsanitised(reason = "test") String text) {}

    @Sanitised
    enum AnnotatedEnum { A }

    class HasUnwrapped {
        @JsonUnwrapped public Plain plain;
        public String text;
    }

    @Sanitised
    record HoldsUnwrapped(HasUnwrapped inner) {}

    record UnsanitisedHoldsUnwrapped(HasUnwrapped inner) {}

    @Sanitised
    class HasExternalType {
        public String kind;

        @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.EXTERNAL_PROPERTY, property = "kind")
        @JsonSubTypes(@JsonSubTypes.Type(value = String.class, name = "text"))
        public Object value;
    }

    @Sanitised
    @JsonFormat(shape = JsonFormat.Shape.ARRAY)
    class Positional {
        @Unsanitised(reason = "test") public String raw;
        public String text;
    }

    class DelegatingWithFieldPolicy {
        @Unsanitised(reason = "test") public String raw;

        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        public DelegatingWithFieldPolicy(Map<String, String> values) {
            raw = values.get("raw");
        }
    }
}
