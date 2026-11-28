package com.cae.clean_autofeatures.autometrics;

import com.cae.clean_execution_context.Direction;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A measurement of a completed inner flow or step.
 *
 * <p>Autometrics supplies separate immutable input and output maps. Constructing a metric
 * directly preserves a null map and filters non-null maps to supported scalar values.
 *
 * @param correlationId the execution's correlation ID
 * @param outerFlowId the ID of the broader process, or null if absent
 * @param unitId the ID of the inner flow or step being measured
 * @param latencyMillis the elapsed time in milliseconds
 * @param startedAt when the work started
 * @param endedAt when the work completed
 * @param successful whether the work succeeded
 * @param exception the execution failure, or null if absent
 * @param direction the direction of the work
 * @param parentUnitId the enclosing inner flow's ID for a step, or null for an inner flow
 * @param inputFields the selected input fields, empty if the engine selected none, or null if omitted by the caller
 * @param outputFields the selected output fields, empty if the engine selected none, or null if omitted by the caller
 */
public record Metric(
        String correlationId,
        String outerFlowId,
        String unitId,
        long latencyMillis,
        Instant startedAt,
        Instant endedAt,
        boolean successful,
        Exception exception,
        Direction direction,
        String parentUnitId,
        Map<String, Object> inputFields,
        Map<String, Object> outputFields) {

    private static final Set<Class<?>> SCALAR_TYPES = Set.of(
            String.class, Boolean.class, Byte.class, Short.class, Integer.class,
            Long.class, Float.class, Double.class, BigInteger.class, BigDecimal.class);

    /**
     * Creates a metric from the arguments declared in the record header.
     *
     * <p>This compact constructor replaces the input and output map parameters with
     * immutable copies before Java assigns them to the record fields. The copies
     * retain strings, booleans, boxed primitive numbers, {@link BigInteger}, and
     * {@link BigDecimal}. Other value types are omitted.
     *
     * @throws NullPointerException if a supplied map contains a null key or value
     */
    public Metric {
        if (inputFields != null)
            inputFields = copyScalarFields(inputFields);
        if (outputFields != null)
            outputFields = copyScalarFields(outputFields);
    }

    private static Map<String, Object> copyScalarFields(Map<String, Object> fields) {
        return Map.copyOf(fields).entrySet().stream()
                .filter(field -> SCALAR_TYPES.contains(field.getValue().getClass()))
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
    }
}
