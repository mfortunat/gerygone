package io.github.mfortunat.gerygone.engine;

import io.github.mfortunat.gerygone.Check;
import io.github.mfortunat.gerygone.spi.TextCheck;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Experimental. Looks for the shapes that injections take after a value is pasted into a statement, not for SQL
 * keywords, because "please select" and "call me" are ordinary English.
 *
 * <p>Every pattern runs on text whose white space is collapsed, and has no unbounded repetition, so that matching time
 * stays proportional to the length of the text.
 */
final class SqlCheck implements TextCheck {

    private static final String QUOTE = "['\"`]";
    private static final String BREAKOUT = QUOTE + " ?\\){0,5} ?";

    // ' OR ... comparison. Two patterns, because one that spans the gap retries the whole window at every quote.
    private static final Pattern CONDITION = Pattern.compile(BREAKOUT + "(or|and|xor|\\|\\||&&) ?(?:not )?");
    // "is", "like" and "between" are also English, so they count only when a SQL operand follows.
    private static final String OPERAND = "(?:['\"%(@\\d]|\\w{1,30}\\()";
    private static final Pattern COMPARISON = Pattern.compile("[=<>]| in ?\\(| regexp | like " + OPERAND
            + "| between " + OPERAND + "| is (?:not )?(?:(?:null|true|false)\\b|distinct from )");
    private static final int GAP = 40;

    private static final List<Pattern> SHAPES = List.of(
            // ' -- comment that swallows the rest of the statement
            Pattern.compile(BREAKOUT + ";? ?(?:--|#|/\\*)"),
            // '||(select ...)||' and similar concatenation
            Pattern.compile(QUOTE + " ?(?:\\|\\||\\+) ?[('\"]"),
            // OR 1=1, AND 'a'='a'
            Pattern.compile("\\b(?:or|and) \\(?['\"]?(\\w{1,20})['\"]? ?= ?['\"]?\\1\\b"),
            // OR 1 IN (1)
            Pattern.compile("\\b(?:or|and) \\d{1,10} (?:in ?\\(|like |between )"),
            Pattern.compile("\\bunion (?:all |distinct )?\\(?select\\b"),
            // ; drop table ...
            Pattern.compile("; ?(?:drop|alter|truncate|create) (?:table|database|schema|view|index|user|role)\\b"),
            Pattern.compile("; ?(?:delete from|insert into|update \\w{1,64} set|exec(?:ute)? |grant |shutdown\\b)"),
            Pattern.compile("\\b(?:pg_sleep|sleep|benchmark) ?\\( ?\\d|\\bwaitfor delay ['\"]"));

    @Override
    public String id() {
        return Check.SQL.name();
    }

    @Override
    public boolean violates(String text) {
        var normal = collapse(text);
        return addsCondition(normal) || SHAPES.stream().anyMatch(shape -> shape.matcher(normal).find());
    }

    /** Whether a quote is followed by OR or AND, and then by a comparison in the same statement. */
    private static boolean addsCondition(String text) {
        var condition = CONDITION.matcher(text);
        var comparison = COMPARISON.matcher(text);
        int next = -1;
        while (condition.find()) {
            int from = condition.end(1);
            // The search only moves forward, so the text is scanned once however many quotes it has.
            if (next < from) {
                if (!comparison.find(from)) {
                    return false;
                }
                next = comparison.start();
            }
            if (next <= condition.end() + GAP && text.substring(from, next).indexOf(';') < 0) {
                return true;
            }
        }
        return false;
    }

    /** Lower case, with every run of white space and block comments turned into one space. */
    static String collapse(String text) {
        var lower = text.toLowerCase(Locale.ROOT);
        var out = new StringBuilder(lower.length());
        boolean space = false;
        boolean closable = true;
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (c == '/' && closable && lower.startsWith("/*", i)) {
                int end = lower.indexOf("*/", i + 2);
                if (end >= 0) {
                    i = end + 1;
                    space = true;
                    continue;
                }
                closable = false; // no terminator from here on, so do not search again
            }
            if (Character.isWhitespace(c) || Character.isSpaceChar(c) || Character.isISOControl(c)) {
                space = true;
                continue;
            }
            if (space) {
                out.append(' ');
                space = false;
            }
            out.append(c);
        }
        return out.append(space ? " " : "").toString();
    }
}
