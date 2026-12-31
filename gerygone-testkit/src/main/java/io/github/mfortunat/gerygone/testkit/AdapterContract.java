package io.github.mfortunat.gerygone.testkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfortunat.gerygone.Action;
import io.github.mfortunat.gerygone.GerygoneConfigurationException;
import io.github.mfortunat.gerygone.Violation;
import io.github.mfortunat.gerygone.ViolationListener;
import io.github.mfortunat.gerygone.testkit.Payloads.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** What every Jackson adapter must do. Each adapter runs these same tests, so their behaviour cannot drift apart. */
public abstract class AdapterContract {

    /** A mapper with the module installed. */
    public interface Reader {
        <T> T read(String json, Class<T> type) throws Exception;

        void validate(Class<?> type);
    }

    protected abstract Reader reader(boolean reportOnly, List<ViolationListener> listeners);

    /** The violation carried by the adapter's exception, or null for any other exception. */
    protected abstract Violation violationOf(Throwable thrown);

    private final List<Violation> seen = new ArrayList<>();
    private final Reader reader = reader(false, List.of(seen::add));

    private void assertRejected(String json, Class<?> type, String check, String path, boolean key) {
        assertThatThrownBy(() -> reader.read(json, type)).satisfies(thrown -> {
            assertThat(violationOf(thrown)).isEqualTo(new Violation(check, Action.REJECT, path, key));
        });
    }

    // --- Realistic policies

    @Test
    void acceptsAnOrdinaryPayload() throws Exception {
        var read = reader.read("""
                {"text": "O'Brien \\n & sons", "free": {"a.b": [1, true, null, "x"]}, "list": ["\uD83D\uDC68\u200D\uD83D\uDC69"]}""",
                Defaults.class);
        assertThat(read.text()).isEqualTo("O'Brien \n & sons");
        assertThat(read.list()).containsExactly("\uD83D\uDC68\u200D\uD83D\uDC69");
        assertThat(seen).isEmpty();
    }

    @Test
    void defaultsRejectOperatorsHiddenAndControlCharacters() {
        assertRejected("{\"free\": {\"password\": {\"$ne\": null}}}", Defaults.class, "MONGO_OPERATORS", "/free/password", true);
        assertRejected("{\"text\": \"ad\\u200bmin\"}", Defaults.class, "HIDDEN_CHARS", "/text", false);
        assertRejected("{\"list\": [\"ok\", \"a\\u0000b\"]}", Defaults.class, "CONTROL_CHARS", "/list/1", false);
        assertRejected("{\"free\": {\"a\\u200bb\": 1}}", Defaults.class, "HIDDEN_CHARS", "/free", true);
    }

    @Test
    void rejectionNeverRepeatsTheText() {
        assertThatThrownBy(() -> reader.read("{\"text\": \"s3cret\\u0000\"}", Defaults.class))
                .satisfies(thrown -> assertThat(thrown.toString()).contains("CONTROL_CHARS").doesNotContain("s3cret"));
        assertThatThrownBy(() -> reader.read("{\"free\": {\"$s3cret\": 1}}", Defaults.class))
                .satisfies(thrown -> assertThat(thrown.toString()).contains("MONGO").doesNotContain("s3cret"));
    }

    @Test
    void eachFieldFollowsItsOwnPolicy() throws Exception {
        var read = reader.read("""
                {"username": "massimo", "comment": "<b>hi</b><script>x</script>", "title": "one", "search": "please select",
                 "password": "<\\u200b\\n' OR 1=1 --"}""", Comment.class);
        assertThat(read.comment()).isEqualTo("<b>hi</b>");
        assertThat(read.password()).isEqualTo("<\u200B\n' OR 1=1 --");
        assertRejected("{\"username\": \"p\u0430ypal\"}", Comment.class, "LOOKALIKES", "/username", false);
        assertRejected("{\"title\": \"a\\nb\"}", Comment.class, "LINE_BREAKS", "/title", false);
        assertRejected("{\"search\": \"' OR 1=1 --\"}", Comment.class, "SQL", "/search", false);
    }

