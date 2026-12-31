package io.github.mfortunat.gerygone.html;

import io.github.mfortunat.gerygone.Check;
import io.github.mfortunat.gerygone.spi.TextCheck;
import org.owasp.html.PolicyFactory;
import org.owasp.html.Sanitizers;

/**
 * HTML markup. Rejecting refuses any tag; cleaning keeps basic formatting, blocks and links.
 *
 * <p>Text without markup is returned as it was. Text with markup comes back as HTML, so {@code &} becomes
 * {@code &amp;}. Escape output anyway: a value can still be unsafe inside an attribute or a script.
 */
public final class HtmlCheck implements TextCheck {

    private static final PolicyFactory ALLOWED = Sanitizers.FORMATTING.and(Sanitizers.BLOCKS).and(Sanitizers.LINKS);

    @Override
    public String id() {
        return Check.HTML.name();
    }

    /** An HTML parser only opens a tag, comment or declaration when one of these characters follows the bracket. */
    @Override
    public boolean violates(String text) {
        for (int i = text.indexOf('<'); i >= 0 && i + 1 < text.length(); i = text.indexOf('<', i + 1)) {
            char next = text.charAt(i + 1);
            if (next >= 'a' && next <= 'z' || next >= 'A' && next <= 'Z' || next == '/' || next == '!' || next == '?') {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean canClean() {
        return true;
    }

    @Override
    public String clean(String text) {
        return violates(text) ? ALLOWED.sanitize(text) : text;
    }
}
