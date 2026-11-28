package com.cae.clean_autofeatures.autonotify;

import com.cae.clean_execution_context.Direction;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;

import java.util.List;
import java.util.Optional;

/**
 * An operational notification for one completed inner flow or step.
 * @param correlationId the execution's correlation ID
 * @param outerFlowId the ID of the broader process, or null if absent
 * @param unitId the ID of the inner flow or step
 * @param parentUnitId the inner flow ID for a step, or null for an inner flow
 * @param direction the direction of the work
 * @param latencyMillis the elapsed time in milliseconds
 * @param reasons the conditions that triggered this notification
 * @param exception the recorded execution failure, or null if absent
 */
public record Notification(
        String correlationId,
        String outerFlowId,
        String unitId,
        String parentUnitId,
        Direction direction,
        long latencyMillis,
        List<String> reasons,
        Exception exception) {

    /**
     * Creates a notification with an immutable copy of its reasons.
     * @throws InternalMappedException if the reasons list is null
     * @throws NullPointerException if the reasons list contains a null entry
     */
    public Notification {
        reasons = Optional.ofNullable(reasons)
                .map(List::copyOf)
                .orElseThrow(() -> new InternalMappedException(
                        "Autonotify needs a valid reasons list",
                        "It was null"
                ));
    }

    /**
     * Summarizes the affected unit and triggering reasons.
     * @return a readable summary using the execution IDs and reasons
     */
    @Override
    public String toString() {
        return "Notification for unit '" + this.unitId + "' with correlation ID '" + this.correlationId
                + "' " + this.reasons;
    }
}
