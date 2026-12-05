package com.cae.clean_autofeatures.autocache;

import com.cae.clean_autofeatures.autocache.annotations.Autocache;
import com.cae.clean_autofeatures.autocache.annotations.AutocacheKey;
import com.cae.clean_execution_context.Direction;
import com.cae.clean_execution_context.ExecutionContext;
import com.cae.clean_execution_context.StepUnit;
import com.cae.clean_execution_context.Unit;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AutocacheEngineTest {

    @Test
    void createsIndependentLocalCachesFromTheSameDeclaration() {
        var engine = AutocacheEngine.SINGLETON;
        var configuration = InventoryPort.class.getAnnotation(Autocache.class);
        Cache<Integer> first = engine.createLocalCache(configuration);

        try (first; Cache<Integer> second = engine.createLocalCache(configuration)) {
            first.put("SKU-42", 42, null);

            assertEquals(Optional.of(42), first.get("SKU-42", null));
            assertTrue(second.get("SKU-42", null).isEmpty());
        }

        assertThrows(InternalMappedException.class, () -> first.get("SKU-42", null));
    }

    @Test
    void looksUpTheCurrentStepsKeyThroughTheSuppliedCache() {
        var context = ExecutionContext.of("request-42");
        var flow = context.startInnerFlowAsLocal("checkout", "cart-id");
        var step = flow.addOutboundStepOf("lookup-inventory", new InventoryQuery("SKU-42"));
        var cache = new RecordingCache();

        try (cache) {
            assertEquals(Optional.of(42), AutocacheEngine.SINGLETON.get(step, cache));
        }
        assertEquals("SKU-42", cache.key);
        assertSame(step, cache.currentUnit);
        assertEquals(1, cache.lookups);
        assertEquals(0, cache.writes);
        assertEquals(List.of("autocache: hit"), step.getAnnotations());
        assertTrue(flow.getAnnotations().isEmpty());
    }

    @Test
    void storesTheSuppliedResultUnderTheCurrentStepsKey() {
        var context = ExecutionContext.of("request-42");
        var flow = context.startInnerFlowAsLocal("checkout", "cart-id");
        var step = flow.addOutboundStepOf("lookup-inventory", new InventoryQuery("SKU-42"));
        var cache = new RecordingCache();

        AutocacheEngine.SINGLETON.put(step, cache, 42);

        assertEquals("SKU-42", cache.key);
        assertEquals(42, cache.value);
        assertSame(step, cache.currentUnit);
        assertEquals(1, cache.writes);
        assertEquals(0, cache.lookups);
        assertEquals(List.of("autocache: write completed"), step.getAnnotations());
    }

    @Test
    void annotatesLocalCacheOperationsOnTheCurrentUnit() {
        var context = ExecutionContext.of("request-42");
        var flow = context.startInnerFlowAsLocal("lookup-inventory", "SKU-42");

        try (Cache<Integer> cache = AutocacheEngine.SINGLETON.createLocalCache(
                InventoryPort.class.getAnnotation(Autocache.class))) {
            assertTrue(AutocacheEngine.SINGLETON.get(flow, cache).isEmpty());
            AutocacheEngine.SINGLETON.put(flow, cache, null);
            AutocacheEngine.SINGLETON.put(flow, cache, 42);
            assertEquals(Optional.of(42), AutocacheEngine.SINGLETON.get(flow, cache));
        }

        assertEquals(List.of("autocache: miss", "autocache: write skipped",
                "autocache: write completed", "autocache: hit"), flow.getAnnotations());
        assertTrue(flow.getSteps().isEmpty());
    }

    @Test
    void annotatesAndPropagatesFailuresForAStepWithNoExecutionContext() {
        var step = new StepUnit();
        step.setIdAndStartTracking("lookup-inventory", Direction.OUTBOUND, "SKU-42");
        var failure = new IllegalStateException("Cache unavailable");
        Cache<Integer> cache = new Cache<>() {
            @Override
            public Optional<Integer> get(String key, Unit currentUnit) {
                throw failure;
            }

            @Override
            public void put(
                String key,
                Integer value,
                Unit currentUnit) {
                throw failure;
            }
        };

        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> AutocacheEngine.SINGLETON.get(step, cache)));
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> AutocacheEngine.SINGLETON.put(step, cache, 42)));
        assertEquals(List.of("autocache: lookup failed", "autocache: write failed"), step.getAnnotations());
    }

    @Test
    void rejectsMissingArgumentsAndInvalidKeysBeforeLookingUpAResult() {
        var context = ExecutionContext.of("request-42");
        var flow = context.startInnerFlowAsLocal("checkout", "cart-id");
        var withoutInput = flow.addOutboundStepOf("lookup");
        var withoutKey = flow.addOutboundStepOf("lookup", new Object());
        var cache = new RecordingCache();
        var engine = AutocacheEngine.SINGLETON;

        assertThrows(InternalMappedException.class, () -> engine.get(null, cache));
        assertThrows(InternalMappedException.class, () -> engine.get(flow, null));
        assertThrows(InternalMappedException.class, () -> engine.get(withoutInput, cache));
        assertThrows(InternalMappedException.class, () -> engine.get(withoutKey, cache));
        assertThrows(InternalMappedException.class, () -> engine.put(flow, null, 42));
        assertThrows(InternalMappedException.class, () -> engine.put(withoutKey, cache, 42));
        assertEquals(0, cache.lookups);
        assertEquals(0, cache.writes);
    }

    @Autocache(ttl = 1, ttlTimeUnit = TimeUnit.MINUTES, evictionType = AutocacheEvictionTypes.LRU)
    private interface InventoryPort {
    }

    private record InventoryQuery(@AutocacheKey String sku) {
    }

    private static final class RecordingCache implements Cache<Integer> {
        private String key;
        private Integer value;
        private Unit currentUnit;
        private int lookups;
        private int writes;

        @Override
        public Optional<Integer> get(String key, Unit currentUnit) {
            this.key = key;
            this.currentUnit = currentUnit;
            this.lookups++;
            return Optional.of(42);
        }

        @Override
        public void put(
            String key,
            Integer value,
            Unit currentUnit) {
            this.key = key;
            this.value = value;
            this.currentUnit = currentUnit;
            this.writes++;
        }
    }
}
