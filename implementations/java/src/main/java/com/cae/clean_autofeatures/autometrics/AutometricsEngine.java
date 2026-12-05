package com.cae.clean_autofeatures.autometrics;

import com.cae.clean_autofeatures.ExecutionContextBasedAutofeature;
import com.cae.clean_autofeatures.PostExecutionAutofeature;
import com.cae.clean_execution_context.ExecutionContext;
import com.cae.clean_execution_context.InnerFlowUnit;
import com.cae.clean_execution_context.Unit;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Creates a metric for a completed inner flow and for each of its recorded steps. */
public class AutometricsEngine implements PostExecutionAutofeature, ExecutionContextBasedAutofeature {

    /** The engine that uses the shared Autometrics configuration. */
    public static final AutometricsEngine SINGLETON = new AutometricsEngine(AutometricsConfiguration.SINGLETON);

    private final AutometricsConfiguration configuration;

    /**
     * Creates an engine using the supplied configuration.
     * @param configuration the non-null Autometrics configuration
     * @throws InternalMappedException if the configuration is null
     */
    public AutometricsEngine(AutometricsConfiguration configuration) {
        this.configuration = Optional.ofNullable(configuration)
                .orElseThrow(() -> new InternalMappedException(
                        "Autometrics needs a valid AutometricsConfiguration",
                        "It was null"
                ));
    }

    /**
     * Captures metrics for the completed flow and its steps, then delivers them to every configured writer.
     * The inner flow is delivered first, followed by its steps in recorded order. An empty writer list
     * disables delivery. Asynchronous mode sends the captured metrics through the configured executor.
     * @param executionContext the context of the completed workflow
     * @throws InternalMappedException if the context or inner flow is null, a measured unit is incomplete,
     * or a writer fails during synchronous delivery
     */
    @Override
    public void run(ExecutionContext executionContext) {
        var context = requireContext(executionContext);
        var flow = Optional.ofNullable(context.getInnerFlow())
                .orElseThrow(() -> new InternalMappedException("Autometrics requires an inner flow present in the context"));
        var writers = this.configuration.getMetricWriters();
        if (writers.isEmpty()) {
            return;
        }

        var metrics = this.collectMetrics(context, flow);
        this.deliverMetrics(writers, metrics);
    }

    private static ExecutionContext requireContext(ExecutionContext executionContext) {
        return Optional.ofNullable(executionContext)
                .orElseThrow(() -> new InternalMappedException(
                        "Autometrics needs a valid ExecutionContext",
                        "It was null"
                ));
    }

    private List<Metric> collectMetrics(ExecutionContext context, InnerFlowUnit flow) {
        var correlationId = context.getCorrelationId();
        var outerFlowId = context.getOuterFlowId().orElse(null);
        boolean includeStepIO = this.configuration.isStepIOIncluded();
        var metrics = new ArrayList<Metric>();
        metrics.add(measure(flow, correlationId, outerFlowId, null, this.configuration.isInnerFlowIOIncluded()));
        for (var step : flow.getSteps()) {
            metrics.add(measure(step, correlationId, outerFlowId, flow.getId(), includeStepIO));
        }
        return metrics;
    }

    private void deliverMetrics(List<MetricWriter> writers, List<Metric> metrics) {
        Runnable write = () -> writeToAll(writers, metrics);
        if (this.configuration.isAsync()) {
            this.configuration.getExecutor().execute(write);
        } else {
            write.run();
        }
    }

    private static Metric measure(
        Unit unit,
        String correlationId,
        String outerFlowId,
        String parentUnitId,
        boolean includeIO) {
        return new Metric(
                correlationId,
                outerFlowId,
                unit.getId(),
                unit.calculateLatency(),
                unit.getStartTime(),
                unit.getEndTime(),
                unit.wasSuccessful(),
                unit.getException().orElse(null),
                unit.getDirection(),
                parentUnitId,
                includeIO ? unit.getInput().map(MetricFields::extract).orElseGet(Map::of) : Map.of(),
                includeIO ? unit.getOutput().map(MetricFields::extract).orElseGet(Map::of) : Map.of());
    }

    private static void writeToAll(List<MetricWriter> writers, List<Metric> metrics) {
        InternalMappedException failure = null;
        for (var metric : metrics) {
            for (var writer : writers) {
                try {
                    writer.writeMetric(metric);
                } catch (RuntimeException writerFailure) {
                    if (failure == null) {
                        failure = new InternalMappedException("An Autometrics writer failed", writerFailure);
                    } else {
                        failure.addSuppressed(writerFailure);
                    }
                }
            }
        }
        if (failure != null) {
            throw failure;
        }
    }
}