    @Test
    void cleanStillRejectsKeys() throws Exception {
        assertThat(reader.read("{\"text\": \"ad\\u200bmin\"}", CleanDefaults.class).text()).isEqualTo("admin");
        assertThat(seen).containsExactly(new Violation("HIDDEN_CHARS", Action.CLEAN, "/text", false));
        assertRejected("{\"free\": {\"$gt\": 1}}", CleanDefaults.class, "MONGO_OPERATORS", "/free", true);
    }

    @Test
    void reportOnlyChangesNothingAndTellsOnce() throws Exception {
        var events = new ArrayList<Violation>();
        var reporting = reader(true, List.of(events::add));
        var read = reporting.read("{\"text\": \"a\\u200b\", \"free\": {\"$ne\": \"b\\u200b\"}}", CleanDefaults.class);
        assertThat(read).isEqualTo(new CleanDefaults("a\u200B", Map.of("$ne", "b\u200B")));
        assertThat(events).containsExactly(
                new Violation("HIDDEN_CHARS", Action.REPORT, "/text", false),
                new Violation("MONGO_OPERATORS", Action.REPORT, "/free", true),
                new Violation("HIDDEN_CHARS", Action.REPORT, "/free/$ne", false));
    }

    // --- Coverage

    @Test
    void coversEveryPlaceTextCanLand() throws Exception {
        var read = reader.read("""
                {"text": "a!", "list": ["a!"], "array": ["a!"], "chars": "a!", "builder": "a!", "any": "a!",
                 "map": {"k": "a!"}, "free": {"k": ["a!", {"k": "a!"}]}, "optional": "a!",
                 "nested": {"text": "a!", "children": [{"text": "a!", "children": [{"text": "a!"}]}]},
                 "nestedList": [{"text": "a!"}], "nestedMap": {"k": {"text": "a!"}},
                 "plain": {"text": "a!", "viaSetter": "a!"}, "email": "a!", "colour": "RED", "number": 7}""", Everything.class);
        assertThat(read.text()).isEqualTo("a");
        assertThat(read.list()).containsExactly("a");
        assertThat(read.array()).containsExactly("a");
        assertThat(read.chars()).containsExactly('a');
        assertThat(read.builder().toString()).isEqualTo("a");
        assertThat(read.any()).isEqualTo("a");
        assertThat(read.map()).containsEntry("k", "a");
        assertThat(read.free()).containsEntry("k", List.of("a", Map.of("k", "a")));
        assertThat(read.optional()).contains("a");
        assertThat(read.nested().children().getFirst().children().getFirst().text()).isEqualTo("a");
        assertThat(read.nestedList().getFirst().text()).isEqualTo("a");
        assertThat(read.nestedMap().get("k").text()).isEqualTo("a");
        assertThat(read.plain().text).isEqualTo("a");
        assertThat(read.plain().getViaSetter()).isEqualTo("a");
        assertThat(read.email().value()).isEqualTo("a");
        assertThat(read.colour()).isEqualTo(Colour.RED);
        assertThat(read.number()).isEqualTo(7);
    }

    @Test
    void leavesUnannotatedClassesAlone() throws Exception {
        assertThat(reader.read("{\"text\": \"a!\\u0000\"}", Nested.class).text()).isEqualTo("a!\u0000");
    }

    @Test
    void coversRootArraysAndSubclasses() throws Exception {
        assertThat(reader.read("[{\"text\": \"a!\"}, {\"text\": \"b!\"}]", Inner[].class)).extracting(Inner::text).containsExactly("a", "b");
        var dog = reader.read("{\"name\": \"a!\", \"trick\": \"b!\"}", Dog.class);
        assertThat(dog.name + dog.trick).isEqualTo("ab");
    }

    // --- Overlapping policies

