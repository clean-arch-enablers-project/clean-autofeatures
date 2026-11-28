package com.cae.clean_autofeatures.observability;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a field, record component, or parameter as sensitive.
 * The masking options apply when Autolog includes the field in a log.
 * Autometrics omits the field regardless of these options.
 * Use {@link SensitiveMasker} to apply parameter-level masking when recording arguments
 * in a map for the execution context.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.RECORD_COMPONENT, ElementType.PARAMETER})
public @interface Sensitive {

    /**
     * Specifies how many characters remain visible when masking the original value.
     * @return the number of visible characters, zero by default
     */
    int unmaskedAmount() default 0;

    /**
     * Selects which end of the original value remains visible.
     * @return true to keep the leftmost characters visible, or false to keep the rightmost characters visible
     */
    boolean unmaskFromLeft() default true;

    /**
     * Specifies a fixed number of asterisks to replace the entire value.
     * A positive amount takes precedence over the other masking options.
     * @return the fixed mask length, or zero to mask according to the original value's length
     */
    int defaultMaskedAmount() default 0;
}
