package com.cae.clean_autofeatures.autocache;

import com.cae.clean_autofeatures.autocache.annotations.AutocacheKey;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AutocacheKeyExtractorTest {

    @Test
    void supportsExplicitKeysAndAnnotatedInputMembers() {
        assertEquals("default", AutocacheKeyExtractor.extract("default"));
        assertEquals("SKU-42", AutocacheKeyExtractor.extract(new InventoryQuery("SKU-42")));
        assertEquals("warehouse-1/SKU-42",
                AutocacheKeyExtractor.extract(new WarehouseQuery("warehouse-1", "SKU-42")));
    }

    @Test
    void rejectsAbsentAndInvalidKeys() {
        assertThrows(InternalMappedException.class, () -> AutocacheKeyExtractor.extract(null));
        assertThrows(InternalMappedException.class, () -> AutocacheKeyExtractor.extract(new Object()));
        assertThrows(InternalMappedException.class, () -> AutocacheKeyExtractor.extract(new InventoryQuery(null)));
        assertThrows(InternalMappedException.class, () -> AutocacheKeyExtractor.extract(new NumericKey(1)));
        assertThrows(InternalMappedException.class, () -> AutocacheKeyExtractor.extract(new AmbiguousKey("a", "b")));
        assertThrows(InternalMappedException.class, () -> AutocacheKeyExtractor.extract(new KeyWithArgument()));
        assertThrows(InternalMappedException.class, () -> AutocacheKeyExtractor.extract(new NumericKeyMethod()));
    }

    @Test
    void reportsAKeyMethodFailureWithTheOriginalCause() {
        var cause = new IllegalStateException("Failed to assemble the cache key");

        var failure = assertThrows(InternalMappedException.class,
                () -> AutocacheKeyExtractor.extract(new BrokenKey(cause)));

        assertSame(cause, failure.getCause().getCause());
    }

    private record InventoryQuery(@AutocacheKey String sku) {
    }

    private record WarehouseQuery(String warehouse, String sku) {
        @AutocacheKey
        private String key() {
            return this.warehouse + "/" + this.sku;
        }
    }

    private record NumericKey(@AutocacheKey int value) {
    }

    private record AmbiguousKey(@AutocacheKey String first, @AutocacheKey String second) {
    }

    private static final class KeyWithArgument {
        @AutocacheKey
        String key(String suffix) {
            return "key-" + suffix;
        }
    }

    private static final class NumericKeyMethod {
        @AutocacheKey
        int key() {
            return 1;
        }
    }

    private record BrokenKey(IllegalStateException cause) {
        @AutocacheKey
        String key() {
            throw this.cause;
        }
    }
}
