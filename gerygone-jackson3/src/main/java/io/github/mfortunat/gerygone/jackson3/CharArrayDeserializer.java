package io.github.mfortunat.gerygone.jackson3;

import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.deser.jdk.PrimitiveArrayDeserializers;
import tools.jackson.databind.deser.std.StdDeserializer;

/** Jackson reads {@code char[]} without going through a string, so its own deserialiser would skip the checks. */
final class CharArrayDeserializer extends StdDeserializer<char[]> {

    private final transient ValueDeserializer<?> standard = PrimitiveArrayDeserializers.forType(char.class);

    CharArrayDeserializer() {
        super(char[].class);
    }

    @Override
    public char[] deserialize(JsonParser parser, DeserializationContext context) {
        var chars = (char[]) standard.deserialize(parser, context);
        if (chars == null || !(parser instanceof SanitisingParser active)) {
            return chars;
        }
        var text = new String(chars);
        var checked = active.check(text);
        return checked.equals(text) ? chars : checked.toCharArray();
    }
}
