package com.cae.clean_autofeatures.autolog;

import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;

/** Holds the configuration for Autolog, including its executor. */
public class AutologConfiguration {

    /** Shared configuration for Autolog. */
    public static final AutologConfiguration SINGLETON = new AutologConfiguration();

    private final List<LogWriter> logWriters = new CopyOnWriteArrayList<>();
    private volatile boolean structured = false;
    private volatile boolean innerFlowIOIncluded = true;
    private volatile boolean stepIOIncluded = false;
    private volatile boolean stackTraceIncluded;
    private volatile int stackTraceLines = 5;
    private volatile boolean async = true;
    private volatile Executor executor = DefaultAutologExecutor.SINGLETON;

    /** Creates an Autolog configuration with the default settings. */
    public AutologConfiguration() {
    }

    /**
     * Appends a writer in registration order.
     * @param logWriter the writer to add
     * @return this configuration
     * @throws InternalMappedException if the writer is null
     */
    public AutologConfiguration addLogWriter(LogWriter logWriter) {
        var writer = Optional.ofNullable(logWriter)
                .orElseThrow(() -> new InternalMappedException(
                        "Autolog needs a valid LogWriter",
                        "It was null"
                ));
        this.logWriters.add(writer);
        return this;
    }

    /**
     * Returns an immutable snapshot of the registered writers.
     * @return the writers in registration order
     */
    public List<LogWriter> getLogWriters() {
        return List.copyOf(this.logWriters);
    }

    /**
     * Selects structured or plain-text log output.
     * @param structured true to use structured output
     * @return this configuration
     */
    public AutologConfiguration setStructured(boolean structured) {
        this.structured = structured;
        return this;
    }

    /**
     * Reports whether structured output is selected.
     * @return whether structured output is enabled
     */
    public boolean isStructured() {
        return this.structured;
    }

    /**
     * Selects whether logs include inner-flow input and output.
     * @param innerFlowIOIncluded true to include inner-flow input and output
     * @return this configuration
     */
    public AutologConfiguration setInnerFlowIOIncluded(boolean innerFlowIOIncluded) {
        this.innerFlowIOIncluded = innerFlowIOIncluded;
        return this;
    }

    /**
     * Reports whether logs include inner-flow input and output.
     * @return whether inner-flow input and output are enabled
     */
    public boolean isInnerFlowIOIncluded() {
        return this.innerFlowIOIncluded;
    }

    /**
     * Selects whether logs include step input and output.
     * @param stepIOIncluded true to include step input and output
     * @return this configuration
     */
    public AutologConfiguration setStepIOIncluded(boolean stepIOIncluded) {
        this.stepIOIncluded = stepIOIncluded;
        return this;
    }

    /**
     * Reports whether logs include step input and output.
     * @return whether step input and output are enabled
     */
    public boolean isStepIOIncluded() {
        return this.stepIOIncluded;
    }

    /**
     * Selects whether failure logs include stack frames. Frames are omitted by default.
     * @param stackTraceIncluded true to include stack frames
     * @return this configuration
     */
    public AutologConfiguration setStackTraceIncluded(boolean stackTraceIncluded) {
        this.stackTraceIncluded = stackTraceIncluded;
        return this;
    }

    /**
     * Reports whether failure logs include stack frames.
     * @return whether stack frames are included
     */
    public boolean isStackTraceIncluded() {
        return this.stackTraceIncluded;
    }

    /**
     * Limits the number of frames included for each failure.
     * @param stackTraceLines a nonnegative limit, five by default
     * @return this configuration
     * @throws InternalMappedException if the limit is negative
     */
    public AutologConfiguration setStackTraceLines(int stackTraceLines) {
        if (stackTraceLines < 0) {
            throw new InternalMappedException("The Autolog stack trace limit must be nonnegative");
        }
        this.stackTraceLines = stackTraceLines;
        return this;
    }

    /**
     * Returns the limit on stack frames per failure.
     * @return the stack frame limit
     */
    public int getStackTraceLines() {
        return this.stackTraceLines;
    }

    /**
     * Selects synchronous or asynchronous logging.
     * @param async true to use the configured executor for logging
     * @return this configuration
     */
    public AutologConfiguration setAsync(boolean async) {
        this.async = async;
        return this;
    }

    /**
     * Reports whether asynchronous logging is selected.
     * @return whether asynchronous logging is enabled
     */
    public boolean isAsync() {
        return this.async;
    }

    /**
     * Sets the executor used for asynchronous logging. The application owns its lifecycle.
     * @param executor the application-supplied executor
     * @return this configuration
     * @throws InternalMappedException if the executor is null
     */
    public AutologConfiguration setExecutor(Executor executor) {
        this.executor = Optional.ofNullable(executor)
                .orElseThrow(() -> new InternalMappedException(
                        "Autolog needs a valid Executor",
                        "It was null"
                ));
        return this;
    }

    /**
     * Returns the configured executor, initially the shared bounded default.
     * @return the executor for asynchronous logging
     */
    public Executor getExecutor() {
        return this.executor;
    }
}
