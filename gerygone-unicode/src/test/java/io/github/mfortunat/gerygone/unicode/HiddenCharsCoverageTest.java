package io.github.mfortunat.gerygone.unicode;

import static org.assertj.core.api.Assertions.assertThat;

import com.ibm.icu.lang.UCharacter;
import com.ibm.icu.lang.UProperty;
import io.github.mfortunat.gerygone.Action;
import io.github.mfortunat.gerygone.Check;
import io.github.mfortunat.gerygone.Sanitised;
import io.github.mfortunat.gerygone.engine.CheckRegistry;
import io.github.mfortunat.gerygone.engine.Sanitiser;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Lives here because the core has no Unicode data of its own to compare against. */
class HiddenCharsCoverageTest {

    @Sanitised(checks = Check.HIDDEN_CHARS, onViolation = Action.CLEAN)
    private static final class Cleaned {}

    @Test
    void removesEveryDefaultIgnorableCharacterFromLatinText() {
        var policy = new CheckRegistry(List.of()).policy(Cleaned.class.getAnnotation(Sanitised.class), "test");
        var sanitiser = new Sanitiser(false, List.of());
        var missed = IntStream.rangeClosed(0, Character.MAX_CODE_POINT)
                .filter(cp -> UCharacter.hasBinaryProperty(cp, UProperty.DEFAULT_IGNORABLE_CODE_POINT))
                .filter(cp -> !sanitiser.value(policy, "a" + Character.toString(cp) + "b", () -> "").equals("ab"))
                .mapToObj(Integer::toHexString)
                .toList();
        assertThat(missed).isEmpty();
    }
}
