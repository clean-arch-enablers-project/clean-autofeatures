package com.cae.clean_autofeatures.autocache;

import com.cae.clean_autofeatures.DuringExecutionAutofeature;
import com.cae.clean_autofeatures.autocache.annotations.Autocache;
import com.cae.clean_execution_context.Unit;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;

import java.util.Optional;

/** Creates local caches and reads or stores results using the current unit's input. */
public final class AutocacheEngine implements DuringExecutionAutofeature {

    /** Shared engine for cache creation, lookups, and writes. */
    public static final AutocacheEngine SINGLETON = new AutocacheEngine();

    private AutocacheEngine() {}

    /**
     * Creates a fresh local cache using the declared settings.
     * @param configuration the caching annotation for the operation
     * @param <V> the cached result type
     * @return an empty local cache that the caller owns and must release with {@link Cache#close()}
     * @throws InternalMappedException if the configuration is null or invalid
     */
    public <V> Cache<V> createLocalCache(Autocache configuration) {
        return new LocalAutocache<>(configuration);
    }

    /**
     * Extracts the cache key from the current unit's input and queries the supplied cache.
     * Annotates the unit with the lookup outcome.
     * @param currentUnit the flow or step whose input identifies the result
     * @param cache the cache for the current operation
     * @param <V> the cached result type
     * @return the cache's result, or empty on a miss
     * @throws InternalMappedException if an argument is null or the unit has no valid cache key
     */
    public <V> Optional<V> get(Unit currentUnit, Cache<V> cache) {
        requireCache(cache);
        var key = resolveKey(currentUnit);
        try {
            var result = cache.get(key, currentUnit);
            currentUnit.addAnnotation(result.isPresent() ? "autocache: hit" : "autocache: miss");
            return result;
        } catch (RuntimeException failure) {
            currentUnit.addAnnotation("autocache: lookup failed");
            throw failure;
        }
    }

    /**
     * Stores the result of the current operation using the key from its input.
     * Annotates the unit with the write outcome.
     * @param currentUnit the flow or step whose input identifies the result
     * @param cache the cache for the current operation
     * @param result the successfully produced result, or null to skip storage
     * @param <V> the cached result type
     * @throws InternalMappedException if the unit or cache is null or the unit has no valid cache key
     */
    public <V> void put(
        Unit currentUnit,
        Cache<V> cache,
        V result) {
        requireCache(cache);
        var key = resolveKey(currentUnit);
        try {
            cache.put(key, result, currentUnit);
        } catch (RuntimeException failure) {
            currentUnit.addAnnotation("autocache: write failed");
            throw failure;
        }
        currentUnit.addAnnotation(result == null ? "autocache: write skipped" : "autocache: write completed");
    }

    private static void requireCache(Cache<?> cache) {
        Optional.ofNullable(cache).orElseThrow(() -> new InternalMappedException("Cache is null"));
    }

    private static String resolveKey(Unit currentUnit) {
        var unit = Optional.ofNullable(currentUnit)
                .orElseThrow(() -> new InternalMappedException("Autocache needs a current Unit", "It was null"));
        return AutocacheKeyExtractor.extract(unit.getInput().orElse(null));
    }
}
