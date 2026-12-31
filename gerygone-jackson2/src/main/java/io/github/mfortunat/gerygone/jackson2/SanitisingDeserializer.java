package io.github.mfortunat.gerygone.jackson2;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.BeanProperty;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.deser.BuilderBasedDeserializer;
import com.fasterxml.jackson.databind.deser.std.DelegatingDeserializer;
import com.fasterxml.jackson.databind.exc.InvalidDefinitionException;
import io.github.mfortunat.gerygone.GerygoneConfigurationException;
import io.github.mfortunat.gerygone.engine.Policy;
import io.github.mfortunat.gerygone.engine.Sanitiser;
import io.github.mfortunat.gerygone.engine.TypePlan;
import java.io.IOException;

/** Puts a class under its policy, whether its own or that of the class around it. */
final class SanitisingDeserializer extends DelegatingDeserializer {

    /** Holds the active {@link SanitisingParser}, for classes that are read from buffered tokens. */
    private static final Object ACTIVE = SanitisingDeserializer.class;

    private final transient TypePlan plan;
    private final transient Sanitiser sanitiser;

    SanitisingDeserializer(JsonDeserializer<?> delegatee, TypePlan plan, Sanitiser sanitiser) {
        super(delegatee);
        this.plan = plan;
        this.sanitiser = sanitiser;
    }

    @Override
    protected JsonDeserializer<?> newDelegatingInstance(JsonDeserializer<?> delegatee) {
        return new SanitisingDeserializer(delegatee, plan, sanitiser);
    }

    @Override
    public JsonDeserializer<?> createContextual(DeserializationContext context, BeanProperty property)
            throws JsonMappingException {
        // Jackson describes the builder, not the class it builds, so annotations on that class would be missed.
        if (_delegatee instanceof BuilderBasedDeserializer && context.getContextualType() != null) {
            PlanFactory.refuseAnnotatedBuilderTarget(context.getContextualType().getRawClass(), plan.type());
        }
        return super.createContextual(context, property);
    }

    @Override
    public Object deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        return read(parser, context, p -> super.deserialize(p, context));
    }

    @Override
    public Object deserialize(JsonParser parser, DeserializationContext context, Object target) throws IOException {
        return read(parser, context, p -> super.deserialize(p, context, target));
    }

    @FunctionalInterface
    private interface Body {
        Object read(JsonParser parser) throws IOException;
    }

    private Object read(JsonParser parser, DeserializationContext context, Body body) throws IOException {
        try {
            if (parser instanceof SanitisingParser active && active.isActive()) {
                active.enter(plan);
                try {
                    return body.read(active);
                } finally {
                    active.exit();
                }
            }
            var outer = (SanitisingParser) context.getAttribute(ACTIVE);
            if (outer == null && !plan.isAnnotated()) {
                return body.read(parser);
            }
            var inherited = outer == null ? Policy.NONE : outer.currentPolicy();
            var active = new SanitisingParser(parser, sanitiser, plan, inherited);
            if (outer != null) {
                outer.suspend(true);
            }
            context.setAttribute(ACTIVE, active);
            try {
                return body.read(active);
            } finally {
                context.setAttribute(ACTIVE, outer);
                if (outer != null) {
                    outer.suspend(false);
                }
            }
        } catch (GerygoneConfigurationException e) {
            throw InvalidDefinitionException.from(parser, e.getMessage(), context.constructType(plan.type()));
        }
    }
}
