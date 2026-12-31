package io.github.mfortunat.gerygone.jackson3;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import io.github.mfortunat.gerygone.GerygoneConfigurationException;
import io.github.mfortunat.gerygone.Sanitised;
import io.github.mfortunat.gerygone.Unsanitised;
import io.github.mfortunat.gerygone.engine.CheckRegistry;
import io.github.mfortunat.gerygone.engine.Policy;
import io.github.mfortunat.gerygone.engine.TypePlan;
import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedElement;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import tools.jackson.databind.BeanDescription;
import tools.jackson.databind.DeserializationConfig;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.introspect.Annotated;
import tools.jackson.databind.introspect.BeanPropertyDefinition;
import tools.jackson.databind.util.TokenBuffer;

/** Reads Gerygone annotations through Jackson's own view of a class, so renames, aliases and mix-ins are honoured. */
final class PlanFactory {

    private final CheckRegistry registry;

    PlanFactory(CheckRegistry registry) {
        this.registry = registry;
    }

    TypePlan create(DeserializationConfig config, BeanDescription description) {
        var type = description.getBeanClass();
        var where = type.getName();
        var onClass = description.getClassAnnotations().get(Sanitised.class);
        var own = onClass == null ? null : registry.policy(onClass, where);
        Map<String, Policy> overrides = new HashMap<>();
        var known = new HashSet<>(description.getIgnoredPropertyNames());
        String unsupported = null;
        var properties = description.findProperties();
        for (var property : properties) {
            var policy = policy(property, where + "." + property.getInternalName());
            var names = Stream.concat(
                    Stream.of(property.getName()), property.findAliases().stream().map(alias -> alias.getSimpleName()));
            names.forEach(name -> {
                known.add(name);
                if (policy != null) {
                    overrides.put(name, policy);
                }
            });
            if (unsupported == null) {
                unsupported = unsupported(property, where);
            }
        }
        var anySetter = description.findAnySetterAccessor();
        if (anySetter != null && (anySetter.hasAnnotation(Sanitised.class) || anySetter.hasAnnotation(Unsanitised.class))) {
            throw new GerygoneConfigurationException(
                    where + ": a policy on @JsonAnySetter is not supported. Annotate the class instead");
        }
        var plan = new TypePlan(type, own, overrides, known, properties.size(), ignoresCase(config, description), unsupported);
        if (plan.isAnnotated() && unsupported != null) {
            throw new GerygoneConfigurationException(unsupported);
        }
        return plan;
    }

    /** For types that Jackson does not read as a bean. An annotation there would have no effect, so it is refused. */
    void refuse(BeanDescription description, String kind) {
        if (description.getClassAnnotations().has(Sanitised.class)) {
            throw new GerygoneConfigurationException("%s is read as %s, so @Sanitised on it has no effect. Annotate the "
                    .formatted(description.getBeanClass().getName(), kind) + "class or field that holds it");
        }
    }

    static void refuseAnnotatedBuilderTarget(Class<?> target, Class<?> builder) {
        for (var c = target; c != null && c != Object.class; c = c.getSuperclass()) {
            var elements = Stream.<AnnotatedElement>concat(
                    Stream.concat(Stream.of(c), Arrays.stream(c.getDeclaredFields())), Arrays.stream(c.getDeclaredMethods()));
            if (elements.anyMatch(e -> e.isAnnotationPresent(Sanitised.class) || e.isAnnotationPresent(Unsanitised.class))) {
                throw new GerygoneConfigurationException("%s is built by %s. Put the Gerygone annotations on the builder"
                        .formatted(target.getName(), builder.getName()));
            }
        }
    }

