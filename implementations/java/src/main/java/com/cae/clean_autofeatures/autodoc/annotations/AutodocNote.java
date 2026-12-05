package com.cae.clean_autofeatures.autodoc.annotations;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Adds explanatory text to a cataloged type or one of its fields, methods, or method parameters. */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER})
public @interface AutodocNote {

    /** {@return the text to include in the Autodoc catalog} */
    String value();
}
