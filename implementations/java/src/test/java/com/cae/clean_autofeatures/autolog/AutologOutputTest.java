package com.cae.clean_autofeatures.autolog;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AutologOutputTest {

    @Test
    void rendersTypedScalarsArraysAndOptionalValuesInJson() {
        var values = new Object[]{
                Optional.of("a\\b"), Optional.empty(), 'x', Instant.EPOCH,
                UUID.fromString("00000000-0000-0000-0000-000000000001"),
                State.READY, Double.NaN, Float.NEGATIVE_INFINITY, 2.5, 1.25F, false
        };
        var payload = new LinkedHashMap<Object, Object>();
        payload.put("values", values);
        payload.put(42, "ignored");

        assertEquals(
                "{\"payload\":{\"values\":[\"a\\\\b\",null,\"x\",\"1970-01-01T00:00:00Z\","
                        + "\"00000000-0000-0000-0000-000000000001\",\"READY\",\"NaN\",\"-Infinity\",2.5,1.25,false]}}",
                AutologOutput.render(Map.of("payload", payload), true));
        assertEquals("{\"values\":[1,2]}", AutologOutput.render(Map.of("values", new int[]{1, 2}), true));
    }

    @Test
    void limitsDepthAndRendersARepeatedObjectInBothIndependentBranches() {
        Object nested = Map.of("leaf", "omitted");
        for (int level = 0; level < 12; level++) {
            nested = List.of(nested);
        }
        assertEquals("{\"nested\":" + "[".repeat(12) + "\"[depth limit]\"" + "]".repeat(12) + "}",
                AutologOutput.render(Map.of("nested", nested), true));

        var shared = List.of("same value");
        assertEquals("{\"items\":[[\"same value\"],[\"same value\"]]}",
                AutologOutput.render(Map.of("items", List.of(shared, shared)), true));
    }

    @Test
    void preservesChildFieldsWhenTheyHideParentFieldsAndOmitsStaticAndSyntheticFields() {
        var input = new Child();
        assertSame(this, input.owner());

        String output = AutologOutput.render(Map.of("input", input), true);

        assertTrue(output.contains("\"channel\":\"child\""));
        assertTrue(output.contains("\"parentOnly\":\"base\""));
        assertFalse(output.contains("parent channel"));
        assertFalse(output.contains("staticValue"));
        assertFalse(output.contains("this$0"));
    }

    private enum State {
        READY
    }

    private static class Parent {
        private static final String staticValue = "static data";
        private final String channel = "parent channel";
        private final String parentOnly = "base";
    }

    private final class Child extends Parent {
        private final String channel = "child";

        AutologOutputTest owner() {
            return AutologOutputTest.this;
        }
    }
}
