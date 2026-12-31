package io.github.mfortunat.gerygone.engine;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfortunat.gerygone.engine.BuiltInChecks.ControlCharsCheck;
import io.github.mfortunat.gerygone.engine.BuiltInChecks.LineBreaksCheck;
import io.github.mfortunat.gerygone.engine.BuiltInChecks.MongoCheck;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BuiltInChecksTest {

    private final HiddenCharsCheck hidden = new HiddenCharsCheck();
    private final ControlCharsCheck control = new ControlCharsCheck();
    private final LineBreaksCheck lines = new LineBreaksCheck();
    private final SqlCheck sql = new SqlCheck();

    @ParameterizedTest
    @ValueSource(strings = {
        "ad\u200Bmin", // zero-width space
        "\uFEFFadmin", // byte order mark
        "a\u202Etxt.exe", // right-to-left override
        "a\u2066b\u2069", // isolates
        "pay\u00ADpal", // soft hyphen
        "ad\u200Dmin", // joiner between Latin letters
        "ad\u200Cmin",
        "a\uFE0Fb", // selector after a letter
        "x\uDB40\uDC41\uDB40\uDC42", // tag characters used to smuggle text
        "\uD83C\uDFF4\uDB40\uDC41", // a flag with an unterminated tag
        "name\u200F", // direction mark without right-to-left text
        "\u3164", // Hangul filler
        "\u0645\u200C\u200C\u200C" // a run of joiners
    })
    void findsHiddenCharacters(String text) {
        assertThat(hidden.violates(text)).isTrue();
        assertThat(hidden.violates(hidden.clean(text))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "O'Brien", "Zo\u00EB Mu\u00F1oz", "\u041C\u043E\u0441\u043A\u0432\u0430", "\u6771\u4EAC", "\uD55C\uAD6D\uC5B4",
        "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67", // family emoji
        "\uD83D\uDC69\uD83C\uDFFD\u200D\uD83D\uDCBB", // woman technologist with skin tone
        "\u2764\uFE0F", "1\uFE0F\u20E3", // heart, keycap
        "\uD83C\uDFF4\uDB40\uDC67\uDB40\uDC62\uDB40\uDC73\uDB40\uDC63\uDB40\uDC74\uDB40\uDC7F", // flag of Scotland
        "\u0645\u06CC\u200C\u062E\u0648\u0627\u0647\u0645", // Persian with a non-joiner
        "\u0915\u094D\u200D\u0937", // Devanagari with a joiner
        "\u05E9\u05DC\u05D5\u05DD\u200F!", // Hebrew with a direction mark
        "\u845B\uDB40\uDD00", // ideograph with a variation selector
        "\uD83C\uDDEE\uD83C\uDDF9" // flag of Italy
    })
    void acceptsLegitimateText(String text) {
        assertThat(hidden.violates(text)).isFalse();
        assertThat(control.violates(text)).isFalse();
        assertThat(hidden.clean(text)).isSameAs(text);
        assertThat(control.clean(text)).isSameAs(text);
    }

    @Test
    void cleansHiddenCharactersButKeepsNeededOnes() {
        assertThat(hidden.clean("ad\u200Bmin \uD83D\uDC68\u200D\uD83D\uDC69")).isEqualTo("admin \uD83D\uDC68\u200D\uD83D\uDC69");
    }

    @ParameterizedTest
    @ValueSource(strings = {"a\u0000b", "a\u001Bb", "a\u007Fb", "a\u0085b", "a\uD800b", "a\uDC00", "a\uFFFFb"})
    void findsControlCharacters(String text) {
        assertThat(control.violates(text)).isTrue();
        assertThat(control.clean(text)).isIn("ab", "a");
    }

    @Test
    void controlCharactersLeaveLayoutAlone() {
        assertThat(control.violates("one\ttwo\r\nthree")).isFalse();
    }

    @Test
    void lineBreaksBecomeOneSpace() {
        assertThat(lines.clean("ok\r\n\n2026 ERROR forged\u2028x")).isEqualTo("ok 2026 ERROR forged x");
        assertThat(lines.violates("one line\twith a tab")).isFalse();
    }

    @Test
    void mongoLooksAtKeysOnly() {
        var mongo = new MongoCheck();
        assertThat(mongo.violates("$ne")).isTrue();
        assertThat(mongo.violates("price$")).isFalse();
        assertThat(mongo.appliesToValues()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "' OR 1=1 --", "' OR 'a'='a", "' OR 2>1 OR 'x'='", "'||(1)||'", "' OR 'a' LIKE 'a", "1 OR 1 IN (1)",
        "' UNION\nSELECT password FROM users", "admin'--", "admin' #", "x'; DROP TABLE users", "1; DELETE FROM users",
        "' UN/**/ION SEL/**/ECT 1 OR 1=1", "1) OR (1=1", "'/**/OR/**/1=1", "1 AND SLEEP(5)", "'; WAITFOR DELAY '0:0:5'",
        "\") or (\"a\"=\"a"
    })
    void findsCommonSqlInjections(String text) {
        assertThat(sql.violates(text)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "O'Brien", "Please select a delivery slot", "Drop me a line when you can", "Call me on Monday",
        "Can you update my address?", "Tom; Jerry", "well -- almost", "Black and white = classic",
        "The union selected a new leader", "Rock 'n' roll and blues", "It's 5 o'clock; create a reminder",
        "She said 'yes' and left", "I need sleep (a lot)", "Either 1 or 2 is fine"
    })
    void leavesOrdinarySentencesAlone(String text) {
        assertThat(sql.violates(text)).isFalse();
    }

    @Test
    void stayFastOnHostileText() {
        int n = 1_000_000;
        var hostile = List.of("'".repeat(n), "/*".repeat(n / 2), "' or ".repeat(n / 5), " ".repeat(n), "or 1 ".repeat(n / 5),
                "\u200D".repeat(n), "\u0301\u200D".repeat(n / 2), "\u200F".repeat(n), "\uDB40\uDC41".repeat(n / 2),
                "\n".repeat(n), "union ".repeat(n / 6), "; ".repeat(n / 2), "' or a".repeat(n / 6));
        for (var text : hostile) {
            for (var check : BuiltInChecks.all()) {
                Assertions.assertTimeoutPreemptively(Duration.ofSeconds(3), () -> {
                    check.violates(text);
                    if (check.canClean()) {
                        check.clean(text);
                    }
                }, check.id() + " on " + text.substring(0, 6).codePoints().mapToObj(Integer::toHexString).toList());
            }
        }
    }
}
