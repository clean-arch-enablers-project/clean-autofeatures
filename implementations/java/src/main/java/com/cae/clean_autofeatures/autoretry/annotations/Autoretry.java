package com.cae.clean_autofeatures.autoretry.annotations;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.concurrent.TimeUnit;

/**
 * Declares retry policies for a use case or port operation.
 * Each entry describes one Clean Trier retry policy for an exception type.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface Autoretry {

    /**
     * Returns the retry policies declared for this operation.
     * @return the exception and policy configuration for each entry
     */
    Policy[] value();

    /** Declares an exception type and its exponential backoff settings. */
    @Documented
    @Retention(RetentionPolicy.RUNTIME)
    @Target({})
    @interface Policy {

        /**
         * Returns the exception type eligible for retry.
         * @return the exception type, which also matches its subclasses
         */
        Class<? extends Exception> exceptionType();

        /**
         * Returns the retry limit.
         * @return the maximum number of additional attempts after the initial execution
         */
        int maxRetries();

        /**
         * Returns the initial backoff delay.
         * @return the nonnegative delay before the first retry in {@link #timeUnit()}
         */
        long baseTime();

        /**
         * Returns the unit of the initial delay.
         * @return the unit of {@link #baseTime()}
         */
        TimeUnit timeUnit();
    }
}
