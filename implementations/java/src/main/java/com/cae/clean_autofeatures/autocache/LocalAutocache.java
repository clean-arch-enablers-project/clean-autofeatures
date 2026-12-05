package com.cae.clean_autofeatures.autocache;

import com.cae.clean_autofeatures.autocache.annotations.Autocache;
import com.cae.clean_execution_context.ExecutionContext;
import com.cae.clean_execution_context.Unit;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;

import java.util.LinkedHashMap;
import java.util.Optional;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.function.LongSupplier;

/**
 * A thread-safe, in-memory cache for one operation.
 * Entries expire a fixed time after insertion. Writes enforce capacity immediately.
 * Each scheduled purge records its own local execution context and a purge step.
 * The built-in scheduler uses the TTL cleanup interval.
 * Call {@link #close()} when the owning integration releases this cache.
 * @param <V> the result type
 */
public final class LocalAutocache<V> implements Cache<V> {

    private static final ScheduledThreadPoolExecutor CLEANUP_EXECUTOR = createCleanupExecutor();

    private final LinkedHashMap<String, Entry<V>> entries = new LinkedHashMap<>(16, 0.75f, true);
    private final LongSupplier nanoTime;
    private final long ttlNanos;
    private final int capacity;
    private final AutocacheEvictionTypes evictionType;
    private final ScheduledFuture<?> cleanup;
    private boolean closed;

    /**
     * Creates an empty cache. Expiration cleanup uses the annotation's TTL cleanup interval.
     * @param configuration the cache settings for the operation
     * @throws InternalMappedException if the configuration is missing or its TTL, capacity, or cleanup interval is invalid
     */
    public LocalAutocache(Autocache configuration) {
        this(configuration, System::nanoTime);
    }

    LocalAutocache(Autocache configuration, LongSupplier nanoTime) {
        var settings = requireValidSettings(configuration);
        int cleanupInterval = requireCleanupInterval(settings.ttlBasedCleanupFrequency());
        this.nanoTime = nanoTime;
        this.ttlNanos = settings.ttlTimeUnit().toNanos(settings.ttl());
        this.capacity = settings.size();
        this.evictionType = settings.evictionType();
        this.cleanup = CLEANUP_EXECUTOR.scheduleWithFixedDelay(this::purgeExpired,
                cleanupInterval, cleanupInterval, settings.ttlBasedCleanupFrequencyTimeUnit());
    }

    private static Autocache requireValidSettings(Autocache configuration) {
        var settings = Optional.ofNullable(configuration)
                .orElseThrow(() -> new InternalMappedException("Autocache needs a valid configuration", "It was null"));
        if (settings.ttl() < 0) {
            throw new InternalMappedException("Autocache TTL must be nonnegative");
        }
        if (settings.size() < 1) {
            throw new InternalMappedException("Autocache capacity must be positive");
        }
        return settings;
    }

    private static int requireCleanupInterval(int cleanupInterval) {
        if (cleanupInterval < 1) {
            throw new InternalMappedException("Autocache TTL cleanup interval must be positive");
        }
        return cleanupInterval;
    }

    /**
     * {@inheritDoc}
     * @throws InternalMappedException if the key is null or the cache is closed
     */
    @Override
    public Optional<V> get(String key, Unit currentUnit) {
        return this.lookup(requireKey(key));
    }

    /**
     * {@inheritDoc}
     * @throws InternalMappedException if the key is null or the cache is closed
     */
    @Override
    public void put(
        String key,
        V value,
        Unit currentUnit) {
        this.store(requireKey(key), value);
    }

    private synchronized Optional<V> lookup(String key) {
        this.requireOpen();
        var entry = this.entries.get(key);
        if (entry == null) {
            return Optional.empty();
        }
        if (this.isExpired(entry, this.nanoTime.getAsLong())) {
            this.entries.remove(key);
            return Optional.empty();
        }
        entry.reads++;
        return Optional.of(entry.value);
    }

    private synchronized void store(String key, V value) {
        this.requireOpen();
        if (value == null) {
            return;
        }
        long now = this.nanoTime.getAsLong();
        this.removeExpiredEntries(now);
        if (this.entries.containsKey(key)) {
            return;
        }
        this.evictIfFull();
        this.entries.put(key, new Entry<>(value, now));
    }

    private void evictIfFull() {
        if (this.entries.size() == this.capacity) {
            var key = this.evictionType == AutocacheEvictionTypes.LFU
                    ? this.leastFrequentlyUsedKey()
                    : this.entries.firstEntry().getKey();
            this.entries.remove(key);
        }
    }

    private String leastFrequentlyUsedKey() {
        var candidate = this.entries.firstEntry();
        for (var entry : this.entries.entrySet()) {
            if (entry.getValue().reads < candidate.getValue().reads) {
                candidate = entry;
            }
        }
        return candidate.getKey();
    }

    ExecutionContext purgeExpired() {
        var context = ExecutionContext.ofRandomCorrelationId(null);
        var flow = context.startInnerFlowAsLocal("autocache-ttl-cleanup");
        var step = flow.addLocalStepOf("purge-expired-entries");
        int removed;
        try {
            removed = this.purgeExpiredEntries();
        } catch (RuntimeException failure) {
            step.complete(failure);
            flow.complete(failure);
            throw failure;
        }
        step.complete(removed);
        flow.complete();
        return context;
    }

    private synchronized int purgeExpiredEntries() {
        int previousSize = this.entries.size();
        this.removeExpiredEntries(this.nanoTime.getAsLong());
        return previousSize - this.entries.size();
    }

    private void removeExpiredEntries(long now) {
        this.entries.values().removeIf(entry -> this.isExpired(entry, now));
    }

    private boolean isExpired(Entry<V> entry, long now) {
        return now - entry.storedAt >= this.ttlNanos;
    }

    /** Cancels this cache's scheduled cleanup and releases its cached results. */
    @Override
    public synchronized void close() {
        this.closed = true;
        this.cleanup.cancel(false);
        this.entries.clear();
    }

    private void requireOpen() {
        if (this.closed) {
            throw new InternalMappedException("Autocache is closed");
        }
    }

    private static String requireKey(String key) {
        return Optional.ofNullable(key)
                .orElseThrow(() -> new InternalMappedException("Autocache needs a valid cache key", "It was null"));
    }

    private static ScheduledThreadPoolExecutor createCleanupExecutor() {
        var executor = new ScheduledThreadPoolExecutor(
                1, Thread.ofPlatform().daemon().name("Autocache-Cleanup-", 1).factory());
        executor.setRemoveOnCancelPolicy(true);
        return executor;
    }

    private static final class Entry<V> {
        private final V value;
        private final long storedAt;
        private long reads;

        private Entry(V value, long storedAt) {
            this.value = value;
            this.storedAt = storedAt;
        }
    }
}
