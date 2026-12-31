package io.github.mfortunat.gerygone;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Opts a field, and everything under it, out of the surrounding policy. */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER})
public @interface Unsanitised {

    /** Why the field is safe to leave alone. A blank reason is a configuration error. */
    String reason();
}
