package com.cae.clean_autofeatures.autocache.annotations;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks the value that identifies an input for caching.
 * Use it on a {@link String} field or record component, or on a zero-argument method returning a {@link String}.
 * On a method parameter, it identifies the string argument an execution integration can supply as the unit input.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.RECORD_COMPONENT, ElementType.PARAMETER})
public @interface AutocacheKey {
}
