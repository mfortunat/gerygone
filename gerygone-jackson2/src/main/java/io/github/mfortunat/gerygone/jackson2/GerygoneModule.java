package io.github.mfortunat.gerygone.jackson2;

import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.DeserializationConfig;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.annotation.JacksonStdImpl;
import com.fasterxml.jackson.databind.deser.BeanDeserializerBase;
import com.fasterxml.jackson.databind.deser.BeanDeserializerModifier;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.type.CollectionType;
import com.fasterxml.jackson.databind.type.MapType;
import io.github.mfortunat.gerygone.GerygoneConfigurationException;
import io.github.mfortunat.gerygone.ViolationListener;
import io.github.mfortunat.gerygone.engine.CheckRegistry;
import io.github.mfortunat.gerygone.engine.Sanitiser;
import java.util.List;

/**
 * Applies {@link io.github.mfortunat.gerygone.Sanitised} to everything a mapper reads. Register it last, so that it wraps
 * what other modules contribute.
 */
public final class GerygoneModule extends SimpleModule {
    private static final long serialVersionUID = 1L;

    private final transient PlanFactory plans;

    /** Enforces every policy, and tells nobody but the caller. */
    public GerygoneModule() {
        this(false, List.of());
    }

    /**
     * @param reportOnly lets everything through and only calls the listeners, for measuring before enforcing
     * @param listeners  told about every violation
     */
    public GerygoneModule(boolean reportOnly, List<? extends ViolationListener> listeners) {
        this(reportOnly, listeners, CheckRegistry.load(classLoader()));
    }

    public GerygoneModule(boolean reportOnly, List<? extends ViolationListener> listeners, CheckRegistry registry) {
        super("gerygone");
        this.plans = new PlanFactory(registry);
        addDeserializer(char[].class, new CharArrayDeserializer());
        setDeserializerModifier(new Modifier(plans, new Sanitiser(reportOnly, listeners)));
    }

    /**
     * Checks the annotations of these classes and of every class they lead to. Without this call a mistake surfaces when
     * the class is first read, and fails that request.
     *
     * @throws io.github.mfortunat.gerygone.GerygoneConfigurationException on the first problem
     */
    public void validate(ObjectMapper mapper, Iterable<Class<?>> types) {
        var config = mapper.getDeserializationConfig();
        for (var type : types) {
            plans.validate(config, config.constructType(type));
        }
    }

    private static ClassLoader classLoader() {
        var context = Thread.currentThread().getContextClassLoader();
        return context != null ? context : GerygoneModule.class.getClassLoader();
    }

    private static final class Modifier extends BeanDeserializerModifier {
        private static final long serialVersionUID = 1L;

        private final transient PlanFactory plans;
        private final transient Sanitiser sanitiser;

        Modifier(PlanFactory plans, Sanitiser sanitiser) {
            this.plans = plans;
            this.sanitiser = sanitiser;
        }

        @Override
        public JsonDeserializer<?> modifyDeserializer(
                DeserializationConfig config, BeanDescription description, JsonDeserializer<?> deserializer) {
            if (deserializer.getClass().isAnnotationPresent(JacksonStdImpl.class)
                    || description.getBeanClass().getName().startsWith("java.")) {
                return deserializer;
            }
            var plan = plans.create(config, description);
            if (plan.hasOverrides() && deserializer instanceof BeanDeserializerBase bean
                    && bean.getValueInstantiator().canCreateUsingDelegate()) {
                throw new GerygoneConfigurationException(plan.type().getName()
                        + " is read through a delegating @JsonCreator, so its field policies cannot be applied. "
                        + "Annotate the delegate class instead");
            }
            return new SanitisingDeserializer(deserializer, plan, sanitiser);
        }

        @Override
        public JsonDeserializer<?> modifyEnumDeserializer(DeserializationConfig config, JavaType type,
                BeanDescription description, JsonDeserializer<?> deserializer) {
            plans.refuse(description, "an enum");
            return deserializer;
        }

        @Override
        public JsonDeserializer<?> modifyMapDeserializer(DeserializationConfig config, MapType type,
                BeanDescription description, JsonDeserializer<?> deserializer) {
            plans.refuse(description, "a map");
            return deserializer;
        }

        @Override
        public JsonDeserializer<?> modifyCollectionDeserializer(DeserializationConfig config, CollectionType type,
                BeanDescription description, JsonDeserializer<?> deserializer) {
            plans.refuse(description, "a collection");
            return deserializer;
        }
    }
}