    @Test
    void policiesStartAndEndWithTheirField() throws Exception {
        var read = reader.read("""
                {"before": "a!", "raw": "a!", "rawNested": {"text": "a!", "children": [{"text": "a!"}]},
                 "rawTree": [{"k": {"k": "a!"}}], "strict": "a",
                 "innerInRaw": {"text": "a!", "raw": "a!"},
                 "inner": {"text": "a!", "raw": "a!", "next": {"raw": "a!", "text": "a!", "last": "a!"}, "last": "a!"},
                 "after": "a!"}""", Outer.class);
        assertThat(read).isEqualTo(new Outer("a", "a!", new Nested("a!", List.of(new Nested("a!", null))),
                List.of(Map.of("k", Map.of("k", "a!"))), "a", new Inner("a", "a!", null, null),
                new Inner("a", "a!", new Inner("a", "a!", null, "a"), "a"), "a"));
        assertRejected("{\"strict\": \"a!\"}", Outer.class, "shout", "/strict", false);
    }

    @Test
    void fieldPolicyWorksWithoutAClassPolicy() throws Exception {
        assertThat(reader.read("{\"free\": \"a!\", \"clean\": \"a!\"}", OnlyFieldPolicy.class)).isEqualTo(new OnlyFieldPolicy("a!", "a"));
    }

    @Test
    void ignoredPropertiesDoNotDisturbTheOnesThatFollow() throws Exception {
        var read = reader.read("""
                {"raw": "a!", "x": {"y": [{"raw": "z!"}]}, "text": "a!", "w": [[]], "last": "a!"}""", Inner.class);
        assertThat(read).isEqualTo(new Inner("a", "a!", null, "a"));
    }

    // --- Names

    @ParameterizedTest
    @ValueSource(strings = {"secret-key", "secret", "sk"})
    void policiesFollowRenamesAndAliases(String name) throws Exception {
        var read = reader.read("{\"%s\": \"a!\", \"text\": \"a!\"}".formatted(name), Renamed.class);
        assertThat(read.key).isEqualTo("a!");
        assertThat(read.text).isEqualTo("a");
    }

    @Test
    void policiesFollowCaseInsensitiveNames() throws Exception {
        var read = reader.read("{\"PassWord\": \"a!\", \"TEXT\": \"a!\"}", AnyCase.class);
        assertThat(read.password).isEqualTo("a!");
        assertThat(read.text).isEqualTo("a");
    }

    @Test
    void declaredNamesAreNotTreatedAsData() throws Exception {
        assertThat(reader.read("{\"child\": {\"$ref\": \"x\"}, \"$ref\": \"y\"}", DollarName.class).child.ref).isEqualTo("x");
    }

    @Test
    void anySetterNamesAreData() throws Exception {
        assertThat(reader.read("{\"text\": \"a\", \"more\": \"b\"}", Extras.class).extras()).containsEntry("more", "b");
        assertThatThrownBy(() -> reader.read("{\"text\": \"a\", \"$where\": \"b\"}", Extras.class))
                .satisfies(thrown -> assertThat(violationOf(thrown).check()).isEqualTo("MONGO_OPERATORS"));
    }

