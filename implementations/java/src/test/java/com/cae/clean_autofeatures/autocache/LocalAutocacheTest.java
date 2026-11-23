package com.cae.clean_autofeatures.autocache;

import com.cae.clean_autofeatures.autocache.annotations.Autocache;
import com.cae.clean_execution_context.Direction;
import com.cae.clean_execution_context.StepUnit;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalAutocacheTest {

    @Test
    void keepsTheFirstLiveResultForAKey() {
        var step = new StepUnit();
        step.setIdAndStartTracking("lookup-inventory", Direction.OUTBOUND);

        try (var cache = new LocalAutocache<Integer>(Lru.class.getAnnotation(Autocache.class))) {
            assertTrue(cache.get("sku", step).isEmpty());
            cache.put("sku", 42, step);
            cache.put("sku", 11, step);
            cache.put("uncached", null, step);
            assertEquals(Optional.of(42), cache.get("sku", step));
            assertTrue(cache.get("uncached", step).isEmpty());
        }
    }

    @Test
    void expiresAtTheTtlBoundaryAndAcceptsAReplacement() {
        var time = new AtomicLong();
        try (var cache = new LocalAutocache<String>(Lru.class.getAnnotation(Autocache.class), time::get)) {
            cache.put("a", "original", null);
            time.set(TimeUnit.MINUTES.toNanos(1) - 1);
            assertEquals(Optional.of("original"), cache.get("a", null));
            time.incrementAndGet();
            assertTrue(cache.get("a", null).isEmpty());

            cache.put("a", "replacement", null);
            cache.purgeExpired();
            assertEquals(Optional.of("replacement"), cache.get("a", null));
        }
    }

    @Test
    void purgesExpiredEntriesBeforeEvictingLiveEntriesAndReplacesExpiredKeysOnWrite() {
        var time = new AtomicLong();
        try (var cache = new LocalAutocache<String>(Lru.class.getAnnotation(Autocache.class), time::get)) {
            cache.put("a", "old", null);
            time.set(TimeUnit.SECONDS.toNanos(30));
            cache.put("b", "live", null);
            cache.get("a", null);
            time.set(TimeUnit.MINUTES.toNanos(1));
            cache.put("a", "replacement", null);

            assertEquals(Optional.of("live"), cache.get("b", null));
            assertEquals(Optional.of("replacement"), cache.get("a", null));
        }
    }

    @Test
    void evictsTheLeastRecentlyUsedEntryAtCapacity() {
        try (var cache = new LocalAutocache<String>(Lru.class.getAnnotation(Autocache.class))) {
            cache.put("a", "first", null);
            cache.put("b", "second", null);
            cache.get("a", null);
            cache.put("c", "third", null);

            assertTrue(cache.get("b", null).isEmpty());
            assertEquals(Optional.of("first"), cache.get("a", null));
            assertEquals(Optional.of("third"), cache.get("c", null));
        }
    }

    @Test
    void evictsTheLeastFrequentlyUsedEntryAndBreaksTiesByRecency() {
        try (var cache = new LocalAutocache<String>(Lfu.class.getAnnotation(Autocache.class))) {
            cache.put("a", "first", null);
            cache.put("b", "second", null);
            cache.get("a", null);
            cache.get("a", null);
            cache.get("b", null);
            cache.put("c", "third", null);

            assertTrue(cache.get("b", null).isEmpty());
            cache.get("c", null);
            cache.get("c", null);
            cache.put("d", "fourth", null);

            assertTrue(cache.get("a", null).isEmpty());
            assertEquals(Optional.of("third"), cache.get("c", null));
            assertEquals(Optional.of("fourth"), cache.get("d", null));
        }
    }

    @Test
    void acceptsParallelWritesWithoutExceedingCapacity() throws Exception {
        try (var cache = new LocalAutocache<Integer>(Lfu.class.getAnnotation(Autocache.class));
             var executor = Executors.newFixedThreadPool(4)) {
            var writes = IntStream.range(0, 40).<Callable<Void>>mapToObj(key -> () -> {
                cache.put(Integer.toString(key), key, null);
                return null;
            }).toList();
            for (var task : executor.invokeAll(writes)) {
                task.get();
            }

            long stored = IntStream.range(0, 40)
                    .filter(key -> cache.get(Integer.toString(key), null).isPresent())
                    .count();
            assertEquals(2, stored);
        }
    }

    @Test
    void rejectsNullKeysInDirectStorageCalls() {
        try (var cache = new LocalAutocache<String>(Lru.class.getAnnotation(Autocache.class))) {
            assertThrows(InternalMappedException.class, () -> cache.get(null, null));
            assertThrows(InternalMappedException.class, () -> cache.put(null, "value", null));
        }
    }

    @Test
    void recordsThePurgeAsItsOwnCompletedFlow() {
        var time = new AtomicLong();
        try (var cache = new LocalAutocache<String>(Lru.class.getAnnotation(Autocache.class), time::get)) {
            cache.put("expired", "old", null);
            time.set(TimeUnit.SECONDS.toNanos(30));
            cache.put("live", "still valid", null);
            time.set(TimeUnit.MINUTES.toNanos(1));

            var cleanup = cache.purgeExpired();
            var flow = cleanup.getInnerFlow();
            var step = flow.getSteps().getFirst();

            assertTrue(flow.wasSuccessful());
            assertEquals("autocache-ttl-cleanup", flow.getId());
            assertEquals(1, flow.getSteps().size());
            assertEquals("purge-expired-entries", step.getId());
            assertTrue(step.wasSuccessful());
            assertEquals(1, step.getOutput().orElseThrow());
            assertTrue(cache.get("expired", null).isEmpty());
            assertEquals(Optional.of("still valid"), cache.get("live", null));
            assertNotEquals(cleanup.getCorrelationId(), cache.purgeExpired().getCorrelationId());
        }
    }

    @Test
    void propagatesCleanupFailures() {
        var failure = new IllegalStateException("Clock is unavailable");
        try (var cache = new LocalAutocache<String>(Lru.class.getAnnotation(Autocache.class), () -> {
            throw failure;
        })) {
            assertSame(failure, assertThrows(IllegalStateException.class, cache::purgeExpired));
        }
    }

    @Test
    void releasesTheCacheOnCloseAndRejectsFurtherOperations() {
        var cache = new LocalAutocache<String>(Lru.class.getAnnotation(Autocache.class));
        try (cache) {
            cache.put("a", "value", null);
        }

        assertThrows(InternalMappedException.class, () -> cache.get("a", null));
        assertThrows(InternalMappedException.class, () -> cache.put("a", "replacement", null));
    }

    @Test
    void rejectsInvalidCacheSettingsBeforeSchedulingCleanup() {
        assertThrows(InternalMappedException.class, () -> new LocalAutocache<>(null));
        assertThrows(InternalMappedException.class,
                () -> new LocalAutocache<>(InvalidTtl.class.getAnnotation(Autocache.class)));
        assertThrows(InternalMappedException.class,
                () -> new LocalAutocache<>(InvalidCapacity.class.getAnnotation(Autocache.class)));
        assertThrows(InternalMappedException.class,
                () -> new LocalAutocache<>(InvalidCleanupInterval.class.getAnnotation(Autocache.class)));
    }

    @Autocache(ttl = 1, ttlTimeUnit = TimeUnit.MINUTES, evictionType = AutocacheEvictionTypes.LRU, size = 2)
    private interface Lru {
    }

    @Autocache(ttl = 1, ttlTimeUnit = TimeUnit.MINUTES, evictionType = AutocacheEvictionTypes.LFU, size = 2)
    private interface Lfu {
    }

    @Autocache(ttl = -1, ttlTimeUnit = TimeUnit.MINUTES, evictionType = AutocacheEvictionTypes.LRU)
    private interface InvalidTtl {
    }

    @Autocache(ttl = 1, ttlTimeUnit = TimeUnit.MINUTES, evictionType = AutocacheEvictionTypes.LRU, size = 0)
    private interface InvalidCapacity {
    }

    @Autocache(ttl = 1, ttlTimeUnit = TimeUnit.MINUTES, evictionType = AutocacheEvictionTypes.LRU,
            ttlBasedCleanupFrequency = 0)
    private interface InvalidCleanupInterval {
    }
}
