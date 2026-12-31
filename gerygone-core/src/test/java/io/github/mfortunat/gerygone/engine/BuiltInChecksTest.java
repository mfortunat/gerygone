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
        "\u0645\u200C\u200C\u200C", // a run of joiners
        "\u1780\u200B\u200B\u200B\u1781", // a run of zero-width spaces, even in Khmer
        "\u0915\u200B\u0916", // zero-width space in Devanagari, which puts spaces between words
        "\u17B4\u200B", // zero-width space beside an invisible Khmer vowel
        "\u1780\u200B\u200B\u1781", // two zero-width spaces
        "\uD83C\uDFF4\uDB40\uDC68\uDB40\uDC69\uDB40\uDC64\uDB40\uDC65\uDB40\uDC7F", // "hide" spelled as a flag
        "\uD83C\uDFF4\uDB40\uDC75\uDB40\uDC73\uDB40\uDC74\uDB40\uDC78\uDB40\uDC7F", // flag of Texas
        "\u845B\uDB40\uDD00\uDB40\uDD01", // two selectors on one ideograph
        "\u845B\uDB40\uDD43", // a selector that ideographs do not use
        "\u1820\u180B\u180C", // two Mongolian selectors
        "\u05D0\u200E\u200F", // two direction marks
        "\u0645\u200C\u200D", // two joiners
        "\u00E9\uFE00", "\u6F22\uFE05", // selectors with no standard variant
        "1\uFE0E", "1\uFE0F", // digits with an emoji selector but no keycap
        "\u2764\uFE0F\uFE0F", // two emoji selectors
        "a\uFFF0b", "a\uD82F\uDCA0b", "a\uD80D\uDC30b" // unassigned, shorthand and hieroglyph controls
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
        "\uD83C\uDDEE\uD83C\uDDF9", // flag of Italy
        "\u1780\u17C4\u17C7\u200B\u1791\u17BD\u1782", // Khmer with a word boundary
        "\u1019\u103C\u1014\u103A\u200B\u1019\u102C", // Burmese
        "\u0E44\u0E17\u0E22\u200B\u0E44\u0E17\u0E22", // Thai
        "\u0EAA\u0EB0\u200B\u0EA7\u0EB2", // Lao
        "\u1780 \u200B\u1781", // Khmer with a space as well
        "\uD83C\uDFF4\uDB40\uDC67\uDB40\uDC62\uDB40\uDC65\uDB40\uDC6E\uDB40\uDC67\uDB40\uDC7F", // flag of England
        "\uD83C\uDFF4\uDB40\uDC67\uDB40\uDC62\uDB40\uDC77\uDB40\uDC6C\uDB40\uDC73\uDB40\uDC7F", // flag of Wales
        "\uD83C\uDFF3\uFE0F\u200D\uD83C\uDF08", // rainbow flag
        "\u1820\u180B", "\u2229\uFE00", "\u3001\uFE01", "\u1000\uFE00" // standard variants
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
        "\") or (\"a\"=\"a", "' OR name IS NOT NULL", "' OR 5 BETWEEN 1 AND 9", "' OR name LIKE CONCAT(0x25)",
        "' OR a IS DISTINCT FROM b"
    })
    void findsCommonSqlInjections(String text) {
        assertThat(sql.violates(text)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "O'Brien", "Please select a delivery slot", "Drop me a line when you can", "Call me on Monday",
        "Can you update my address?", "Tom; Jerry", "well -- almost", "Black and white = classic",
        "The union selected a new leader", "Rock 'n' roll and blues", "It's 5 o'clock; create a reminder",
        "She said 'yes' and left", "I need sleep (a lot)", "Either 1 or 2 is fine",
        "\"natural\" and plastic is not", "the 'hippies' and other folks like me", "'yes' or something between the two"
    })
    void leavesOrdinarySentencesAlone(String text) {
        assertThat(sql.violates(text)).isFalse();
    }

    @Test
    void stayFastOnHostileText() {
        int n = 1_000_000;
        var hostile = List.of("'".repeat(n), "/*".repeat(n / 2), "' or ".repeat(n / 5), " ".repeat(n), "or 1 ".repeat(n / 5),
                "\u200D".repeat(n), "\u0301\u200D".repeat(n / 2), "\u200F".repeat(n), "\uDB40\uDC41".repeat(n / 2),
                "\n".repeat(n), "union ".repeat(n / 6), "; ".repeat(n / 2), "' or a".repeat(n / 6),
                "\u200B".repeat(n), "\u1780\u200B".repeat(n / 2), "' or a like b".repeat(n / 13),
                "' or " + " like abcdefghijklmnopqrstuvwxyz".repeat(n / 32));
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
