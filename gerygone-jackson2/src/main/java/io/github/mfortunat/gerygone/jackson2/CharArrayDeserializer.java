package io.github.mfortunat.gerygone.jackson2;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.deser.std.PrimitiveArrayDeserializers;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import java.io.IOException;

/** Jackson reads {@code char[]} without going through a string, so its own deserialiser would skip the checks. */
final class CharArrayDeserializer extends StdDeserializer<char[]> {

    private final transient JsonDeserializer<?> standard = PrimitiveArrayDeserializers.forType(char.class);

    CharArrayDeserializer() {
        super(char[].class);
    }

    @Override
    public char[] deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        var chars = (char[]) standard.deserialize(parser, context);
        if (chars == null || !(parser instanceof SanitisingParser active)) {
            return chars;
        }
        var text = new String(chars);
        var checked = active.check(text);
        return checked.equals(text) ? chars : checked.toCharArray();
    }
}
