package com.cae.clean_autofeatures.autonotify;

import com.cae.clean_initializers.Lazy;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;

import java.util.*;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

/** Holds notification criteria, writers, and delivery settings. */
public final class AutonotifyConfiguration {

    /** Configuration used by the shared Autonotify engine. */
    public static final AutonotifyConfiguration SINGLETON = new AutonotifyConfiguration();

    private final List<NotificationWriter> notificationWriters = new ArrayList<>();
    private final Set<Class<? extends Exception>> exceptionTypes = new LinkedHashSet<>();
    private Long latencyThresholdMillis;
    private boolean notifyUnexpectedExceptions;
    private boolean async = true;
    private Executor executor = DefaultAutonotifyExecutor.SINGLETON;

    /** Creates a configuration with no writers or criteria and asynchronous delivery enabled. */
    public AutonotifyConfiguration() {
    }

    /**
     * Appends a notification writer in registration order.
     * @param writer the application writer
     * @return this configuration
     * @throws InternalMappedException if the writer is null
     */
    public synchronized AutonotifyConfiguration addNotificationWriter(NotificationWriter writer) {
        this.notificationWriters.add(Optional.ofNullable(writer)
                .orElseThrow(() -> new InternalMappedException("Autonotify needs a valid NotificationWriter", "It was null")));
        return this;
    }

    /**
     * Appends a writer that is created on first delivery and reused for later notifications.
     * @param factory the supplier of a non-null writer
     * @return this configuration
     * @throws InternalMappedException if the supplier is null
     */
    public AutonotifyConfiguration addLazyNotificationWriter(Supplier<? extends NotificationWriter> factory) {
        var supplier = Optional.ofNullable(factory)
                .orElseThrow(() -> new InternalMappedException("Autonotify needs a valid writer supplier", "It was null"));
        var writer = Lazy.loadingOf("Autonotify writer", () -> Optional.ofNullable(supplier.get())
                .orElseThrow(() -> new InternalMappedException("Autonotify writer supplier returned null")));
        return this.addNotificationWriter(notification -> writer.get().writeNotification(notification));
    }

    /**
     * Returns an immutable snapshot of the writers.
     * @return the registered writers in delivery order
     */
    public synchronized List<NotificationWriter> getNotificationWriters() {
        return List.copyOf(this.notificationWriters);
    }

    /**
     * Enables notifications for a unit whose elapsed time exceeds the threshold.
     * @param thresholdMillis a nonnegative threshold in milliseconds
     * @return this configuration
     * @throws InternalMappedException if the threshold is negative
     */
    public synchronized AutonotifyConfiguration setLatencyThresholdMillis(long thresholdMillis) {
        if (thresholdMillis < 0) {
            throw new InternalMappedException("The Autonotify latency threshold must be nonnegative");
        }
        this.latencyThresholdMillis = thresholdMillis;
        return this;
    }

    /**
     * Disables latency notifications.
     * @return this configuration
     */
    public synchronized AutonotifyConfiguration clearLatencyThreshold() {
        this.latencyThresholdMillis = null;
        return this;
    }

    /**
     * Returns the configured latency threshold.
     * @return the threshold in milliseconds, or empty when disabled
     */
    public synchronized Optional<Long> getLatencyThresholdMillis() {
        return Optional.ofNullable(this.latencyThresholdMillis);
    }

    /**
     * Enables notifications for exceptions that are this type and its subclasses.
     * @param exceptionType the exception class or mapped failure category
     * @return this configuration
     * @throws InternalMappedException if the exception type is null
     */
    public synchronized AutonotifyConfiguration addExceptionType(Class<? extends Exception> exceptionType) {
        this.exceptionTypes.add(Optional.ofNullable(exceptionType)
                .orElseThrow(() -> new InternalMappedException("Autonotify needs a valid exception type", "It was null")));
        return this;
    }

    /**
     * Returns an immutable snapshot of the exception types.
     * @return the configured exception types
     */
    public synchronized Set<Class<? extends Exception>> getExceptionTypes() {
        return Set.copyOf(this.exceptionTypes);
    }

    /**
     * Selects whether unmatched exceptions also trigger notifications.
     * @param notifyUnexpectedExceptions true to include exceptions that match no configured type
     * @return this configuration
     */
    public synchronized AutonotifyConfiguration setNotifyUnexpectedExceptions(boolean notifyUnexpectedExceptions) {
        this.notifyUnexpectedExceptions = notifyUnexpectedExceptions;
        return this;
    }

    /**
     * Reports whether unmatched exceptions trigger notifications.
     * @return whether unmatched exceptions are enabled
     */
    public synchronized boolean isNotifyUnexpectedExceptions() {
        return this.notifyUnexpectedExceptions;
    }

    /**
     * Selects synchronous or asynchronous delivery.
     * @param async true to use the configured executor
     * @return this configuration
     */
    public synchronized AutonotifyConfiguration setAsync(boolean async) {
        this.async = async;
        return this;
    }

    /**
     * Reports whether delivery is asynchronous.
     * @return whether asynchronous delivery is enabled
     */
    public synchronized boolean isAsync() {
        return this.async;
    }

    /**
     * Sets the executor for asynchronous delivery. The application owns its lifecycle.
     * @param executor the application-supplied executor
     * @return this configuration
     * @throws InternalMappedException if the executor is null
     */
    public synchronized AutonotifyConfiguration setExecutor(Executor executor) {
        this.executor = Optional.ofNullable(executor)
                .orElseThrow(() -> new InternalMappedException("Autonotify needs a valid Executor", "It was null"));
        return this;
    }

    /**
     * Returns the configured executor, initially the shared bounded default.
     * @return the executor for asynchronous delivery
     */
    public synchronized Executor getExecutor() {
        return this.executor;
    }

    synchronized Settings snapshot() {
        return new Settings(List.copyOf(this.notificationWriters), Set.copyOf(this.exceptionTypes),
                this.latencyThresholdMillis, this.notifyUnexpectedExceptions, this.async, this.executor);
    }

    record Settings(List<NotificationWriter> writers, Set<Class<? extends Exception>> exceptionTypes,
                    Long latencyThresholdMillis, boolean notifyUnexpectedExceptions, boolean async, Executor executor) {
    }
}
