package com.cae.clean_autofeatures.autoretry;

import com.cae.clean_autofeatures.autoretry.annotations.Autoretry;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;
import com.cae.clean_trier.Trier;
import com.cae.clean_trier.retry.NoRetriesLeftException;
import com.cae.clean_trier.retry.RetryNotification;
import com.cae.clean_trier.retry.RetrySubscriber;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AutoretryConfigurationTest {

    @Test
    void reportsPermittedRetriesFromAConvertedDeclarationUntilTheSubscriberIsRemoved() throws NoSuchMethodException {
        var configuration = AutoretryConfiguration.SINGLETON;
        var notifications = new ArrayList<RetryNotification>();
        RetrySubscriber subscriber = notifications::add;
        var failure = new IllegalStateException("Temporary failure");
        Runnable action = () -> { throw failure; };
        var operation = InventoryPort.class.getDeclaredMethod("load");
        var builder = Trier.of(action);
        RetryPolicyConverter.convert(operation.getAnnotation(Autoretry.class)).forEach(builder::retryOn);
        var trier = builder.onUnexpectedExceptions(cause -> new InternalMappedException("Unexpected failure", cause));

        try {
            assertSame(configuration, configuration.addRetrySubscriber(subscriber).addRetrySubscriber(subscriber));
            assertThrows(NoRetriesLeftException.class, trier::execute);
        } finally {
            configuration.removeRetrySubscriber(subscriber);
        }

        assertSame(configuration, configuration.removeRetrySubscriber(subscriber));
        assertThrows(NoRetriesLeftException.class, trier::execute);
        assertEquals(List.of(new RetryNotification(failure, 1)), notifications);
    }

    @Test
    void rejectsMissingRetrySubscribers() {
        var configuration = AutoretryConfiguration.SINGLETON;

        assertThrows(InternalMappedException.class, () -> configuration.addRetrySubscriber(null));
        assertThrows(InternalMappedException.class, () -> configuration.removeRetrySubscriber(null));
    }

    private interface InventoryPort {

        @Autoretry(@Autoretry.Policy(exceptionType = IllegalStateException.class,
                maxRetries = 1, baseTime = 0, timeUnit = TimeUnit.MILLISECONDS))
        void load();
    }
}
