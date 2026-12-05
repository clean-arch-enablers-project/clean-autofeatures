package com.cae.clean_autofeatures.autoauth.annotations;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Marks a field containing the identifier of the resource involved in the action. */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface ResourceId {

    /**
     * Selects the resource type for the ownership lookup.
     * @return the business entity type of the resource, or {@link Void} when unspecified
     */
    Class<?> resourceType() default Void.class;
}
