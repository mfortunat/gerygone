package io.github.mfortunat.gerygone.html;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class HtmlCheckTest {

    private final HtmlCheck check = new HtmlCheck();

    @ParameterizedTest
    @ValueSource(strings = {
        "<script>alert(1)</script>", "<img src=x onerror=alert(1)>", "<b>bold</b>", "a<!-- b -->", "</p>",
        "<svg/onload=alert(1)>", "<?php echo 1 ?>"
    })
    void findsMarkup(String text) {
        assertThat(check.violates(text)).isTrue();
        var cleaned = check.clean(text);
        assertThat(cleaned).doesNotContainIgnoringCase("script", "onerror", "onload", "<svg", "<?php", "<!--");
        assertThat(check.clean(cleaned)).isEqualTo(cleaned);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Tom & Jerry", "O'Brien", "a < b and b > c", "I <3 you", "x << 2", "5<6", "<"})
    void leavesPlainTextAlone(String text) {
        assertThat(check.violates(text)).isFalse();
        assertThat(check.clean(text)).isSameAs(text);
    }

    @Test
    void keepsAllowedFormatting() {
        assertThat(check.clean("<p>Hello <b>you</b><script>x</script></p>")).isEqualTo("<p>Hello <b>you</b></p>");
        assertThat(check.clean("<a href=\"javascript:alert(1)\">x</a>")).isEqualTo("x");
    }
}
