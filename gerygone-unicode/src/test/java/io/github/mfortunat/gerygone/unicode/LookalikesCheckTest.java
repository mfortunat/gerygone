package io.github.mfortunat.gerygone.unicode;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LookalikesCheckTest {

    private final LookalikesCheck check = new LookalikesCheck();

    @ParameterizedTest
    @ValueSource(strings = {
        "p\u0430ypal", // Cyrillic a
        "g\u03BF\u03BFgle", // Greek omicron
        "\uFF50\uFF41\uFF59\uFF50\uFF41\uFF4C", // full width
        "\uD835\uDC29\uD835\uDC1A\uD835\uDC32", // mathematical bold
        "\uFF1Cscript\uFF1E"
    })
    void findsImitations(String text) {
        assertThat(check.violates(text)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "massimo_42", "Zo\u00EB", "Bj\u00F6rk", "\u041C\u043E\u0441\u043A\u0432\u0430", "\u6771\u4EACTower",
        "\u5C71\u7530\u592A\u90CE", "\uAE40\uBBFC\uC900", "\u0645\u062D\u0645\u062F"
    })
    void acceptsNamesInOneScript(String text) {
        assertThat(check.violates(text)).isFalse();
    }

    /** A documented limit. If this starts to fail, update the README. */
    @Test
    void missesWordsWrittenEntirelyInAnotherScript() {
        assertThat(check.violates("\u0430\u0440\u0440\u04CF\u0435")).isFalse();
    }
}
