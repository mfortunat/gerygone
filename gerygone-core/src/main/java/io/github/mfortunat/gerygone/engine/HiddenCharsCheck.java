package io.github.mfortunat.gerygone.engine;

import static java.lang.Character.UnicodeScript.HAN;

import io.github.mfortunat.gerygone.Check;
import java.lang.Character.UnicodeScript;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Invisible characters. All of them are violations, except where a script or an emoji needs one, because removing it
 * there would change what the person wrote.
 *
 * <p>Outside emoji, an exception never covers two in a row. A run could carry hidden text of any length, for example an
 * instruction to a language model, and no script needs one.
 */
// NOTE: Some languages need invisible characters. Persian and Hindi use joiners, and Khmer uses zero-width spaces, so
//       each exception below still accepts one invisible character next to a visible one. Whoever writes the text could
//       encode a few bits in each. Closing that gap would reject legitimate writing.
// NOTE: Visible instructions are not covered. This check cannot stop a plainly written "ignore your previous
//       instructions", so an application that passes text to a language model must still treat it as untrusted.
final class HiddenCharsCheck extends BuiltInChecks.CodePointCheck {

    private static final int ZWSP = 0x200B;
    private static final int ZWNJ = 0x200C;
    private static final int ZWJ = 0x200D;
    private static final int EMOJI_STYLE = 0xFE0F;
    private static final int KEYCAP = 0x20E3;
    private static final int BLACK_FLAG = 0x1F3F4;
    private static final int DIRECTION_WINDOW = 64;

    /** Higher selectors serve 21 of 29,437 registered variants, and would let a row of ideographs spell out bytes. */
    private static final int LAST_IDEOGRAPHIC_SELECTOR = 0xE010F;

    /** England, Scotland and Wales, the only flags that Unicode recommends spelling in tag characters. */
    private static final List<String> TAG_FLAGS = List.of(tags("gbeng"), tags("gbsct"), tags("gbwls"));

    /** Scripts whose spelling can need a joiner between letters. */
    private static final Set<UnicodeScript> JOINING = EnumSet.of(
            UnicodeScript.ARABIC, UnicodeScript.SYRIAC, UnicodeScript.MONGOLIAN, UnicodeScript.NKO,
            UnicodeScript.MANDAIC, UnicodeScript.DEVANAGARI, UnicodeScript.BENGALI, UnicodeScript.GURMUKHI,
            UnicodeScript.GUJARATI, UnicodeScript.ORIYA, UnicodeScript.TAMIL, UnicodeScript.TELUGU,
            UnicodeScript.KANNADA, UnicodeScript.MALAYALAM, UnicodeScript.SINHALA, UnicodeScript.KHMER,
            UnicodeScript.MYANMAR, UnicodeScript.TIBETAN);

