package com.cae.clean_autofeatures.autometrics;

import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;

/** Holds the metric writers and execution settings for Autometrics. */
public class AutometricsConfiguration {

    /** Shared configuration for Autometrics. */
    public static final AutometricsConfiguration SINGLETON = new AutometricsConfiguration();

    private final List<MetricWriter> metricWriters = new CopyOnWriteArrayList<>();
    private volatile boolean innerFlowIOIncluded;
    private volatile boolean stepIOIncluded;
    private volatile boolean async = true;
    private volatile Executor executor = DefaultAutometricsExecutor.SINGLETON;

    /** Creates an Autometrics configuration with the default settings. */
    public AutometricsConfiguration() {
    }

    /**
     * Appends a writer in registration order.
     * @param metricWriter the writer to add
     * @return this configuration
     * @throws InternalMappedException if the writer is null
     */
    public AutometricsConfiguration addMetricWriter(MetricWriter metricWriter) {
        var writer = Optional.ofNullable(metricWriter)
                .orElseThrow(() -> new InternalMappedException(
                        "Autometrics needs a valid MetricWriter",
                        "It was null"
                ));
        this.metricWriters.add(writer);
        return this;
    }

    /**
     * Returns an immutable snapshot of the registered writers.
     * @return the writers in registration order
     */
    public List<MetricWriter> getMetricWriters() {
        return List.copyOf(this.metricWriters);
    }

    /**
     * Selects whether workflow measurements include input and output.
     * @param innerFlowIOIncluded true to include inner-flow input and output
     * @return this configuration
     */
    public AutometricsConfiguration setInnerFlowIOIncluded(boolean innerFlowIOIncluded) {
        this.innerFlowIOIncluded = innerFlowIOIncluded;
        return this;
    }

    /**
     * Reports whether workflow measurements include input and output.
     * @return whether inner-flow input and output are enabled
     */
    public boolean isInnerFlowIOIncluded() {
        return this.innerFlowIOIncluded;
    }

    /**
     * Selects whether step measurements include input and output.
     * @param stepIOIncluded true to include step input and output
     * @return this configuration
     */
    public AutometricsConfiguration setStepIOIncluded(boolean stepIOIncluded) {
        this.stepIOIncluded = stepIOIncluded;
        return this;
    }

    /**
     * Reports whether step measurements include input and output.
     * @return whether step input and output are enabled
     */
    public boolean isStepIOIncluded() {
        return this.stepIOIncluded;
    }

    /**
     * Selects synchronous or asynchronous metrics delivery.
     * @param async true to use the configured executor
     * @return this configuration
     */
    public AutometricsConfiguration setAsync(boolean async) {
        this.async = async;
        return this;
    }

    /**
     * Reports whether asynchronous metrics delivery is selected.
     * @return whether asynchronous delivery is enabled
     */
    public boolean isAsync() {
        return this.async;
    }

    /**
     * Sets the executor used for asynchronous delivery. The application owns its lifecycle.
     * @param executor the application-supplied executor
     * @return this configuration
     * @throws InternalMappedException if the executor is null
     */
    public AutometricsConfiguration setExecutor(Executor executor) {
        this.executor = Optional.ofNullable(executor)
                .orElseThrow(() -> new InternalMappedException(
                        "Autometrics needs a valid Executor",
                        "It was null"
                ));
        return this;
    }

    /**
     * Returns the configured executor, initially the shared bounded default.
     * @return the executor for asynchronous metrics delivery
     */
    public Executor getExecutor() {
        return this.executor;
    }
}
