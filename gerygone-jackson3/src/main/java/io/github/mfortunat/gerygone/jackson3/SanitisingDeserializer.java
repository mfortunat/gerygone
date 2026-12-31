package io.github.mfortunat.gerygone.jackson3;

import io.github.mfortunat.gerygone.GerygoneConfigurationException;
import io.github.mfortunat.gerygone.engine.Policy;
import io.github.mfortunat.gerygone.engine.Sanitiser;
import io.github.mfortunat.gerygone.engine.TypePlan;
import java.util.function.Function;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.BeanProperty;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.deser.bean.BuilderBasedDeserializer;
import tools.jackson.databind.deser.std.DelegatingDeserializer;
import tools.jackson.databind.exc.InvalidDefinitionException;

/** Puts a class under its policy, whether its own or that of the class around it. */
final class SanitisingDeserializer extends DelegatingDeserializer {

    /** Holds the active {@link SanitisingParser}, for classes that are read from buffered tokens. */
    private static final Object ACTIVE = SanitisingDeserializer.class;

    private final transient TypePlan plan;
    private final transient Sanitiser sanitiser;

    SanitisingDeserializer(ValueDeserializer<?> delegatee, TypePlan plan, Sanitiser sanitiser) {
        super(delegatee);
        this.plan = plan;
        this.sanitiser = sanitiser;
    }

    @Override
    protected ValueDeserializer<?> newDelegatingInstance(ValueDeserializer<?> delegatee) {
        return new SanitisingDeserializer(delegatee, plan, sanitiser);
    }

    @Override
    public ValueDeserializer<?> createContextual(DeserializationContext context, BeanProperty property) {
        // Jackson describes the builder, not the class it builds, so annotations on that class would be missed.
        if (_delegatee instanceof BuilderBasedDeserializer && context.getContextualType() != null) {
            PlanFactory.refuseAnnotatedBuilderTarget(context.getContextualType().getRawClass(), plan.type());
        }
        return super.createContextual(context, property);
    }

    @Override
    public Object deserialize(JsonParser parser, DeserializationContext context) {
        return read(parser, context, p -> super.deserialize(p, context));
    }

    @Override
    public Object deserialize(JsonParser parser, DeserializationContext context, Object target) {
        return read(parser, context, p -> super.deserialize(p, context, target));
    }

    private Object read(JsonParser parser, DeserializationContext context, Function<JsonParser, Object> body) {
        try {
            if (parser instanceof SanitisingParser active && active.isActive()) {
                active.enter(plan);
                try {
                    return body.apply(active);
                } finally {
                    active.exit();
                }
            }
            var outer = (SanitisingParser) context.getAttribute(ACTIVE);
            if (outer == null && !plan.isAnnotated()) {
                return body.apply(parser);
            }
            var inherited = outer == null ? Policy.NONE : outer.currentPolicy();
            var active = new SanitisingParser(parser, sanitiser, plan, inherited);
            if (outer != null) {
                outer.suspend(true);
            }
            context.setAttribute(ACTIVE, active);
            try {
                return body.apply(active);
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