    /** Checks every class that can be reached from the given one, so that a mistake surfaces before the first request. */
    void validate(DeserializationConfig config, JavaType root) {
        var introspector = config.classIntrospectorInstance();
        var annotations = config.getAnnotationIntrospector();
        var seen = new HashSet<JavaType>();
        var queue = new ArrayDeque<JavaType>();
        queue.add(root);
        while (!queue.isEmpty()) {
            var type = queue.remove();
            if (type.getContentType() != null) {
                queue.add(type.getContentType());
            }
            if (type.getReferencedType() != null) {
                queue.add(type.getReferencedType());
            }
            var raw = type.getRawClass();
            if (raw.isPrimitive() || raw.getName().startsWith("java.") || !seen.add(type)) {
                continue;
            }
            var classInfo = introspector.introspectClassAnnotations(type);
            var description = introspector.introspectForDeserialization(type, classInfo);
            if (type.isContainerType() || type.isEnumType()) {
                refuse(description, type.isEnumType() ? "an enum" : "a collection or map");
                continue;
            }
            var builder = annotations.findPOJOBuilder(config, classInfo);
            if (builder != null) {
                refuseAnnotatedBuilderTarget(raw, builder);
                queue.add(config.constructType(builder));
                continue;
            }
            var plan = create(config, description);
            if (plan.unsupported() != null) {
                throw new GerygoneConfigurationException(plan.unsupported());
            }
            for (var property : description.findProperties()) {
                if (property.couldDeserialize() && find(property, Unsanitised.class) == null
                        && property.getPrimaryType() != null) {
                    queue.add(property.getPrimaryType());
                }
            }
            var subtypes = annotations.findSubtypes(config, classInfo);
            if (subtypes != null) {
                subtypes.forEach(subtype -> queue.add(config.constructType(subtype.getType())));
            }
            if (raw.isSealed()) {
                Arrays.stream(raw.getPermittedSubclasses()).map(config::constructType).forEach(queue::add);
            }
        }
    }

    private Policy policy(BeanPropertyDefinition property, String where) {
        var sanitised = find(property, Sanitised.class);
        var unsanitised = find(property, Unsanitised.class);
        if (sanitised != null && unsanitised != null) {
            throw new GerygoneConfigurationException(where + " has both @Sanitised and @Unsanitised");
        }
        if (unsanitised != null) {
            return registry.optOut(unsanitised, where);
        }
        return sanitised == null ? null : registry.policy(sanitised, where);
    }

    /** Constructs that Jackson reads through a buffer that cannot be followed back to a policy. */
    private static String unsupported(BeanPropertyDefinition property, String where) {
        var name = where + "." + property.getInternalName();
        if (find(property, JsonUnwrapped.class) != null) {
            return name + ": @JsonUnwrapped cannot be sanitised. Declare the properties in the class itself";
        }
        var typeInfo = find(property, JsonTypeInfo.class);
        if (typeInfo != null && typeInfo.include() == JsonTypeInfo.As.EXTERNAL_PROPERTY) {
            return name + ": an EXTERNAL_PROPERTY type id cannot be sanitised. Use PROPERTY instead";
        }
        if (property.getRawPrimaryType() == TokenBuffer.class) {
            return name + ": a TokenBuffer cannot be sanitised. Use JsonNode instead";
        }
        return null;
    }

    private static <A extends Annotation> A find(BeanPropertyDefinition property, Class<A> annotation) {
        return Stream.<Annotated>of(
                        property.getConstructorParameter(), property.getSetter(), property.getField(), property.getGetter())
                .filter(Objects::nonNull)
                .map(member -> member.getAnnotation(annotation))
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
    }

    private static boolean ignoresCase(DeserializationConfig config, BeanDescription description) {
        var format = JsonFormat.Value.merge(config.getDefaultPropertyFormat(description.getBeanClass()),
                config.getAnnotationIntrospector().findFormat(config, description.getClassInfo()));
        var onClass = format == null ? null : format.getFeature(JsonFormat.Feature.ACCEPT_CASE_INSENSITIVE_PROPERTIES);
        return onClass != null ? onClass : config.isEnabled(MapperFeature.ACCEPT_CASE_INSENSITIVE_PROPERTIES);
    }
}
