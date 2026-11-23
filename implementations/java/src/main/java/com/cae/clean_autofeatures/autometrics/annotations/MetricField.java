package com.cae.clean_autofeatures.autometrics.annotations;

import com.cae.clean_autofeatures.autometrics.Metric;
import com.cae.clean_autofeatures.observability.Sensitive;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Selects a field or record component for metric I/O when the unit's I/O is enabled.
 * Selected fields must have a scalar value supported by {@link Metric}.
 * Fields marked with {@link Sensitive} are omitted.
 * When direct access is denied, Autometrics tries a public getter or record accessor.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.RECORD_COMPONENT})
public @interface MetricField {
}
