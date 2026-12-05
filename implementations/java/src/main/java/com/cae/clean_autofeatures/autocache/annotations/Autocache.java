package com.cae.clean_autofeatures.autocache.annotations;

import com.cae.clean_autofeatures.autocache.AutocacheEvictionTypes;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.concurrent.TimeUnit;

/**
 * Declares cache settings for a use case or port operation.
 * An execution integration reads the annotation and selects a cache for the operation.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface Autocache {

    /** {@return the lifetime of a cached result in {@link #ttlTimeUnit()}} */
    int ttl();

    /** {@return the unit of {@link #ttl()}} */
    TimeUnit ttlTimeUnit();

    /** {@return the positive interval between checks for expired entries, five by default} */
    int ttlBasedCleanupFrequency() default 5;

    /** {@return the unit of {@link #ttlBasedCleanupFrequency()}, minutes by default} */
    TimeUnit ttlBasedCleanupFrequencyTimeUnit() default TimeUnit.MINUTES;

    /** {@return the configured cache capacity in entries, 50 by default} */
    int size() default 50;

    /** {@return the strategy for choosing entries to evict} */
    AutocacheEvictionTypes evictionType();

    /**
     * {@return the interval for backends that enforce capacity periodically, 250 by default}
     * The built-in local cache enforces capacity on each write.
     */
    int evictionBasedCleanupFrequency() default 250;

    /** {@return the unit of {@link #evictionBasedCleanupFrequency()}, milliseconds by default} */
    TimeUnit evictionBasedCleanupFrequencyTimeUnit() default TimeUnit.MILLISECONDS;
}
