package io.github.mfortunat.gerygone.engine;

import io.github.mfortunat.gerygone.Action;
import io.github.mfortunat.gerygone.Violation;
import io.github.mfortunat.gerygone.ViolationListener;
import java.util.List;
import java.util.function.Supplier;

/** Applies a policy to one piece of text. Thread safe. */
public final class Sanitiser {

    private static final int MAX_PASSES = 4;
    private static final int MAX_PATH = 256;

    private final boolean reportOnly;
    private final List<ViolationListener> listeners;

    /**
     * @param reportOnly treats every policy as {@link Action#REPORT}, for measuring before enforcing
     * @param listeners  told about every violation
     */
    public Sanitiser(boolean reportOnly, List<? extends ViolationListener> listeners) {
        this.reportOnly = reportOnly;
        this.listeners = List.copyOf(listeners);
    }

    /** Returns the text to use for a value, or throws {@link RejectedException}. */
    public String value(Policy policy, String text, Supplier<String> path) {
        if (policy.isEmpty() || text == null || text.isEmpty()) {
            return text;
        }
        if (action(policy) == Action.CLEAN) {
            return clean(policy, text, path);
        }
        for (var check : policy.checks()) {
            if (check.appliesToValues() && check.violates(text)) {
                raise(new Violation(check.id(), action(policy), path.get(), false));
            }
        }
        return text;
    }

    /** Checks an object key. Keys are never changed, so CLEAN rejects them. */
    public void key(Policy policy, String text, Supplier<String> path) {
        if (policy.isEmpty() || text == null || text.isEmpty()) {
            return;
        }
        var action = action(policy) == Action.REPORT ? Action.REPORT : Action.REJECT;
        for (var check : policy.checks()) {
            if (check.appliesToKeys() && check.violates(text)) {
                raise(new Violation(check.id(), action, path.get(), true));
            }
        }
    }

    /**
     * Cleaning one thing can expose another, so the checks repeat until the text is stable. Text that does not settle is
     * rejected.
     */
    private String clean(Policy policy, String text, Supplier<String> path) {
        var current = text;
        String lastChange = null;
        for (int pass = 0; pass < MAX_PASSES; pass++) {
            var before = current;
            for (var check : policy.checks()) {
                if (!check.appliesToValues()) {
                    continue;
                }
                var cleaned = check.clean(current);
                if (!cleaned.equals(current)) {
                    current = cleaned;
                    lastChange = check.id();
                    if (pass == 0) {
                        tell(new Violation(check.id(), Action.CLEAN, path.get(), false));
                    }
                }
            }
            if (current.equals(before)) {
                return current;
            }
        }
        raise(new Violation(lastChange, Action.REJECT, path.get(), false));
        throw new AssertionError("unreachable");
    }

    /** Makes a JSON pointer safe to log: names in it can come from the payload. */
    public static String printable(String path) {
        var out = new StringBuilder(Math.min(path.length(), MAX_PATH));
        for (int i = 0; i < path.length() && i < MAX_PATH; i++) {
            char c = path.charAt(i);
            boolean plain = c >= ' ' && c < 0x7F || c > 0xA0 && Character.isLetterOrDigit(c);
            out.append(plain ? c : '?');
        }
        return out.toString();
    }

    private Action action(Policy policy) {
        return reportOnly ? Action.REPORT : policy.action();
    }

    private void raise(Violation violation) {
        tell(violation);
        if (violation.action() == Action.REJECT) {
            throw new RejectedException(violation);
        }
    }

    private void tell(Violation violation) {
        for (var listener : listeners) {
            listener.onViolation(violation);
        }
    }
}
