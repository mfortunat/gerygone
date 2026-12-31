package io.github.mfortunat.gerygone.unicode;

import com.ibm.icu.text.Normalizer2;
import com.ibm.icu.text.SpoofChecker;
import com.ibm.icu.text.SpoofChecker.RestrictionLevel;
import io.github.mfortunat.gerygone.Check;
import io.github.mfortunat.gerygone.spi.TextCheck;

/**
 * Finds text that imitates other text, for identifiers such as user names.
 *
 * <p>It flags words that mix scripts in ways ordinary writing does not, and styled copies of ASCII characters such as
 * full-width or mathematical letters. It does not flag a word written entirely in one other script, even when every
 * letter looks Latin: that needs a comparison against the names already in use.
 */
public final class LookalikesCheck implements TextCheck {

    private static final SpoofChecker SCRIPTS = new SpoofChecker.Builder()
            .setChecks(SpoofChecker.RESTRICTION_LEVEL)
            .setRestrictionLevel(RestrictionLevel.MODERATELY_RESTRICTIVE)
            .build();
    private static final Normalizer2 COMPATIBILITY = Normalizer2.getNFKCInstance();

    @Override
    public String id() {
        return Check.LOOKALIKES.name();
    }

    @Override
    public boolean violates(String text) {
        if (text.chars().allMatch(c -> c < 0x80)) {
            return false;
        }
        return text.codePoints().anyMatch(LookalikesCheck::isStyledAscii) || SCRIPTS.failsChecks(text);
    }

    private static boolean isStyledAscii(int cp) {
        if (cp < 0x80) {
            return false;
        }
        var plain = COMPATIBILITY.getDecomposition(cp);
        return plain != null && plain.length() == 1 && plain.charAt(0) > ' ' && plain.charAt(0) < 0x7F;
    }
}
