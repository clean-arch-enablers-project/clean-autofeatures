package com.cae.clean_autofeatures.autolog;

import com.cae.clean_autofeatures.ExecutionContextBasedAutofeature;
import com.cae.clean_autofeatures.observability.Sensitive;
import com.cae.clean_autofeatures.observability.SensitiveMasker;
import com.cae.clean_execution_context.ExecutionContext;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AutologEngineTest {

    @Test
    void mapsMissingAutologArgumentsToInternalFailures() {
        var configuration = new AutologConfiguration();
        var executor = configuration.getExecutor();
        var engine = new AutologEngine(configuration);

        assertThrows(InternalMappedException.class, () -> engine.run(null));
        assertThrows(InternalMappedException.class, () -> new AutologEngine(null));
        assertThrows(InternalMappedException.class, () -> configuration.addLogWriter(null));
        assertThrows(InternalMappedException.class, () -> configuration.setExecutor(null));
        assertTrue(configuration.getLogWriters().isEmpty());
        assertSame(executor, configuration.getExecutor());
    }

    @Test
    void mapsMissingMaskingMetadataToInternalFailures() {
        assertThrows(InternalMappedException.class, () -> SensitiveMasker.maskIfSensitive("payment-2308", null));
        assertThrows(InternalMappedException.class, () -> SensitiveMasker.mask("payment-2308", null));
    }

    @Test
    void writesStructuredFlowWithMaskedInputAndStepMetadata() {
        var writer = new RecordingWriter();
        ExecutionContextBasedAutofeature engine = new AutologEngine(new AutologConfiguration()
                .addLogWriter(writer)
                .setAsync(false)
                .setStructured(true));
        var context = ExecutionContext.of("checkout", "request-42", null);
        var flow = context.startInnerFlowAsInbound("place-order", new Checkout("buyer\n\"", new Payment("card1234", "123")));
        flow.addOutboundStepOf("charge-card", "step-input").complete((Object) "step-output");
        flow.complete((Object) "confirmed");

        engine.run(context);

        String log = writer.info.getFirst();
        assertTrue(log.startsWith("{\"unitId\":\"place-order\",\"direction\":\"INBOUND\",\"latencyMillis\":"));
        assertTrue(log.contains("\"outerFlowId\":\"checkout\""));
        assertTrue(log.contains("\"correlationId\":\"request-42\""));
        assertTrue(log.contains("\"successful\":true"));
        assertTrue(log.contains("\"customer\":\"buyer\\u000a\\\"\""));
        assertTrue(log.contains("\"card\":\"******34\",\"verificationCode\":\"****\""));
        assertTrue(log.contains("\"output\":\"confirmed\""));
        assertTrue(log.contains("\"steps\":[{\"unitId\":\"charge-card\",\"direction\":\"OUTBOUND\""));
        assertFalse(log.contains("card1234"));
        assertFalse(log.contains("step-input"));
        assertFalse(log.contains("step-output"));
        assertTrue(writer.error.isEmpty());
    }

    @Test
    void logsEachUnitsAnnotationsInBothFormats() {
        var writer = new RecordingWriter();
        var configuration = new AutologConfiguration().addLogWriter(writer).setAsync(false);
        var engine = new AutologEngine(configuration);
        var context = ExecutionContext.of("checkout", "request-42", null);
        var flow = context.startInnerFlowAsInbound("check-stock");
        flow.addAnnotation("autoverify: passed");
        var step = flow.addOutboundStepOf("lookup-inventory");
        step.addAnnotations(List.of("autocache: miss", "autocache: write completed"));
        step.complete();
        flow.complete();

        engine.run(context);
        configuration.setStructured(true);
        engine.run(context);

        assertEquals("Inner flow 'check-stock' (INBOUND) under outer flow 'checkout'"
                        + " with correlation ID of 'request-42' took about " + flow.calculateLatency()
                        + "ms and finished successfully. | Annotations: [\"autoverify: passed\"]"
                        + " | Inner steps: [\"Step 'lookup-inventory' (OUTBOUND) took about " + step.calculateLatency()
                        + "ms and finished successfully. It recorded 'autocache: miss', 'autocache: write completed'.\"]",
                writer.info.getFirst());
        assertEquals("{\"unitId\":\"check-stock\",\"direction\":\"INBOUND\",\"latencyMillis\":" + flow.calculateLatency()
                        + ",\"successful\":true,\"annotations\":[\"autoverify: passed\"]"
                        + ",\"outerFlowId\":\"checkout\",\"correlationId\":\"request-42\",\"steps\":[{"
                        + "\"unitId\":\"lookup-inventory\",\"direction\":\"OUTBOUND\",\"latencyMillis\":"
                        + step.calculateLatency() + ",\"successful\":true"
                        + ",\"annotations\":[\"autocache: miss\",\"autocache: write completed\"]}]}",
                writer.info.getLast());
    }

    @Test
    void writesPlainFailureWithStepIoAndLimitedStackFrames() {
        var writer = new RecordingWriter();
        var configuration = new AutologConfiguration()
                .addLogWriter(writer)
                .setAsync(false)
                .setInnerFlowIOIncluded(false)
                .setStepIOIncluded(true)
                .setStackTraceIncluded(true)
                .setStackTraceLines(1);
        var engine = new AutologEngine(configuration);
        var context = ExecutionContext.of("request-43");
        var flow = context.startInnerFlowAsLocal("place-order", "flow-input");
        var failure = new IllegalStateException("sensitive failure detail");
        failure.setStackTrace(new StackTraceElement[]{
                new StackTraceElement("Checkout", "chargeCard", "Checkout.java", 20),
                new StackTraceElement("Orders", "placeOrder", "Orders.java", 10)
        });
        var step = flow.addLocalStepOf("charge-card", new Payment("card1234", "123"));
        step.complete(failure);
        flow.complete("flow-output", failure);

        engine.run(context);

        assertEquals(1, writer.error.size());
        String flowLog = writer.error.getFirst();
        assertTrue(flowLog.startsWith("Inner flow 'place-order' (LOCAL) under outer flow 'unknown'"
                + " with correlation ID of 'request-43' took about " + flow.calculateLatency()
                + "ms and threw an exception: java.lang.IllegalStateException."));
        assertTrue(flowLog.contains(" | Inner steps: [\"Step 'charge-card' (LOCAL) took about "
                + step.calculateLatency() + "ms and threw an exception: java.lang.IllegalStateException."));
        assertTrue(flowLog.contains(" | Stack trace: [\"Checkout.chargeCard(Checkout.java:20)\"]"));
        assertTrue(flowLog.contains(" | Input: {\\\"card\\\":\\\"******34\\\",\\\"verificationCode\\\":\\\"****\\\"}"));
        assertFalse(flowLog.contains("card1234"));
        assertFalse(flowLog.contains("Orders.placeOrder"));
        assertFalse(flowLog.contains("sensitive failure detail"));
        assertFalse(flowLog.contains("flow-input"));
        assertFalse(flowLog.contains("flow-output"));
        assertTrue(writer.info.isEmpty());
    }

    @Test
    void dispatchesTheRenderedSnapshotToEachWriterUsingTheConfiguredExecutor() {
        var tasks = new ArrayDeque<Runnable>();
        var first = new RecordingWriter();
        var second = new RecordingWriter();
        var configuration = new AutologConfiguration().setExecutor(tasks::add).addLogWriter(first).addLogWriter(second);
        var engine = new AutologEngine(configuration);
        var input = new LinkedHashMap<String, Object>();
        input.put("status", "before");
        input.put("self", input);
        var context = ExecutionContext.of("checkout", "request-44", null);
        var flow = context.startInnerFlowAsLocal("place-order", input);
        var step = flow.addOutboundStepOf("reserve-stock");
        step.complete("reserved");
        flow.complete("confirmed");

        engine.run(context);
        input.put("status", "after");

        assertTrue(first.info.isEmpty());
        assertTrue(second.info.isEmpty());
        assertEquals(1, tasks.size());
        tasks.remove().run();
        assertEquals(first.info, second.info);
        assertEquals("Inner flow 'place-order' (LOCAL) under outer flow 'checkout'"
                + " with correlation ID of 'request-44' took about " + flow.calculateLatency()
                + "ms and finished successfully. | Annotations: []"
                + " | Inner steps: [\"Step 'reserve-stock' (OUTBOUND) took about "
                + step.calculateLatency() + "ms and finished successfully.\"]"
                + " | Input: {\"status\":\"before\",\"self\":\"[circular reference]\"} | Output: \"confirmed\"",
                first.info.getFirst());
    }

    @Test
    void logsMissingContextIdsAsUnknownInBothFormats() {
        var writer = new RecordingWriter();
        var configuration = new AutologConfiguration().addLogWriter(writer).setAsync(false).setStructured(true);
        var engine = new AutologEngine(configuration);
        var context = ExecutionContext.of(null);
        context.startInnerFlowAsLocal(null).complete();

        engine.run(context);
        configuration.setStructured(false);
        engine.run(context);

        String json = writer.info.getFirst();
        assertTrue(json.startsWith("{\"unitId\":\"unknown\","));
        assertTrue(json.contains("\"outerFlowId\":\"unknown\""));
        assertTrue(json.contains("\"correlationId\":\"unknown\""));
        assertTrue(writer.info.getLast().startsWith(
                "Inner flow 'unknown' (LOCAL) under outer flow 'unknown' with correlation ID of 'unknown'"));
    }

    @Test
    void recordsMaskedMethodArgumentsAsUnitInput() throws NoSuchMethodException {
        var writer = new RecordingWriter();
        var engine = new AutologEngine(new AutologConfiguration()
                .addLogWriter(writer)
                .setAsync(false)
                .setStructured(true));
        var parameters = OrderWorkflow.class.getDeclaredMethod("placeOrder", String.class, int.class).getParameters();
        String paymentReference = "payment-2308";
        int quantity = 2;
        var input = Map.of(
                "paymentReference", SensitiveMasker.maskIfSensitive(paymentReference, parameters[0]),
                "quantity", SensitiveMasker.maskIfSensitive(quantity, parameters[1]));

        var context = ExecutionContext.of("request-46");
        var flow = context.startInnerFlowAsLocal("place-order", input);
        flow.complete(new OrderWorkflow().placeOrder(paymentReference, quantity));
        engine.run(context);

        String log = writer.info.getFirst();
        assertTrue(log.contains("\"paymentReference\":\"********2308\""));
        assertTrue(log.contains("\"quantity\":2"));
        assertFalse(log.contains(paymentReference));
    }

    @Test
    void omitsFramesWhenTraceLimitIsZeroAndRejectsNegativeLimits() {
        var writer = new RecordingWriter();
        var configuration = new AutologConfiguration()
                .addLogWriter(writer)
                .setAsync(false)
                .setStructured(true)
                .setStackTraceIncluded(true);
        assertEquals(5, configuration.getStackTraceLines());
        assertThrows(InternalMappedException.class, () -> configuration.setStackTraceLines(-1));
        assertEquals(5, configuration.getStackTraceLines());
        configuration.setStackTraceLines(0);
        var context = ExecutionContext.of("request-42");
        context.startInnerFlowAsLocal("place-order").complete(new IllegalStateException("Unavailable"));

        new AutologEngine(configuration).run(context);

        String log = writer.error.getFirst();
        assertTrue(log.contains("\"exceptionType\":\"java.lang.IllegalStateException\""));
        assertFalse(log.contains("\"stackTrace\""));
    }

    @Test
    void reportsMissingWritersAndContinuesDeliveryAfterAWriterFails() {
        var configuration = new AutologConfiguration().setAsync(false);
        var engine = new AutologEngine(configuration);
        var context = ExecutionContext.of("request-45");
        var flow = context.startInnerFlowAsLocal("place-order");
        flow.complete();
        assertThrows(InternalMappedException.class, () -> engine.run(context));

        var writerFailure = new IllegalStateException("writer unavailable");
        var laterFailure = new IllegalArgumentException("writer rejected message");
        var workingWriter = new RecordingWriter();
        configuration.addLogWriter(new RecordingWriter() {
            @Override
            public void writeInfo(String message) {
                throw writerFailure;
            }
        }).addLogWriter(new RecordingWriter() {
            @Override
            public void writeInfo(String message) {
                throw laterFailure;
            }
        }).addLogWriter(workingWriter);

        var failure = assertThrows(InternalMappedException.class, () -> engine.run(context));
        assertSame(writerFailure, failure.getCause());
        assertEquals(List.of(laterFailure), List.of(failure.getSuppressed()));
        assertEquals(1, workingWriter.info.size());
    }

    private record Checkout(String customer, Payment payment) {
    }

    private record Payment(
            @Sensitive(unmaskedAmount = 2, unmaskFromLeft = false) String card,
            @Sensitive(defaultMaskedAmount = 4) String verificationCode) {
        @Override
        public String toString() {
            throw new AssertionError("Autolog should inspect the annotated fields");
        }
    }

    private static class OrderWorkflow {
        String placeOrder(@Sensitive(unmaskedAmount = 4, unmaskFromLeft = false) String paymentReference, int quantity) {
            return "confirmed";
        }
    }

    private static class RecordingWriter implements LogWriter {
        private final List<String> info = new ArrayList<>();
        private final List<String> error = new ArrayList<>();

        @Override
        public void writeInfo(String message) {
            this.info.add(message);
        }

        @Override
        public void writeWarning(String message) {
            throw new AssertionError(message);
        }

        @Override
        public void writeError(String message) {
            this.error.add(message);
        }
    }
}
