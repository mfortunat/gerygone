package io.github.mfortunat.gerygone.engine;

import static java.lang.Character.UnicodeScript.HAN;

import io.github.mfortunat.gerygone.Check;
import java.lang.Character.UnicodeScript;
import java.util.EnumSet;
import java.util.Set;

/**
 * Invisible characters. Joiners, variation selectors, direction marks and emoji tags are accepted where a script or an
 * emoji needs them, because removing them there would change what the person wrote.
 */
final class HiddenCharsCheck extends BuiltInChecks.CodePointCheck {

    private static final int ZWNJ = 0x200C;
    private static final int ZWJ = 0x200D;
    private static final int BLACK_FLAG = 0x1F3F4;
    private static final int CANCEL_TAG = 0xE007F;
    private static final int DIRECTION_WINDOW = 64;

    /** Scripts whose spelling can need a joiner between letters. */
    private static final Set<UnicodeScript> JOINING = EnumSet.of(
            UnicodeScript.ARABIC, UnicodeScript.SYRIAC, UnicodeScript.MONGOLIAN, UnicodeScript.NKO,
            UnicodeScript.MANDAIC, UnicodeScript.DEVANAGARI, UnicodeScript.BENGALI, UnicodeScript.GURMUKHI,
            UnicodeScript.GUJARATI, UnicodeScript.ORIYA, UnicodeScript.TAMIL, UnicodeScript.TELUGU,
            UnicodeScript.KANNADA, UnicodeScript.MALAYALAM, UnicodeScript.SINHALA, UnicodeScript.KHMER,
            UnicodeScript.MYANMAR, UnicodeScript.TIBETAN);

    @Override
    public String id() {
        return Check.HIDDEN_CHARS.name();
    }

    @Override
    boolean isSuspect(char c) {
        return c >= 0xAD;
    }

    @Override
    boolean isViolation(String text, int index, int cp) {
        return switch (cp) {
            case ZWNJ, ZWJ -> !isJoinerNeeded(text, index, cp);
            case 0x200E, 0x200F, 0x061C -> !isNearRightToLeft(text, index);
            case 0x00AD, 0x034F, 0x115F, 0x1160, 0x17B4, 0x17B5, 0x200B, 0x2065, 0x3164, 0xFEFF, 0xFFA0 -> true;
            default -> {
                if (cp >= 0x180B && cp <= 0x180F) {
                    yield cp == 0x180E || scriptBefore(text, index) != UnicodeScript.MONGOLIAN;
                }
                if (cp >= 0xFE00 && cp <= 0xFE0F) {
                    yield !isSelectorNeeded(text, index, cp);
                }
                if (cp >= 0xE0100 && cp <= 0xE01EF) {
                    yield scriptBefore(text, index) != HAN;
                }
                if (cp >= 0xE0000 && cp <= 0xE0FFF) {
                    yield !isInFlagSequence(text, index);
                }
                yield cp >= 0x202A && cp <= 0x202E // embeddings and overrides
                        || cp >= 0x2060 && cp <= 0x206F // word joiner, invisible operators, isolates
                        || cp >= 0xFFF9 && cp <= 0xFFFB // interlinear annotation
                        || cp >= 0x1D173 && cp <= 0x1D17A; // musical formatting
            }
        };
    }

    private static boolean isJoinerNeeded(String text, int index, int joiner) {
        int next = index + 1;
        if (index == 0) {
            return false;
        }
        int before = text.codePointBefore(index);
        if (joiner == ZWJ && next < text.length() && isEmojiPart(before)
                && Character.isExtendedPictographic(text.codePointAt(next))) {
            return true;
        }
        // At the end of a word a joiner is legitimate in these scripts, so only the character before it matters.
        return JOINING.contains(scriptBefore(text, index));
    }

    private static boolean isEmojiPart(int cp) {
        return Character.isExtendedPictographic(cp) || Character.isEmojiModifier(cp) || cp == 0xFE0F;
    }

    private static boolean isSelectorNeeded(String text, int index, int selector) {
        if (index == 0) {
            return false;
        }
        int before = text.codePointBefore(index);
        if (selector >= 0xFE0E) {
            return Character.isEmoji(before);
        }
        // Standardised variants exist for ideographs, mathematical symbols and some letters, never for ASCII letters.
        return before > 0x7F && Character.getType(before) != Character.NON_SPACING_MARK
                && Character.getType(before) != Character.FORMAT;
    }

    /** Emoji flags for regions, such as Scotland, spell the region in tag characters after a black flag. */
    private static boolean isInFlagSequence(String text, int index) {
        int start = index;
        int tags = 0;
        while (start > 0 && isTag(text.codePointBefore(start))) {
            start -= 2;
            if (++tags > 6) {
                return false;
            }
        }
        if (start == 0 || text.codePointBefore(start) != BLACK_FLAG) {
            return false;
        }
        int end = start;
        int length = 0;
        while (end < text.length() && isTag(text.codePointAt(end))) {
            length++;
            if (text.codePointAt(end) == CANCEL_TAG) {
                return length >= 4 && length <= 7 && index <= end;
            }
            end += 2;
            if (length > 6) {
                return false;
            }
        }
        return false;
    }

    private static boolean isTag(int cp) {
        return cp >= 0xE0030 && cp <= 0xE0039 || cp >= 0xE0061 && cp <= 0xE007A || cp == CANCEL_TAG;
    }

    /** Looks a bounded distance both ways, so that a text full of direction marks stays cheap to scan. */
    private static boolean isNearRightToLeft(String text, int index) {
        int end = Math.min(text.length(), index + DIRECTION_WINDOW);
        for (int i = Math.max(0, index - DIRECTION_WINDOW), cp; i < end; i += Character.charCount(cp)) {
            cp = text.codePointAt(i);
            byte direction = Character.getDirectionality(cp);
            if (Character.isLetter(cp) && (direction == Character.DIRECTIONALITY_RIGHT_TO_LEFT
                    || direction == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC)) {
                return true;
            }
        }
        return false;
    }

    private static UnicodeScript scriptBefore(String text, int index) {
        if (index == 0) {
            return UnicodeScript.UNKNOWN;
        }
        int before = text.codePointBefore(index);
        var script = UnicodeScript.of(before);
        // Combining marks can be shared between scripts; the letter below them decides.
        for (int i = index, steps = 0; script == UnicodeScript.INHERITED && steps < 8; steps++) {
            i -= Character.charCount(before);
            if (i == 0) {
                return UnicodeScript.UNKNOWN;
            }
            before = text.codePointBefore(i);
            if (before == ZWJ || before == ZWNJ) {
                return UnicodeScript.UNKNOWN; // a run of joiners is never needed
            }
            script = UnicodeScript.of(before);
        }
        return script;
    }
}
