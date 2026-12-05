package com.cae.clean_autofeatures.autonotify;

import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AutonotifyConfigurationTest {

    @Test
    void configuresDeliveryAndNotificationCriteria() {
        var configuration = new AutonotifyConfiguration();
        Executor executor = Runnable::run;

        assertTrue(configuration.isAsync());
        assertSame(DefaultAutonotifyExecutor.SINGLETON, configuration.getExecutor());
        assertTrue(configuration.getLatencyThresholdMillis().isEmpty());
        assertFalse(configuration.isNotifyUnexpectedExceptions());

        assertSame(configuration, configuration.setExecutor(executor)
                .setAsync(false)
                .setNotifyUnexpectedExceptions(true)
                .setLatencyThresholdMillis(0));
        assertSame(executor, configuration.getExecutor());
        assertFalse(configuration.isAsync());
        assertTrue(configuration.isNotifyUnexpectedExceptions());
        assertEquals(0L, configuration.getLatencyThresholdMillis().orElseThrow());
        assertSame(configuration, configuration.clearLatencyThreshold());
        assertTrue(configuration.getLatencyThresholdMillis().isEmpty());
    }

    @Test
    void exposesImmutableSnapshotsOfWritersAndExceptionTypes() {
        var configuration = new AutonotifyConfiguration();
        NotificationWriter firstWriter = notification -> { };
        NotificationWriter secondWriter = notification -> { };
        var writers = configuration.addNotificationWriter(firstWriter).getNotificationWriters();
        var types = configuration.addExceptionType(IllegalStateException.class).getExceptionTypes();

        configuration.addNotificationWriter(secondWriter)
                .addExceptionType(IllegalStateException.class)
                .addExceptionType(IllegalArgumentException.class);

        assertEquals(List.of(firstWriter), writers);
        assertEquals(List.of(firstWriter, secondWriter), configuration.getNotificationWriters());
        assertEquals(Set.of(IllegalStateException.class), types);
        assertEquals(Set.of(IllegalStateException.class, IllegalArgumentException.class),
                configuration.getExceptionTypes());
        assertThrows(UnsupportedOperationException.class, () -> writers.add(secondWriter));
        assertThrows(UnsupportedOperationException.class, () -> types.add(IllegalArgumentException.class));
    }

    @Test
    void rejectsInvalidConfigurationValues() {
        var configuration = new AutonotifyConfiguration();

        assertThrows(InternalMappedException.class, () -> configuration.setLatencyThresholdMillis(-1));
        assertThrows(InternalMappedException.class, () -> configuration.addExceptionType(null));
        assertThrows(InternalMappedException.class, () -> configuration.addNotificationWriter(null));
        assertThrows(InternalMappedException.class, () -> configuration.addLazyNotificationWriter(null));
        assertThrows(InternalMappedException.class, () -> configuration.setExecutor(null));
    }
}
