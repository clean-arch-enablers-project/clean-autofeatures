package com.cae.clean_autofeatures.autometrics;

import com.cae.clean_execution_context.Direction;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MetricTest {

    @Test
    void keepsOnlyScalarFieldsAndSnapshotsTheProvidedMaps() {
        var scalarFields = Map.<String, Object>of(
                "label", "retail", "confirmed", true, "byte", (byte) 2, "short", (short) 3,
                "int", 4, "long", 5L, "float", 1.25F, "double", 2.5, "count", BigInteger.TEN,
                "price", new BigDecimal("12.50"));
        var input = new HashMap<>(scalarFields);
        input.put("nested", List.of("ignored"));
        var output = new HashMap<String, Object>();
        output.put("confirmed", true);
        output.put("detail", Map.of("field", "ignored"));

        var metric = metricWith(input, output);
        input.clear();
        output.put("confirmed", false);

        assertEquals(scalarFields, metric.inputFields());
        assertEquals(Map.of("confirmed", true), metric.outputFields());
        assertThrows(UnsupportedOperationException.class, () -> metric.outputFields().put("newValue", true));
    }

    @Test
    void allowsEitherFieldMapToBeOmittedByTheCaller() {
        var inputOnly = metricWith(Map.of("quantity", 2), null);
        var outputOnly = metricWith(null, Map.of("confirmed", true));

        assertEquals(Map.of("quantity", 2), inputOnly.inputFields());
        assertNull(inputOnly.outputFields());
        assertNull(outputOnly.inputFields());
        assertEquals(Map.of("confirmed", true), outputOnly.outputFields());
    }

    private static Metric metricWith(Map<String, Object> input, Map<String, Object> output) {
        return new Metric("request-42", null, "place-order", 5, Instant.EPOCH,
                Instant.EPOCH.plusMillis(5), true, null, Direction.INBOUND, null, input, output);
    }
}