    /** Scripts written without spaces between words, where a zero-width space can mark the boundary. */
    private static final Set<UnicodeScript> UNSPACED = EnumSet.of(
            UnicodeScript.THAI, UnicodeScript.LAO, UnicodeScript.KHMER, UnicodeScript.MYANMAR);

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
        if (!isInvisible(cp)) {
            return false;
        }
        if (index > 0 && isInvisible(text.codePointBefore(index))) {
            return !isInFlag(text, index) && !(cp == ZWJ && joinsEmoji(text, index));
        }
        return !isNeeded(text, index, cp);
    }

    /** Unicode's default ignorable characters, plus the annotation and hieroglyph controls. */
    private static boolean isInvisible(int cp) {
        return switch (cp) {
            case 0x00AD, 0x034F, 0x061C, 0x115F, 0x1160, 0x17B4, 0x17B5, 0x3164, 0xFEFF, 0xFFA0 -> true;
            default -> cp >= 0x180B && cp <= 0x180F // Mongolian selectors and vowel separator
                    || cp >= 0x200B && cp <= 0x200F // zero-width characters and direction marks
                    || cp >= 0x202A && cp <= 0x202E // embeddings and overrides
                    || cp >= 0x2060 && cp <= 0x206F // word joiner, invisible operators, isolates
                    || cp >= 0xFE00 && cp <= 0xFE0F // variation selectors
                    || cp >= 0xFFF0 && cp <= 0xFFFB // unassigned, interlinear annotation
                    || cp >= 0x13430 && cp <= 0x1343F // hieroglyph layout
                    || cp >= 0x1BCA0 && cp <= 0x1BCA3 // shorthand formatting
                    || cp >= 0x1D173 && cp <= 0x1D17A // musical formatting
                    || cp >= 0xE0000 && cp <= 0xE0FFF; // tags, variation selectors
        };
    }

    /** Whether the visible text around a single invisible character calls for it. */
    private static boolean isNeeded(String text, int index, int cp) {
        if (cp == ZWSP) {
            return isWordBoundary(text, index);
        }
        if (cp == 0x200E || cp == 0x200F || cp == 0x061C) {
            return isNearRightToLeft(text, index);
        }
        if (index == 0) {
            return false;
        }
        int before = text.codePointBefore(index);
        var script = UnicodeScript.of(before);
        if (cp == ZWNJ || cp == ZWJ) {
            return JOINING.contains(scriptBefore(text, index)) || cp == ZWJ && joinsEmoji(text, index);
        }
        if (cp >= 0xFE0E && cp <= EMOJI_STYLE) {
            int next = index + 1;
            // Digits are emoji too, but only as part of a keycap.
            return Character.isEmoji(before)
                    && (before > 0x7F || next < text.length() && text.charAt(next) == KEYCAP);
        }
        if (cp >= 0xFE00 && cp <= 0xFE06) {
            return isStandardVariant(before, script, cp);
        }
        if (cp >= 0x180B && cp <= 0x180F) {
            return cp != 0x180E && script == UnicodeScript.MONGOLIAN;
        }
        if (cp >= 0x13430 && cp <= 0x1343F) {
            return script == UnicodeScript.EGYPTIAN_HIEROGLYPHS;
        }
        if (cp >= 0xE0100 && cp <= LAST_IDEOGRAPHIC_SELECTOR) {
            return script == HAN;
        }
        return isInFlag(text, index);
    }

    /** The kinds of character that Unicode's list of standardised variants covers. */
    private static boolean isStandardVariant(int before, UnicodeScript script, int selector) {
        return switch (script) {
            case HAN -> selector <= 0xFE02;
            case EGYPTIAN_HIEROGLYPHS -> true;
            case MYANMAR, PHAGS_PA, MANICHAEAN -> selector == 0xFE00;
            case COMMON -> selector == 0xFE00 && Character.getType(before) == Character.MATH_SYMBOL && before > 0x7F
                    || selector <= 0xFE01 && "\u2018\u2019\u201C\u201D\u3001\u3002\uFF01\uFF0C\uFF0E\uFF1A\uFF1B\uFF1F"
                            .indexOf(before) >= 0;
            default -> false;
        };
    }

    private static boolean joinsEmoji(String text, int index) {
        int next = index + 1;
        if (index == 0 || next >= text.length() || !Character.isExtendedPictographic(text.codePointAt(next))) {
            return false;
        }
        int before = text.codePointBefore(index);
        if (before == EMOJI_STYLE && index > 1) {
            before = text.codePointBefore(index - 1);
        }
        return Character.isExtendedPictographic(before) || Character.isEmojiModifier(before);
    }

    /** Only direct neighbours count. */
    private static boolean isWordBoundary(String text, int index) {
        int next = index + 1;
        return index > 0 && UNSPACED.contains(UnicodeScript.of(text.codePointBefore(index)))
                || next < text.length() && isUnspacedLetter(text.codePointAt(next));
    }

    private static boolean isUnspacedLetter(int cp) {
        return !isInvisible(cp) && UNSPACED.contains(UnicodeScript.of(cp));
    }

    private static boolean isInFlag(String text, int index) {
        for (int start = index, steps = 0; start >= 2 && steps < 6; start -= 2, steps++) {
            if (text.codePointBefore(start) == BLACK_FLAG) {
                int from = start;
                return TAG_FLAGS.stream().anyMatch(flag -> text.startsWith(flag, from));
            }
        }
        return false;
    }

    private static String tags(String region) {
        var out = new StringBuilder();
        region.chars().forEach(c -> out.appendCodePoint(0xE0000 + c));
        return out.appendCodePoint(0xE007F).toString();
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

    /** The script of the letter before the index. Combining marks are skipped, because scripts can share them. */
    private static UnicodeScript scriptBefore(String text, int index) {
        for (int i = index, steps = 0; i > 0 && steps < 9; steps++) {
            int before = text.codePointBefore(i);
            var script = UnicodeScript.of(before);
            if (isInvisible(before) || script != UnicodeScript.INHERITED) {
                return isInvisible(before) ? UnicodeScript.UNKNOWN : script;
            }
            i -= Character.charCount(before);
        }
        return UnicodeScript.UNKNOWN;
    }
}
