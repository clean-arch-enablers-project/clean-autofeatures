package com.cae.clean_autofeatures.autonotify;

import com.cae.clean_autofeatures.ExecutionContextBasedAutofeature;
import com.cae.clean_autofeatures.PostExecutionAutofeature;
import com.cae.clean_autofeatures.autonotify.AutonotifyConfiguration.Settings;
import com.cae.clean_execution_context.ExecutionContext;
import com.cae.clean_execution_context.Unit;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Generates operational notifications for completed inner flows and steps. */
public class AutonotifyEngine implements PostExecutionAutofeature, ExecutionContextBasedAutofeature {

    /** Engine using the shared Autonotify configuration. */
    public static final AutonotifyEngine SINGLETON = new AutonotifyEngine(AutonotifyConfiguration.SINGLETON);

    private final AutonotifyConfiguration configuration;

    /**
     * Creates an engine with the supplied configuration.
     * @param configuration the notification criteria and delivery settings
     * @throws InternalMappedException if the configuration is null
     */
    public AutonotifyEngine(AutonotifyConfiguration configuration) {
        this.configuration = Optional.ofNullable(configuration)
                .orElseThrow(() -> new InternalMappedException(
                        "Autonotify needs a valid AutonotifyConfiguration",
                        "It was null"
                ));
    }

    /**
     * Captures a notification for each matching unit and sends it to every registered writer.
     * The inner flow is considered first, then its steps in recorded order.
     * @param executionContext the context of the completed workflow
     * @throws InternalMappedException if the context is null, an examined unit is incomplete,
     * or a writer fails during synchronous delivery
     */
    @Override
    public void run(ExecutionContext executionContext) {
        var context = Optional.ofNullable(executionContext)
                .orElseThrow(() -> new InternalMappedException(
                        "Autonotify needs a valid ExecutionContext",
                        "It was null"
                ));
        var settings = this.configuration.snapshot();
        if (settings.writers().isEmpty()) {
            return;
        }

        var flow = context.getInnerFlow();
        var notifications = new ArrayList<Notification>();
        createNotification(flow, context, null, settings).ifPresent(notifications::add);
        for (var step : flow.getSteps()) {
            createNotification(step, context, flow.getId(), settings).ifPresent(notifications::add);
        }
        if (notifications.isEmpty()) {
            return;
        }

        Runnable write = () -> writeToAll(settings.writers(), notifications);
        if (settings.async()) {
            settings.executor().execute(write);
        } else {
            write.run();
        }
    }

    private static Optional<Notification> createNotification(
            Unit unit,
            ExecutionContext context,
            String parentUnitId,
            Settings settings) {
        long latencyMillis = unit.calculateLatency();
        var reasons = new ArrayList<String>();
        Optional.ofNullable(settings.latencyThresholdMillis())
                .filter(threshold -> latencyMillis > threshold)
                .ifPresent(threshold -> reasons.add("Elapsed time of " + latencyMillis + " ms exceeded the " + threshold + " ms threshold"));
        var exception = unit.getException().orElse(null);
        if (exception != null) {
            if (settings.exceptionTypes().stream().anyMatch(type -> type.isInstance(exception)))
                reasons.add("Matched exception " + exception.getClass().getName());
            else if (settings.notifyUnexpectedExceptions())
                reasons.add("Unexpected exception " + exception.getClass().getName());
        }
        if (reasons.isEmpty())
            return Optional.empty();
        return Optional.of(
            new Notification(
                context.getCorrelationId(),
                context.getOuterFlowId().orElse(null),
                unit.getId(),
                parentUnitId,
                unit.getDirection(),
                latencyMillis,
                reasons,
                exception
        ));
    }

    private static void writeToAll(List<NotificationWriter> writers, List<Notification> notifications) {
        InternalMappedException failure = null;
        for (var notification : notifications) {
            for (var writer : writers) {
                try {
                    writer.writeNotification(notification);
                } catch (RuntimeException writerFailure) {
                    if (failure == null)
                        failure = new InternalMappedException("An Autonotify writer failed", writerFailure);
                    else
                        failure.addSuppressed(writerFailure);
                }
            }
        }
        if (failure != null)
            throw failure;
    }
}