    // --- Polymorphism

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"title\":\"a!\",\"shape\":{\"type\":\"circle\",\"label\":\"a!\",\"parts\":[{\"text\":\"a!\"}]},\"after\":\"a!\"}",
        "{\"title\":\"a!\",\"shape\":{\"label\":\"a!\",\"parts\":[{\"text\":\"a!\"}],\"type\":\"circle\"},\"after\":\"a!\"}",
        "{\"title\":\"a!\",\"shape\":{\"label\":\"a!\",\"type\":\"circle\",\"parts\":[{\"text\":\"a!\"}]},\"after\":\"a!\"}"
    })
    void unannotatedSubtypesInheritWhereverTheTypeIdIs(String json) throws Exception {
        assertThat(reader.read(json, Drawing.class))
                .isEqualTo(new Drawing("a", new Circle("a", List.of(new Nested("a", null))), "a"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"shape\":{\"type\":\"square\",\"raw\":\"a!\",\"label\":\"a\"},\"after\":\"a!\"}",
        "{\"shape\":{\"raw\":\"a!\",\"label\":\"a\",\"type\":\"square\"},\"after\":\"a!\"}",
        "{\"shape\":{\"raw\":\"a!\",\"type\":\"square\",\"label\":\"a\"},\"after\":\"a!\"}",
        "{\"shape\":{\"label\":\"a\",\"type\":\"square\",\"raw\":\"a!\"},\"after\":\"a!\"}"
    })
    void annotatedSubtypesKeepTheirFieldPoliciesWhereverTheTypeIdIs(String json) throws Exception {
        assertThat(reader.read(json, Drawing.class)).isEqualTo(new Drawing(null, new Square("a!", "a", null), "a"));
        var bad = json.replace("\"label\":\"a\"", "\"label\":\"a!\"");
        assertThatThrownBy(() -> reader.read(bad, Drawing.class))
                .satisfies(thrown -> assertThat(violationOf(thrown).check()).isEqualTo("shout"));
    }

    @Test
    void nestedLateTypeIds() throws Exception {
        var read = reader.read("""
                {"shape": {"inside": {"raw": "a!", "inside": {"label": "a", "type": "circle"}, "type": "square"},
                 "raw": "a!", "type": "square", "label": "a"}, "after": "a!"}""", Drawing.class);
        assertThat(read).isEqualTo(new Drawing(null,
                new Square("a!", "a", new Square("a!", null, new Circle("a", null))), "a"));
        assertThatThrownBy(() -> reader.read("""
                {"shape": {"inside": {"inside": {"label": "a!", "type": "circle"}, "type": "square"}, "type": "square"}}""",
                Drawing.class)).satisfies(thrown -> assertThat(violationOf(thrown).check()).isEqualTo("shout"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"type\":\"open\",\"$x\":1}", "{\"$x\":1,\"type\":\"open\"}", "{\"text\":\"a\",\"$x\":1,\"type\":\"open\"}"
    })
    void firstNameAfterATypeIdIsChecked(String json) throws Exception {
        assertThat(reader.read("{\"type\":\"open\",\"x\":1}", Root.class)).isInstanceOf(Open.class);
        assertThatThrownBy(() -> reader.read(json, Root.class))
                .satisfies(thrown -> assertThat(violationOf(thrown).check()).isEqualTo("MONGO_OPERATORS"));
    }

    // --- Mistakes are found by validation, and otherwise fail the first read

    @ParameterizedTest
    @ValueSource(classes = {
        CleansSql.class, NoChecks.class, UnknownCheck.class, BlankReason.class, Both.class, AnnotatedEnum.class,
        HoldsUnwrapped.class, HasExternalType.class
    })
    void refusesWhatItCannotHonour(Class<?> type) {
        assertThatThrownBy(() -> reader.validate(type)).isInstanceOf(GerygoneConfigurationException.class);
        var json = type == AnnotatedEnum.class ? "\"A\"" : "{\"inner\": {\"text\": \"a\"}, \"text\": \"a\"}";
        assertThatThrownBy(() -> reader.read(json, type)).satisfies(thrown -> assertThat(violationOf(thrown)).isNull());
    }

    @Test
    void refusesFieldPoliciesOnShapesWithoutNames() {
        assertThatThrownBy(() -> reader.read("[\"a\", \"b\"]", Positional.class)).hasMessageContaining("JSON object");
        assertThatThrownBy(() -> reader.read("{\"raw\": \"a\"}", DelegatingWithFieldPolicy.class)).hasMessageContaining("delegating");
    }

    @Test
    void unsupportedConstructsAreFineOutsideAPolicy() throws Exception {
        assertThat(reader.read("{\"inner\": {\"text\": \"a!\"}}", UnsanitisedHoldsUnwrapped.class).inner().text).isEqualTo("a!");
    }

    @ParameterizedTest
    @ValueSource(classes = {
        Defaults.class, Comment.class, Everything.class, Outer.class, Renamed.class, AnyCase.class, DollarName.class,
        Extras.class, Drawing.class, Dog.class, OnlyFieldPolicy.class
    })
    void validationAcceptsWhatWorks(Class<?> type) {
        assertThatCode(() -> reader.validate(type)).doesNotThrowAnyException();
    }

    @Test
    void deepNestingStaysCheap() throws Exception {
        int depth = 400;
        var json = "{\"text\":\"a!\",\"next\":".repeat(depth) + "null" + ",\"last\":\"a!\"}".repeat(depth);
        var read = reader.read(json, Inner.class);
        for (int i = 0; i < depth; i++, read = read.next()) {
            assertThat(read.text() + read.last()).isEqualTo("aa");
        }
    }
}
