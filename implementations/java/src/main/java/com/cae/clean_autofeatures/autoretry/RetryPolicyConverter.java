package com.cae.clean_autofeatures.autoretry;

import com.cae.clean_autofeatures.autoretry.annotations.Autoretry;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;
import com.cae.clean_trier.retry.RetryPolicy;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** Converts declarative Autoretry configuration into policies that Trier can register. */
public final class RetryPolicyConverter {

    private RetryPolicyConverter() {}

    /**
     * Creates a Trier policy for each declared exception type.
     * If an exception type is declared multiple times, its last policy takes precedence.
     * @param annotation the Autoretry declaration
     * @return an immutable map of exception types to Trier policies
     * @throws InternalMappedException if the annotation is null or contains invalid policy settings
     */
    public static Map<Class<? extends Exception>, RetryPolicy> convert(Autoretry annotation) {
        var declaration = Optional.ofNullable(annotation)
                .orElseThrow(() -> new InternalMappedException(
                        "Autoretry needs a valid Autoretry annotation", "It was null"));
        var policies = new HashMap<Class<? extends Exception>, RetryPolicy>();
        for (var entry : declaration.value()) {
            var exceptionType = entry.exceptionType();
            policies.put(exceptionType, convertPolicy(entry, exceptionType));
        }
        return Map.copyOf(policies);
    }

    private static RetryPolicy convertPolicy(Autoretry.Policy declaration, Class<? extends Exception> exceptionType) {
        try {
            return RetryPolicy.of(declaration.maxRetries(), declaration.baseTime(), declaration.timeUnit());
        } catch (IllegalArgumentException cause) {
            throw new InternalMappedException(
                    "Invalid Autoretry policy", "Exception type: " + exceptionType.getName(), cause);
        }
    }
}
