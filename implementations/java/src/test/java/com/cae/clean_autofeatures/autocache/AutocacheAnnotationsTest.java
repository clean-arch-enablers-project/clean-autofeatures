package com.cae.clean_autofeatures.autocache;

import com.cae.clean_autofeatures.autocache.annotations.Autocache;
import com.cae.clean_autofeatures.autocache.annotations.AutocacheKey;
import com.cae.clean_autofeatures.autocache.AutocacheEvictionTypes;
import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AutocacheAnnotationsTest {

    @Test
    void preservesTheFrameworkDefaultsForTypeDeclarations() {
        var policy = InventoryPort.class.getAnnotation(Autocache.class);

        assertNotNull(policy);
        assertEquals(30, policy.ttl());
        assertEquals(TimeUnit.SECONDS, policy.ttlTimeUnit());
        assertEquals(AutocacheEvictionTypes.LRU, policy.evictionType());
        assertEquals(5, policy.ttlBasedCleanupFrequency());
        assertEquals(TimeUnit.MINUTES, policy.ttlBasedCleanupFrequencyTimeUnit());
        assertEquals(50, policy.size());
        assertEquals(250, policy.evictionBasedCleanupFrequency());
        assertEquals(TimeUnit.MILLISECONDS, policy.evictionBasedCleanupFrequencyTimeUnit());
    }

    @Test
    void exposesAnExplicitPolicyDeclaredOnAMethod() throws NoSuchMethodException {
        var policy = InventoryPort.class.getMethod("quantity", InventoryQuery.class).getAnnotation(Autocache.class);

        assertNotNull(policy);
        assertEquals(10, policy.ttl());
        assertEquals(TimeUnit.MINUTES, policy.ttlTimeUnit());
        assertEquals(AutocacheEvictionTypes.LFU, policy.evictionType());
        assertEquals(20, policy.size());
    }

    @Test
    void exposesKeyDeclarationsOnFieldsMethodsAndRecordComponents() throws ReflectiveOperationException {
        assertTrue(InventoryQuery.class.getDeclaredField("sku").isAnnotationPresent(AutocacheKey.class));
        assertTrue(WarehouseQuery.class.getDeclaredMethod("key").isAnnotationPresent(AutocacheKey.class));
        assertTrue(InventoryQuery.class.getRecordComponents()[0].isAnnotationPresent(AutocacheKey.class));
    }

    @Autocache(ttl = 30, ttlTimeUnit = TimeUnit.SECONDS, evictionType = AutocacheEvictionTypes.LRU)
    private interface InventoryPort {
        @Autocache(ttl = 10, ttlTimeUnit = TimeUnit.MINUTES, evictionType = AutocacheEvictionTypes.LFU, size = 20)
        int quantity(InventoryQuery query);
    }

    private record InventoryQuery(@AutocacheKey String sku) {
    }

    private record WarehouseQuery(String warehouse, String sku) {
        @AutocacheKey
        String key() {
            return this.warehouse + "/" + this.sku;
        }
    }
}
