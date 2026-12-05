package com.cae.clean_autofeatures.autometrics;

import com.cae.clean_autofeatures.autometrics.annotations.MetricField;
import com.cae.clean_autofeatures.observability.Sensitive;
import com.cae.clean_execution_context.Direction;
import com.cae.clean_execution_context.ExecutionContext;
import com.cae.clean_execution_context.Unit;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AutometricsEngineTest {

    @Test
    void skipsMeasurementAndDispatchWhenNoWritersAreRegistered() {
        var tasks = new ArrayDeque<Runnable>();
        var engine = new AutometricsEngine(new AutometricsConfiguration().setExecutor(tasks::add));
        var context = ExecutionContext.of("request-42");
        context.startInnerFlowAsLocal("place-order");

        assertDoesNotThrow(() -> engine.run(context));

        assertTrue(tasks.isEmpty());
    }

    @Test
    void mapsMissingAutometricsArgumentsToInternalFailures() {
        var configuration = new AutometricsConfiguration();
        var executor = configuration.getExecutor();
        var engine = new AutometricsEngine(configuration);

        assertThrows(InternalMappedException.class, () -> engine.run(null));
        assertThrows(InternalMappedException.class, () -> new AutometricsEngine(null));
        assertThrows(InternalMappedException.class, () -> configuration.addMetricWriter(null));
        assertThrows(InternalMappedException.class, () -> configuration.setExecutor(null));
        assertTrue(configuration.getMetricWriters().isEmpty());
        assertSame(executor, configuration.getExecutor());
    }

    @Test
    void measuresTheInnerFlowAndEachStepInRecordedOrder() {
        var metrics = new ArrayList<Metric>();
        var engine = new AutometricsEngine(new AutometricsConfiguration().setAsync(false).addMetricWriter(metrics::add));
        var context = ExecutionContext.of("checkout", "request-42", null);
        var flow = context.startInnerFlowAsInbound("place-order", new OrderInput("retail", 2));
        var validate = flow.addLocalStepOf("validate-order");
        validate.complete();
        var firstAttempt = flow.addOutboundStepOf("reserve-stock", new OrderInput("warehouse", 2));
        var failure = new IllegalStateException("Warehouse unavailable");
        firstAttempt.complete(failure);
        flow.addOutboundStepOf("reserve-stock").complete(new OrderResult(true));
        flow.complete(new OrderResult(true));

        engine.run(context);

        assertEquals(List.of("place-order", "validate-order", "reserve-stock", "reserve-stock"),
                metrics.stream().map(Metric::unitId).toList());
        for (var metric : metrics) {
            assertEquals("request-42", metric.correlationId());
            assertEquals("checkout", metric.outerFlowId());
            assertEquals(Map.of(), metric.inputFields());
            assertEquals(Map.of(), metric.outputFields());
        }
        var flowMetric = metrics.getFirst();
        assertNull(flowMetric.parentUnitId());
        assertEquals(Direction.INBOUND, flowMetric.direction());
        assertTrue(flowMetric.successful());
        assertNull(flowMetric.exception());
        assertTiming(flow, flowMetric);

        assertEquals(Direction.LOCAL, metrics.get(1).direction());
        for (var stepMetric : metrics.subList(1, metrics.size())) {
            assertEquals("place-order", stepMetric.parentUnitId());
        }
        var failedStepMetric = metrics.get(2);
        assertEquals(Direction.OUTBOUND, failedStepMetric.direction());
        assertFalse(failedStepMetric.successful());
        assertSame(failure, failedStepMetric.exception());
        assertTiming(firstAttempt, failedStepMetric);
    }

    @Test
    void includesOnlySelectedNonSensitiveScalarFieldsForEnabledUnits() {
        var metrics = new ArrayList<Metric>();
        var configuration = new AutometricsConfiguration()
                .setAsync(false)
                .addMetricWriter(metrics::add)
                .setInnerFlowIOIncluded(true);
        var engine = new AutometricsEngine(configuration);
        var context = ExecutionContext.of("request-43");
        var flow = context.startInnerFlowAsLocal("place-order", new OrderInput("retail", 2));
        flow.addLocalStepOf("validate-order", new OrderInput("warehouse", 5)).complete(new OrderResult(false));
        flow.addLocalStepOf("check-stock", Map.of("paymentReference", "unannotated")).complete();
        flow.complete(new OrderResult(true));

        engine.run(context);
        configuration.setInnerFlowIOIncluded(false).setStepIOIncluded(true);
        engine.run(context);

        assertEquals(Map.of("channel", "retail", "quantity", 2), metrics.get(0).inputFields());
        assertEquals(Map.of("confirmed", true), metrics.get(0).outputFields());
        assertEquals(Map.of(), metrics.get(1).inputFields());
        assertEquals(Map.of(), metrics.get(1).outputFields());
        assertEquals(Map.of(), metrics.get(3).inputFields());
        assertEquals(Map.of(), metrics.get(3).outputFields());
        assertEquals(Map.of("channel", "warehouse", "quantity", 5), metrics.get(4).inputFields());
        assertEquals(Map.of("confirmed", false), metrics.get(4).outputFields());
        assertEquals(Map.of(), metrics.get(5).inputFields());
        assertNull(metrics.get(4).outerFlowId());
        assertThrows(UnsupportedOperationException.class, () -> metrics.getFirst().inputFields().put("quantity", 3));
    }

    @Test
    void capturesTheMetricsBeforeDispatchingThemToEveryWriter() {
        var tasks = new ArrayDeque<Runnable>();
        var first = new ArrayList<Metric>();
        var second = new ArrayList<Metric>();
        var configuration = new AutometricsConfiguration()
                .setExecutor(tasks::add)
                .setInnerFlowIOIncluded(true)
                .addMetricWriter(first::add)
                .addMetricWriter(second::add);
        var engine = new AutometricsEngine(configuration);
        var input = new MutableInput();
        var context = ExecutionContext.of("request-44");
        context.startInnerFlowAsLocal("place-order", input).complete();

        engine.run(context);
        input.quantity = 99;

        assertTrue(first.isEmpty());
        assertTrue(second.isEmpty());
        assertEquals(1, tasks.size());
        tasks.remove().run();
        assertEquals(first, second);
        assertEquals(Map.of("quantity", 2), first.getFirst().inputFields());
    }

    @Test
    void continuesDeliveringEveryMetricWhenAWriterThrows() {
        var metrics = new ArrayList<Metric>();
        var writerFailure = new IllegalStateException("Writer unavailable");
        var configuration = new AutometricsConfiguration()
                .setAsync(false)
                .addMetricWriter(metric -> {
                    throw writerFailure;
                })
                .addMetricWriter(metrics::add);
        var engine = new AutometricsEngine(configuration);
        var context = ExecutionContext.of("request-45");
        var flow = context.startInnerFlowAsLocal("place-order");
        flow.addLocalStepOf("validate-order").complete();
        flow.complete();

        var failure = assertThrows(InternalMappedException.class, () -> engine.run(context));

        assertSame(writerFailure, failure.getCause());
        assertEquals(List.of("place-order", "validate-order"), metrics.stream().map(Metric::unitId).toList());
    }

    @Test
    void doesNotWritePartialMetricsForAnIncompleteContext() {
        var metrics = new ArrayList<Metric>();
        var engine = new AutometricsEngine(new AutometricsConfiguration().setAsync(false).addMetricWriter(metrics::add));
        var context = ExecutionContext.of("request-46");
        var flow = context.startInnerFlowAsLocal("place-order");
        flow.addLocalStepOf("validate-order");
        flow.complete();

        assertThrows(InternalMappedException.class, () -> engine.run(context));
        assertTrue(metrics.isEmpty());
    }

    private static void assertTiming(Unit unit, Metric metric) {
        assertEquals(unit.getStartTime(), metric.startedAt());
        assertEquals(unit.getEndTime(), metric.endedAt());
        assertEquals(Duration.between(metric.startedAt(), metric.endedAt()).toMillis(), metric.latencyMillis());
    }

    private record OrderInput(
            @MetricField String channel,
            @MetricField int quantity,
            @MetricField @Sensitive String paymentReference,
            String notes,
            @MetricField List<String> items,
            @MetricField String optionalValue) {

        private OrderInput(String channel, int quantity) {
            this(channel, quantity, "payment-2308", "not selected", List.of("item-42"), null);
        }
    }

    private record OrderResult(@MetricField boolean confirmed) {
    }

    private static class MutableInput {
        @MetricField
        private int quantity = 2;
    }
}
