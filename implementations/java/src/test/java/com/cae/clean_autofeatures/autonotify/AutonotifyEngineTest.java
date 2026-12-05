package com.cae.clean_autofeatures.autonotify;

import com.cae.clean_execution_context.Direction;
import com.cae.clean_execution_context.ExecutionContext;
import com.cae.clean_execution_context.StepUnit;
import com.cae.clean_initializers.exceptions.LazyInitializationMappedException;
import com.cae.clean_mapped_exceptions.specifics.InputMappedException;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AutonotifyEngineTest {

    @Test
    void skipsInspectionWhenNoWriterIsRegistered() {
        var tasks = new ArrayDeque<Runnable>();
        var engine = new AutonotifyEngine(new AutonotifyConfiguration().setExecutor(tasks::add));
        var context = ExecutionContext.of("request-41");
        context.startInnerFlowAsLocal("place-order");

        engine.run(context);

        assertTrue(tasks.isEmpty());
    }

    @Test
    void reportsMissingConfigurationOrExecutionContextAsAnInternalFailure() {
        var engine = new AutonotifyEngine(new AutonotifyConfiguration());

        assertThrows(InternalMappedException.class, () -> new AutonotifyEngine(null));
        assertThrows(InternalMappedException.class, () -> engine.run(null));
    }

    @Test
    void notifiesForARecoveredStepWhenItsExceptionMatchesAConfiguredCategory() {
        var notifications = new ArrayList<Notification>();
        var engine = new AutonotifyEngine(new AutonotifyConfiguration()
                .setAsync(false)
                .addExceptionType(InternalMappedException.class)
                .addNotificationWriter(notifications::add));
        var context = ExecutionContext.of("checkout", "request-42", null);
        var flow = context.startInnerFlowAsInbound("place-order");
        var failure = new StockUnavailable();
        flow.addOutboundStepOf("reserve-stock").complete(failure);
        flow.addLocalStepOf("use-cached-stock").complete();
        flow.complete();

        engine.run(context);

        assertTrue(flow.wasSuccessful());
        assertEquals(1, notifications.size());
        var notification = notifications.getFirst();
        assertEquals("request-42", notification.correlationId());
        assertEquals("checkout", notification.outerFlowId());
        assertEquals("reserve-stock", notification.unitId());
        assertEquals("place-order", notification.parentUnitId());
        assertEquals(Direction.OUTBOUND, notification.direction());
        assertSame(failure, notification.exception());
        assertEquals(List.of("Matched exception " + StockUnavailable.class.getName()), notification.reasons());
        assertFalse(notification.toString().contains(failure.getBriefPublicMessage()));
    }

    @Test
    void combinesLatencyAndExceptionReasonsForOneUnit() {
        var notifications = new ArrayList<Notification>();
        var configuration = new AutonotifyConfiguration()
                .setAsync(false)
                .setLatencyThresholdMillis(25)
                .addExceptionType(IllegalStateException.class)
                .setNotifyUnexpectedExceptions(true)
                .addNotificationWriter(notifications::add);
        var context = ExecutionContext.of("request-43");
        var flow = context.startInnerFlowAsLocal("place-order");
        flow.getSteps().add(new TimedStep("at-threshold", 25, null));
        flow.getSteps().add(new TimedStep("slow-reservation", 26, new IllegalStateException("Unavailable")));
        flow.getSteps().add(new TimedStep("slow-success", 30, null));
        flow.complete();

        new AutonotifyEngine(configuration).run(context);

        var steps = notifications.stream().filter(notification -> "place-order".equals(notification.parentUnitId())).toList();
        assertEquals(List.of("slow-reservation", "slow-success"), steps.stream().map(Notification::unitId).toList());
        assertEquals(List.of("Elapsed time of 26 ms exceeded the 25 ms threshold",
                "Matched exception java.lang.IllegalStateException"), steps.getFirst().reasons());
        assertEquals(26, steps.getFirst().latencyMillis());
        assertNull(steps.getLast().exception());
        assertThrows(UnsupportedOperationException.class, () -> steps.getFirst().reasons().add("another reason"));
    }

    @Test
    void schedulesOnlyMatchesAndInitializesTheLazyWriterOnce() {
        var tasks = new ArrayDeque<Runnable>();
        var calls = new ArrayList<String>();
        var initializations = new AtomicInteger();
        var configuration = new AutonotifyConfiguration()
                .setExecutor(tasks::add)
                .addNotificationWriter(notification -> calls.add("direct " + notification.unitId()))
                .addLazyNotificationWriter(() -> {
                    initializations.incrementAndGet();
                    return notification -> calls.add("lazy " + notification.unitId());
                });
        var engine = new AutonotifyEngine(configuration);
        var context = ExecutionContext.of("request-44");
        var flow = context.startInnerFlowAsLocal("place-order");
        flow.addLocalStepOf("validate-order").complete(new InputMappedException("Order is invalid"));
        flow.complete(new IllegalStateException("Order service unavailable"));

        engine.run(context);
        assertTrue(tasks.isEmpty());
        assertEquals(0, initializations.get());

        configuration.setNotifyUnexpectedExceptions(true);
        engine.run(context);
        configuration.addNotificationWriter(notification -> calls.add("late " + notification.unitId()));
        assertEquals(1, tasks.size());
        assertTrue(calls.isEmpty());
        assertEquals(0, initializations.get());
        tasks.remove().run();

        assertEquals(List.of("direct place-order", "lazy place-order", "direct validate-order", "lazy validate-order"), calls);
        assertEquals(1, initializations.get());
    }

    @Test
    void continuesDeliveringNotificationsAfterAWriterFails() {
        var notifications = new ArrayList<Notification>();
        var writerFailure = new IllegalStateException("Destination unavailable");
        var configuration = new AutonotifyConfiguration()
                .setAsync(false)
                .setNotifyUnexpectedExceptions(true)
                .addNotificationWriter(notification -> {
                    throw writerFailure;
                })
                .addNotificationWriter(notifications::add);
        var engine = new AutonotifyEngine(configuration);
        var context = ExecutionContext.of("request-45");
        var flow = context.startInnerFlowAsLocal("place-order");
        flow.addLocalStepOf("validate-order").complete(new InputMappedException("Order is invalid"));
        flow.complete(new IllegalStateException("Order service unavailable"));

        var failure = assertThrows(InternalMappedException.class, () -> engine.run(context));

        assertSame(writerFailure, failure.getCause());
        assertEquals(1, failure.getSuppressed().length);
        assertEquals(List.of("place-order", "validate-order"), notifications.stream().map(Notification::unitId).toList());
        var flowNotification = notifications.getFirst();
        assertNull(flowNotification.parentUnitId());
        assertEquals(List.of("Unexpected exception java.lang.IllegalStateException"), flowNotification.reasons());
    }

    @Test
    void retriesLazyWriterInitializationAfterTheFactoryReturnsNull() {
        var notifications = new ArrayList<Notification>();
        var initializations = new AtomicInteger();
        var engine = new AutonotifyEngine(new AutonotifyConfiguration()
                .setAsync(false)
                .setNotifyUnexpectedExceptions(true)
                .addLazyNotificationWriter(() -> initializations.incrementAndGet() == 1 ? null : notifications::add));
        var context = ExecutionContext.of("request-47");
        context.startInnerFlowAsLocal("place-order").complete(new IllegalStateException("service unavailable"));

        var failure = assertThrows(InternalMappedException.class, () -> engine.run(context));
        assertTrue(failure.getCause() instanceof LazyInitializationMappedException);
        assertTrue(notifications.isEmpty());

        engine.run(context);
        engine.run(context);

        assertEquals(2, initializations.get());
        assertEquals(2, notifications.size());
    }

    @Test
    void preservesNotificationReasonsAfterTheSourceListChanges() {
        var reasons = new ArrayList<>(List.of("Threshold exceeded"));
        var notification = new Notification("request-47", null, "place-order", null,
                Direction.LOCAL, 25, reasons, null);

        reasons.clear();

        assertEquals(List.of("Threshold exceeded"), notification.reasons());
        assertThrows(InternalMappedException.class, () -> new Notification(
                "request-47", null, "place-order", null, Direction.LOCAL, 25, null, null));
    }

    @Test
    void rejectsIncompleteUnitsBeforeDeliveringAnyNotifications() {
        var notifications = new ArrayList<Notification>();
        var engine = new AutonotifyEngine(new AutonotifyConfiguration()
                .setAsync(false)
                .setNotifyUnexpectedExceptions(true)
                .addNotificationWriter(notifications::add));
        var context = ExecutionContext.of("request-46");
        var flow = context.startInnerFlowAsLocal("place-order");
        flow.addLocalStepOf("validate-order");
        flow.complete(new IllegalStateException("Order service unavailable"));

        assertThrows(InternalMappedException.class, () -> engine.run(context));
        assertTrue(notifications.isEmpty());
    }

    private static final class StockUnavailable extends InternalMappedException {
        private StockUnavailable() {
            super("Inventory returned a private diagnostic");
        }
    }

    private static final class TimedStep extends StepUnit {
        private TimedStep(
            String id,
            long latencyMillis,
            Exception exception) {
            this.setIdAndStartTracking(id, Direction.OUTBOUND);
            this.complete(exception);
            this.startTime = Instant.EPOCH;
            this.endTime = this.startTime.plusMillis(latencyMillis);
        }
    }
}
