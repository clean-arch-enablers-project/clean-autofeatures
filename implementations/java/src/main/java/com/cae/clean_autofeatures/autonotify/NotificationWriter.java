package com.cae.clean_autofeatures.autonotify;

/** Delivers an operational notification to an application-selected destination. */
@FunctionalInterface
public interface NotificationWriter {

    /**
     * Writes one notification for a completed inner flow or step.
     * @param notification the notification to deliver
     */
    void writeNotification(Notification notification);
}
