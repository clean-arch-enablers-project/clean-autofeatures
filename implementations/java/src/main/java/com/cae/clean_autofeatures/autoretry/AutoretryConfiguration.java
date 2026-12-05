package com.cae.clean_autofeatures.autoretry;

import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;
import com.cae.clean_trier.RetryNotifier;
import com.cae.clean_trier.retry.RetrySubscriber;

import java.util.Optional;

/** Configures retry notifications through Trier's application-wide notifier. */
public final class AutoretryConfiguration {

    /** Shared configuration for retry notification subscribers. */
    public static final AutoretryConfiguration SINGLETON = new AutoretryConfiguration();

    private AutoretryConfiguration() {
    }

    /**
     * Registers a subscriber for all Trier invocations. Adding the same subscriber again has no effect.
     * Subscribers run synchronously before each retry delay and may receive calls from concurrent invocations.
     * @param subscriber the retry notification observer
     * @return this configuration
     * @throws InternalMappedException if the subscriber is null
     */
    public AutoretryConfiguration addRetrySubscriber(RetrySubscriber subscriber) {
        RetryNotifier.SINGLETON.subscribe(requireSubscriber(subscriber));
        return this;
    }

    /**
     * Removes a subscriber from the shared Trier notifier.
     * @param subscriber the registered observer to remove
     * @return this configuration
     * @throws InternalMappedException if the subscriber is null
     */
    public AutoretryConfiguration removeRetrySubscriber(RetrySubscriber subscriber) {
        RetryNotifier.SINGLETON.unsubscribe(requireSubscriber(subscriber));
        return this;
    }

    private static RetrySubscriber requireSubscriber(RetrySubscriber subscriber) {
        return Optional.ofNullable(subscriber)
                .orElseThrow(() -> new InternalMappedException("Autoretry needs a valid RetrySubscriber", "It was null"));
    }
}
