package io.github.mfortunat.gerygone.engine;

import io.github.mfortunat.gerygone.Check;
import io.github.mfortunat.gerygone.spi.TextCheck;
import java.util.List;

/** The checks that need no other library. */
final class BuiltInChecks {

    private BuiltInChecks() {}

    static List<TextCheck> all() {
        return List.of(new HiddenCharsCheck(), new ControlCharsCheck(), new LineBreaksCheck(), new MongoCheck(),
                new SqlCheck());
    }

    /** Finds single code points and removes or replaces them. */
    abstract static class CodePointCheck implements TextCheck {

        /** Whether the code point that starts at {@code index} violates the check. */
        abstract boolean isViolation(String text, int index, int codePoint);

        /** Cheap test that lets ordinary text skip the full scan. */
        abstract boolean isSuspect(char c);

        @Override
        public boolean violates(String text) {
            return firstViolation(text) >= 0;
        }

        @Override
        public boolean canClean() {
            return true;
        }

        @Override
        public String clean(String text) {
            int first = firstViolation(text);
            if (first < 0) {
                return text;
            }
            var out = new StringBuilder(text.length()).append(text, 0, first);
            for (int i = first, cp; i < text.length(); i += Character.charCount(cp)) {
                cp = text.codePointAt(i);
                if (!isViolation(text, i, cp)) {
                    out.appendCodePoint(cp);
                }
            }
            return out.toString();
        }

        private int firstViolation(String text) {
            for (int i = 0; i < text.length(); i++) {
                if (isSuspect(text.charAt(i))) {
                    // A suspect character can be the second half of a pair whose start was not suspect.
                    for (int j = i, cp; j < text.length(); j += Character.charCount(cp)) {
                        cp = text.codePointAt(j);
                        if (isViolation(text, j, cp)) {
                            return j;
                        }
                    }
                    return -1;
                }
            }
            return -1;
        }
    }

    static final class ControlCharsCheck extends CodePointCheck {
        @Override
        public String id() {
            return Check.CONTROL_CHARS.name();
        }

        @Override
        boolean isSuspect(char c) {
            return c < 0x20 || c >= 0x7F && c <= 0x9F || c >= 0xD800;
        }

        @Override
        boolean isViolation(String text, int index, int cp) {
            if (cp < 0x20) {
                return cp != '\t' && cp != '\n' && cp != '\r';
            }
            return cp >= 0x7F && cp <= 0x9F
                    || cp >= 0xD800 && cp <= 0xDFFF // half of a surrogate pair
                    || cp >= 0xFDD0 && cp <= 0xFDEF // noncharacters
                    || (cp & 0xFFFE) == 0xFFFE;
        }
    }

    static final class LineBreaksCheck implements TextCheck {
        @Override
        public String id() {
            return Check.LINE_BREAKS.name();
        }

        @Override
        public boolean violates(String text) {
            return text.chars().anyMatch(c -> isBreak((char) c));
        }

        @Override
        public boolean canClean() {
            return true;
        }

        /** Replaces each run of line breaks with one space. */
        @Override
        public String clean(String text) {
            if (!violates(text)) {
                return text;
            }
            var out = new StringBuilder(text.length());
            boolean inBreak = false;
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                boolean isBreak = isBreak(c);
                if (!isBreak) {
                    out.append(c);
                } else if (!inBreak) {
                    out.append(' ');
                }
                inBreak = isBreak;
            }
            return out.toString();
        }

        private static boolean isBreak(char c) {
            return c >= '\n' && c <= '\r' || c == 0x85 || c == 0x2028 || c == 0x2029;
        }
    }

    static final class MongoCheck implements TextCheck {
        @Override
        public String id() {
            return Check.MONGO_OPERATORS.name();
        }

        @Override
        public boolean violates(String text) {
            return text.startsWith("$");
        }

        @Override
        public boolean appliesToValues() {
            return false;
        }
    }
}
