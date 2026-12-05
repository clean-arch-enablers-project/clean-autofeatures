package com.cae.clean_autofeatures.autocache;

import com.cae.clean_execution_context.Unit;

import java.util.Optional;

/**
 * Stores reusable results for one cached operation.
 * @param <V> the result type
 */
public interface Cache<V> extends AutoCloseable {

    /**
     * Looks up a reusable result.
     * @param key the cache key
     * @param currentUnit the unit that requested the lookup, or null for direct storage use
     * @return the cached result, or empty on a miss
     */
    Optional<V> get(String key, Unit currentUnit);

    /**
     * Stores a result when the key has no live entry.
     * @param key the cache key
     * @param value the result to store, or null to skip storage
     * @param currentUnit the unit that produced the result, or null for direct storage use
     */
    void put(
        String key,
        V value,
        Unit currentUnit);

    /** Releases any resources owned by the cache. Override when the implementation requires cleanup. */
    @Override
    default void close() {
    }
}
