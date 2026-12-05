package com.cae.clean_autofeatures.autolog;

import com.cae.clean_autofeatures.ExecutionContextBasedAutofeature;
import com.cae.clean_autofeatures.PostExecutionAutofeature;
import com.cae.clean_execution_context.ExecutionContext;
import com.cae.clean_execution_context.InnerFlowUnit;
import com.cae.clean_execution_context.Unit;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;

import java.util.*;

/** Logs the completed inner flow and recorded steps from an execution context. */
public class AutologEngine implements PostExecutionAutofeature, ExecutionContextBasedAutofeature {

    /** The engine that uses the shared Autolog configuration. */
    public static final AutologEngine SINGLETON = new AutologEngine(AutologConfiguration.SINGLETON);

    private static final String UNKNOWN_ID = "unknown";

    private final AutologConfiguration configuration;

    /**
     * Creates an engine using the supplied configuration.
     * @param configuration the non-null Autolog configuration
     * @throws InternalMappedException if the configuration is null
     */
    public AutologEngine(AutologConfiguration configuration) {
        this.configuration = Optional.ofNullable(configuration)
                .orElseThrow(() -> new InternalMappedException(
                        "Autolog needs a valid AutologConfiguration",
                        "It was null"
                ));
    }

    /**
     * Logs the completed inner flow and its recorded steps, including each unit's annotations.
     * Missing inner flow, outer flow, and correlation IDs are logged as {@code unknown}.
     * Formats the message on the caller's thread. Asynchronous mode dispatches writer calls to the
     * configured executor. The inner flow's outcome determines the level for the whole message.
     * Successful flows are logged at info level and failed flows at error level.
     * @param executionContext the context of the completed workflow
     * @throws InternalMappedException if the context or inner flow is null, no writers are configured,
     * a unit is incomplete, or a writer fails during synchronous delivery
     */
    @Override
    public void run(ExecutionContext executionContext) {
        var context = requireContext(executionContext);
        var flow = Optional.ofNullable(context.getInnerFlow())
                .orElseThrow(() -> new InternalMappedException("Autolog requires an inner flow present in the context"));
        var writers = this.requireWriters();
        boolean successful = flow.wasSuccessful();
        var entry = this.describeExecution(context, flow, successful);
        var message = AutologOutput.render(entry, this.configuration.isStructured());
        this.deliverLog(writers, message, successful);
    }

    private static ExecutionContext requireContext(ExecutionContext executionContext) {
        return Optional.ofNullable(executionContext)
                .orElseThrow(() -> new InternalMappedException(
                        "Autolog needs a valid ExecutionContext",
                        "It was null"
                ));
    }

    private List<LogWriter> requireWriters() {
        var writers = this.configuration.getLogWriters();
        if (writers.isEmpty()) {
            throw new InternalMappedException("Autolog requires at least one log writer");
        }
        return writers;
    }

    private Map<String, Object> describeExecution(
        ExecutionContext context,
        InnerFlowUnit flow,
        boolean successful) {
        boolean includeStepIO = this.configuration.isStepIOIncluded();
        int stackTraceLines = this.configuration.isStackTraceIncluded() ? this.configuration.getStackTraceLines() : 0;
        var entry = describe(flow, successful, this.configuration.isInnerFlowIOIncluded(), stackTraceLines);
        entry.putIfAbsent("unitId", UNKNOWN_ID);
        entry.put("outerFlowId", context.getOuterFlowId().orElse(UNKNOWN_ID));
        entry.put("correlationId", Optional.ofNullable(context.getCorrelationId()).orElse(UNKNOWN_ID));
        entry.put("steps", flow.getSteps().stream()
                .map(step -> describe(step, step.wasSuccessful(), includeStepIO, stackTraceLines))
                .toList());
        return entry;
    }

    private void deliverLog(
        List<LogWriter> writers,
        String message,
        boolean successful) {
        Runnable write = () -> writeToAll(writers, message, successful);
        if (this.configuration.isAsync()) {
            this.configuration.getExecutor().execute(write);
        } else {
            write.run();
        }
    }

    private static Map<String, Object> describe(
        Unit unit,
        boolean successful,
        boolean includeIO,
        int stackTraceLines) {
        var entry = new LinkedHashMap<String, Object>();
        entry.put("unitId", unit.getId());
        entry.put("direction", unit.getDirection());
        entry.put("latencyMillis", unit.calculateLatency());
        entry.put("successful", successful);
        entry.put("annotations", unit.getAnnotations());
        unit.getException().ifPresent(failure -> addExceptionDetails(entry, failure, stackTraceLines));
        if (includeIO) {
            unit.getInput().ifPresent(input -> entry.put("input", input));
            unit.getOutput().ifPresent(output -> entry.put("output", output));
        }
        return entry;
    }

    private static void addExceptionDetails(
        Map<String, Object> entry,
        Exception failure,
        int stackTraceLines) {
        entry.put("exceptionType", failure.getClass().getName());
        if (stackTraceLines > 0) {
            entry.put("stackTrace", Arrays.stream(failure.getStackTrace())
                    .limit(stackTraceLines)
                    .map(StackTraceElement::toString)
                    .toList());
        }
    }

    private static void writeToAll(
        List<LogWriter> writers,
        String message,
        boolean successful) {
        InternalMappedException failure = null;
        for (var writer : writers) {
            try {
                if (successful) {
                    writer.writeInfo(message);
                } else {
                    writer.writeError(message);
                }
            } catch (RuntimeException writerFailure) {
                if (failure == null) {
                    failure = new InternalMappedException("An Autolog writer failed", writerFailure);
                } else {
                    failure.addSuppressed(writerFailure);
                }
            }
        }
        if (failure != null) {
            throw failure;
        }
    }
}
