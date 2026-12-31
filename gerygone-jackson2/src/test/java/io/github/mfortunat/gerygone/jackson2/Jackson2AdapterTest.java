package io.github.mfortunat.gerygone.jackson2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.annotation.JsonPOJOBuilder;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jdk8.Jdk8Module;
import io.github.mfortunat.gerygone.GerygoneConfigurationException;
import io.github.mfortunat.gerygone.Sanitised;
import io.github.mfortunat.gerygone.Unsanitised;
import io.github.mfortunat.gerygone.Violation;
import io.github.mfortunat.gerygone.ViolationListener;
import io.github.mfortunat.gerygone.testkit.AdapterContract;
import io.github.mfortunat.gerygone.testkit.Payloads.Inner;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

class Jackson2AdapterTest extends AdapterContract {

    @Override
    protected Reader reader(boolean reportOnly, List<ViolationListener> listeners) {
        var module = new GerygoneModule(reportOnly, listeners);
        var mapper = JsonMapper.builder().addModules(new Jdk8Module(), module)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();
        return new Reader() {
            @Override
            public <T> T read(String json, Class<T> type) throws java.io.IOException {
                return mapper.readValue(json, type);
            }

            @Override
            public void validate(Class<?> type) {
                module.validate(mapper, List.of(type));
            }
        };
    }

    @Override
    protected Violation violationOf(Throwable thrown) {
        return thrown instanceof RejectedValueException rejected ? rejected.violation() : null;
    }

    private final JsonMapper mapper = JsonMapper.builder().addModule(new GerygoneModule()).build();

    @Sanitised(checks = {}, custom = "shout")
    record Tree(JsonNode tree) {}

    @Test
    void coversTrees() throws java.io.IOException {
        assertThatThrownBy(() -> mapper.readValue("{\"tree\": {\"a\": [\"b!\"]}}", Tree.class)).isInstanceOf(RejectedValueException.class);
        assertThatThrownBy(() -> mapper.readValue("{\"tree\": {\"a!\": 1}}", Tree.class)).isInstanceOf(RejectedValueException.class);
        assertThat(mapper.readValue("{\"tree\": {\"a\": [\"b\"]}}", Tree.class).tree().toString()).isEqualTo("{\"a\":[\"b\"]}");
    }

    @JsonDeserialize(builder = Built.Builder.class)
    record Built(String text) {
        @JsonPOJOBuilder
        @Sanitised(checks = {}, custom = "shout")
        static class Builder {
            private String text;

            Builder withText(String value) {
                text = value;
                return this;
            }

            Built build() {
                return new Built(text);
            }
        }
    }

    @JsonDeserialize(builder = WronglyAnnotated.Builder.class)
    record WronglyAnnotated(@Unsanitised(reason = "test") String text) {
        @JsonPOJOBuilder
        static class Builder {
            Builder withText(String value) {
                return this;
            }

            WronglyAnnotated build() {
                return new WronglyAnnotated("");
            }
        }
    }

    @Test
    void readsPoliciesFromBuilders() throws java.io.IOException {
        assertThat(mapper.readValue("{\"text\": \"a\"}", Built.class).text()).isEqualTo("a");
        assertThatThrownBy(() -> mapper.readValue("{\"text\": \"a!\"}", Built.class)).isInstanceOf(RejectedValueException.class);
        assertThatThrownBy(() -> mapper.readValue("{\"text\": \"a\"}", WronglyAnnotated.class)).hasMessageContaining("on the builder");
        assertThatThrownBy(() -> new GerygoneModule().validate(mapper, List.of(WronglyAnnotated.class)))
                .isInstanceOf(GerygoneConfigurationException.class);
    }

    static class TreeReader extends StdDeserializer<Object> {
        TreeReader() {
            super(Object.class);
        }

        @Override
        public Object deserialize(JsonParser parser, DeserializationContext context) throws java.io.IOException {
            JsonNode node = parser.readValueAsTree();
            return node.toString();
        }
    }

    @Sanitised(checks = {}, custom = "shout")
    record Custom(@JsonDeserialize(using = TreeReader.class) Object value) {}

    @Test
    void coversCustomDeserialisersThatReadTrees() throws java.io.IOException {
        assertThatThrownBy(() -> mapper.readValue("{\"value\": [\"a!\"]}", Custom.class)).isInstanceOf(RejectedValueException.class);
    }

    @Test
    void coversUpdates() throws java.io.IOException {
        var target = new io.github.mfortunat.gerygone.testkit.Payloads.Renamed();
        mapper.readerForUpdating(target).readValue("{\"text\": \"a!\"}");
        assertThat(target.text).isEqualTo("a");
        assertThat(mapper.readerFor(Inner.class).<Inner>readValues("{\"text\":\"a!\"} {\"text\":\"b!\"}").readAll())
                .extracting(Inner::text).containsExactly("a", "b");
    }

    /**
     * A new Jackson version can add a way to move forward or to read text. This fails when it does, so that the parser is
     * reviewed instead of letting text through.
     */
    @Test
    void everyReadingMethodIsReviewed() {
        var reviewed = Set.of(
                // Implemented on top of nextToken and getText
                "nextTextValue", "nextIntValue", "nextLongValue", "nextBooleanValue",
                // Checked when the name is reached
                "currentName",
                // Not text, or deliberately unchecked: see SanitisingParser
                "getCurrentName", "getTextCharacters", "getTextLength", "getTextOffset", "overrideCurrentName",
                // Implemented by the codec, which reads from this parser
                "readValueAs", "readValuesAs", "readValueAsTree");
        var own = new TreeSet<String>();
        for (var method : SanitisingParser.class.getDeclaredMethods()) {
            own.add(method.getName());
        }
        var unknown = new TreeSet<String>();
        Arrays.stream(JsonParser.class.getMethods())
                .map(java.lang.reflect.Method::getName)
                .filter(name -> name.matches("next.*|skip.*|.*[cC]urrentName|.*(String|Text).*|readValue.*"))
                .filter(name -> !own.contains(name) && !reviewed.contains(name) && !name.equals("toString"))
                .forEach(unknown::add);
        assertThat(unknown).isEmpty();
    }
}
