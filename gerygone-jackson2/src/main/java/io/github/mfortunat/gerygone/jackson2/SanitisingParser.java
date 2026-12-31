package io.github.mfortunat.gerygone.jackson2;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.core.SerializableString;
import com.fasterxml.jackson.core.util.JsonParserDelegate;
import io.github.mfortunat.gerygone.engine.Policy;
import io.github.mfortunat.gerygone.engine.PolicyTracker.Entry;
import io.github.mfortunat.gerygone.engine.PolicyTracker;
import io.github.mfortunat.gerygone.engine.RejectedException;
import io.github.mfortunat.gerygone.engine.Sanitiser;
import io.github.mfortunat.gerygone.engine.TypePlan;
import java.io.IOException;
import java.io.Writer;

/**
 * Applies policies to the text that deserialisers read.
 *
 * <p>Names are checked when they are reached, and values when {@link #getText()} reads them.
 * {@link #getTextCharacters()} is not checked, because Jackson uses it to buffer values whose type, and therefore whose
 * policy, is not known yet. {@link #hasTextCharacters()} steers buffering to it. Buffered values are checked when they
 * are replayed.
 */
final class SanitisingParser extends JsonParserDelegate {

    private final Sanitiser sanitiser;
    private final PolicyTracker tracker;
    private boolean suspended;

    // The result for the current token, so that reading it twice neither checks nor reports it twice.
    private boolean checked;
    private String text;

    SanitisingParser(JsonParser parser, Sanitiser sanitiser, TypePlan plan, Policy inherited) throws IOException {
        super(parser);
        this.sanitiser = sanitiser;
        this.tracker = new PolicyTracker(plan, inherited, entry(parser), rawName(parser));
        checkFirstName();
    }

    void enter(TypePlan plan) throws IOException {
        tracker.enter(plan, entry(delegate), rawName(delegate));
        if (plan.isAnnotated()) {
            checkFirstName();
        }
    }

    /** After a type id, a class starts at a name that was reached before its policy was known. */
    private void checkFirstName() throws IOException {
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
    String check(String value) throws IOException {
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
    public JsonToken nextToken() throws IOException {
        checked = false;
        text = null;
        var token = delegate.nextToken();
        if (token != null) {
            switch (token) {
                case START_OBJECT, START_ARRAY -> tracker.onStart();
                case END_OBJECT, END_ARRAY -> tracker.onEnd();
                case FIELD_NAME -> {
                    tracker.onName(delegate.currentName());
                    checkName(delegate.currentName());
                }
                default -> { }
            }
        }
        return token;
    }

    @Override
    public JsonToken nextValue() throws IOException {
        var token = nextToken();
        return token == JsonToken.FIELD_NAME ? nextToken() : token;
    }

    @Override
    public String nextFieldName() throws IOException {
        return nextToken() == JsonToken.FIELD_NAME ? delegate.currentName() : null;
    }

    @Override
    public boolean nextFieldName(SerializableString name) throws IOException {
        return nextToken() == JsonToken.FIELD_NAME && name.getValue().equals(delegate.currentName());
    }

    @Override
    public JsonParser skipChildren() throws IOException {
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
    private void checkName(String name) throws IOException {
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
    public String getText() throws IOException {
        if (delegate.currentToken() != JsonToken.VALUE_STRING || suspended) {
            return delegate.getText();
        }
        if (!checked) {
            text = check(delegate.getText());
            checked = true;
        }
        return text;
    }

    @Override
    public boolean hasTextCharacters() {
        return delegate.currentToken() == JsonToken.VALUE_STRING || delegate.hasTextCharacters();
    }

    @Override
    public int getText(Writer writer) throws IOException {
        var value = getText();
        if (value == null) {
            return 0;
        }
        writer.write(value);
        return value.length();
    }

    @Override
    public String getValueAsString() throws IOException {
        return getValueAsString(null);
    }

    @Override
    public String getValueAsString(String defaultValue) throws IOException {
        return delegate.currentToken() == JsonToken.VALUE_STRING ? getText() : delegate.getValueAsString(defaultValue);
    }

    private String path(boolean key) {
        var context = delegate.getParsingContext();
        // The name of a bad key is itself bad, so a key is reported by the object that holds it.
        if (key && context != null) {
            context = context.getParent();
        }
        return context == null ? "" : Sanitiser.printable(context.pathAsPointer().toString());
    }

    private static Entry entry(JsonParser parser) {
        return switch (parser.currentToken()) {
            case START_OBJECT, FIELD_NAME, END_OBJECT -> Entry.OBJECT;
            case START_ARRAY -> Entry.ARRAY;
            case null, default -> Entry.SCALAR;
        };
    }

    private static String rawName(JsonParser parser) throws IOException {
        return parser.currentToken() == JsonToken.FIELD_NAME ? parser.currentName() : null;
    }
}
