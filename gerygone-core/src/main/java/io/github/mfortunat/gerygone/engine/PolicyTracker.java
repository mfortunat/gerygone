package io.github.mfortunat.gerygone.engine;

import io.github.mfortunat.gerygone.GerygoneConfigurationException;

/**
 * Follows the token stream of one payload and knows which policy governs the current token.
 *
 * <p>It counts tokens itself instead of asking the parser for its path, because Jackson replays buffered tokens through
 * parsers whose path is incomplete. Not thread safe: one per payload.
 */
public final class PolicyTracker {

    /** Token that is current when a class starts to be read. */
    public enum Entry { OBJECT, ARRAY, SCALAR }

    private static final class Frame {
        final Frame parent;
        final TypePlan plan;
        final Policy base;
        final int level;
        Policy current;

        Frame(Frame parent, TypePlan plan, Policy base, int level) {
            this.parent = parent;
            this.plan = plan;
            this.base = base;
            this.level = level;
            this.current = base;
        }
    }

    private Frame top;
    private int depth;

    /**
     * @param plan      first class to be read
     * @param inherited policy of whatever holds it
     * @param name      property name when the current token is one, otherwise null
     */
    public PolicyTracker(TypePlan plan, Policy inherited, Entry entry, String name) {
        depth = entry == Entry.SCALAR ? 0 : 1;
        push(plan, inherited, entry, name);
    }

    /** A nested class starts at the current token. */
    public void enter(TypePlan plan, Entry entry, String name) {
        push(plan, top.current, entry, name);
    }

    /** The nested class is complete. */
    public void exit() {
        top = top.parent;
    }

    public void onStart() {
        depth++;
    }

    public void onEnd() {
        depth--;
    }

    public void onName(String name) {
        if (depth == top.level) {
            select(top, name);
        }
    }

    /** Policy for the current value, or for the names inside it. */
    public Policy current() {
        return top.current;
    }

    /** Whether the name is declared by the class being read, and so is not data. */
    public boolean isDeclared(String name) {
        return depth == top.level && top.plan.knows(name);
    }

    /** Policy for the current name when it is not declared by the class. */
    public Policy forName() {
        return depth == top.level ? top.base : top.current;
    }

    private void push(TypePlan plan, Policy inherited, Entry entry, String name) {
        if (plan.unsupported() != null && (plan.isAnnotated() || !inherited.isEmpty())) {
            throw new GerygoneConfigurationException(plan.unsupported());
        }
        var base = plan.own() != null ? plan.own() : inherited;
        if (plan.hasOverrides() && entry != Entry.OBJECT) {
            var single = entry == Entry.SCALAR ? plan.overrideForScalar() : null;
            if (single == null) {
                throw new GerygoneConfigurationException(plan.type().getName()
                        + " has field policies, so it can only be read from a JSON object");
            }
            base = single;
        }
        top = new Frame(top, plan, base, depth);
        if (name != null) {
            select(top, name);
        }
    }

    private static void select(Frame frame, String name) {
        var override = frame.plan.override(name);
        frame.current = override != null ? override : frame.base;
    }
}
