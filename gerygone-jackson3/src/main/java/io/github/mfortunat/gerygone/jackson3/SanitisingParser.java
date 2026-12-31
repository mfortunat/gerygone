package io.github.mfortunat.gerygone.jackson3;

import io.github.mfortunat.gerygone.engine.Policy;
import io.github.mfortunat.gerygone.engine.PolicyTracker;
import io.github.mfortunat.gerygone.engine.PolicyTracker.Entry;
import io.github.mfortunat.gerygone.engine.RejectedException;
import io.github.mfortunat.gerygone.engine.Sanitiser;
import io.github.mfortunat.gerygone.engine.TypePlan;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.core.SerializableString;
import tools.jackson.core.TreeNode;
import tools.jackson.core.sym.PropertyNameMatcher;
import tools.jackson.core.type.ResolvedType;
import tools.jackson.core.type.TypeReference;
import tools.jackson.core.util.JsonParserDelegate;

/**
 * Applies policies to the text that deserialisers read.
 *
 * <p>Names are checked when they are reached, and values when {@link #getString()} reads them.
 * {@link #getStringCharacters()} is not checked, because Jackson uses it to buffer values whose type, and therefore whose
 * policy, is not known yet. {@link #hasStringCharacters()} steers buffering to it. Buffered values are checked when they
 * are replayed.
 */
final class SanitisingParser extends JsonParserDelegate {

    private final Sanitiser sanitiser;
    private final PolicyTracker tracker;
    private boolean suspended;

    // The result for the current token, so that reading it twice neither checks nor reports it twice.
    private boolean checked;
    private String text;

    SanitisingParser(JsonParser parser, Sanitiser sanitiser, TypePlan plan, Policy inherited) {
        super(parser);
        this.sanitiser = sanitiser;
        this.tracker = new PolicyTracker(plan, inherited, entry(parser), rawName(parser));
        checkFirstName();
    }

    void enter(TypePlan plan) {
        tracker.enter(plan, entry(delegate), rawName(delegate));
        if (plan.isAnnotated()) {
            checkFirstName();
        }
    }

    /** After a type id, a class starts at a name that was reached before its policy was known. */
    private void checkFirstName() {
        var name = rawName(delegate);
        if (name != null) {
            checkName(name);
        }
    }

    void exit() {
        tracker.exit();
    }

    Policy currentPolicy() {
        return tracker.current();
    }

    boolean isActive() {
        return !suspended;
    }

    /** While a nested parser replays buffered tokens, this one only counts. */
    void suspend(boolean suspend) {
        suspended = suspend;
    }

    /** Checks text that a deserialiser assembled itself. */
    String check(String value) {
        if (suspended) {
            return value;
        }
        try {
            return sanitiser.value(tracker.current(), value, () -> path(false));
        } catch (RejectedException e) {
            throw new RejectedValueException(this, e.getMessage(), e.violation());
        }
    }

    @Override
    public JsonToken nextToken() {
        checked = false;
        text = null;
        var token = delegate.nextToken();
        if (token != null) {
            switch (token) {
                case START_OBJECT, START_ARRAY -> tracker.onStart();
                case END_OBJECT, END_ARRAY -> tracker.onEnd();
                case PROPERTY_NAME -> {
                    tracker.onName(delegate.currentName());
                    checkName(delegate.currentName());
                }
                default -> { }
            }
        }
        return token;
    }

    @Override
    public JsonToken nextValue() {
        var token = nextToken();
        return token == JsonToken.PROPERTY_NAME ? nextToken() : token;
    }

    @Override
    public String nextName() {
        return nextToken() == JsonToken.PROPERTY_NAME ? delegate.currentName() : null;
    }

    @Override
    public boolean nextName(SerializableString name) {
        return nextToken() == JsonToken.PROPERTY_NAME && name.getValue().equals(delegate.currentName());
    }

    @Override
    public int nextNameMatch(PropertyNameMatcher matcher) {
        return switch (nextToken()) {
            case PROPERTY_NAME -> matcher.matchName(delegate.currentName());
            case END_OBJECT -> PropertyNameMatcher.MATCH_END_OBJECT;
            case null, default -> PropertyNameMatcher.MATCH_ODD_TOKEN;
        };
    }

    @Override
    public JsonParser skipChildren() {
        var token = delegate.currentToken();
        if (token == JsonToken.START_OBJECT || token == JsonToken.START_ARRAY) {
            checked = false;
            text = null;
            tracker.onEnd();
            delegate.skipChildren();
        }
        return this;
    }

    /**
     * Checks a name as soon as it is reached, because deserialisers also read it later, from the value. Names that the
     * class declares are code, not data.
     */
    private void checkName(String name) {
        if (suspended || tracker.isDeclared(name)) {
            return;
        }
        try {
            sanitiser.key(tracker.forName(), name, () -> path(true));
        } catch (RejectedException e) {
            throw new RejectedValueException(this, e.getMessage(), e.violation());
        }
    }

    @Override
    public String getString() {
        if (delegate.currentToken() != JsonToken.VALUE_STRING || suspended) {
            return delegate.getString();
        }
        if (!checked) {
            text = check(delegate.getString());
            checked = true;
        }
        return text;
    }

    @Override
    public boolean hasStringCharacters() {
        return delegate.currentToken() == JsonToken.VALUE_STRING || delegate.hasStringCharacters();
    }

    @Override
    public int getString(java.io.Writer writer) {
        var value = getString();
        if (value == null) {
            return 0;
        }
        try {
            writer.write(value);
        } catch (java.io.IOException e) {
            throw tools.jackson.core.exc.JacksonIOException.construct(e, this);
        }
        return value.length();
    }

    @Override
    public long readString(java.io.Writer writer) {
        return getString(writer);
    }

    @Override
    public String getValueAsString() {
        return getValueAsString(null);
    }

    @Override
    public String getValueAsString(String defaultValue) {
        return delegate.currentToken() == JsonToken.VALUE_STRING ? getString() : delegate.getValueAsString(defaultValue);
    }

    // The delegate would read from the unchecked parser.

    @Override
    public <T> T readValueAs(Class<T> type) {
        return objectReadContext().readValue(this, type);
    }

    @Override
    public <T> T readValueAs(TypeReference<T> type) {
        return objectReadContext().readValue(this, type);
    }

    @Override
    public <T> T readValueAs(ResolvedType type) {
        return objectReadContext().readValue(this, type);
    }

    @Override
    public <T extends TreeNode> T readValueAsTree() {
        return objectReadContext().readTree(this);
    }

    private String path(boolean key) {
        var context = delegate.streamReadContext();
        // The name of a bad key is itself bad, so a key is reported by the object that holds it.
        if (key && context != null) {
            context = context.getParent();
        }
        return context == null ? "" : Sanitiser.printable(context.pathAsPointer().toString());
    }

    private static Entry entry(JsonParser parser) {
        return switch (parser.currentToken()) {
            case START_OBJECT, PROPERTY_NAME, END_OBJECT -> Entry.OBJECT;
            case START_ARRAY -> Entry.ARRAY;
            case null, default -> Entry.SCALAR;
        };
    }

    private static String rawName(JsonParser parser) {
        return parser.currentToken() == JsonToken.PROPERTY_NAME ? parser.currentName() : null;
    }
}
