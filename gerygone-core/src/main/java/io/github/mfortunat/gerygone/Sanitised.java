package io.github.mfortunat.gerygone;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Checks the text of a JSON payload while Jackson reads it.
 *
 * <p>On a class, the policy covers every string and map key below it, including nested classes that have no annotation
 * of their own. On a field, it <em>replaces</em> the class policy for that field and everything under it, so repeat any
 * class-level check the field still needs.
 *
 * <p>This hardens input. It does not prevent injection: keep using parameterised queries and output encoding.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER})
public @interface Sanitised {

    /** The built-in checks to run. */
    Check[] checks() default {Check.HIDDEN_CHARS, Check.CONTROL_CHARS, Check.MONGO_OPERATORS};

    /** Ids of additional {@link io.github.mfortunat.gerygone.spi.TextCheck}s, found with the JDK service loader. */
    String[] custom() default {};

    /** What to do with a violation. */
    Action onViolation() default Action.REJECT;
}
