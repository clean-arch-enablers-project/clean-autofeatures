package com.cae.clean_autofeatures.autonotify;

import com.cae.clean_autofeatures.concurrency.DefaultAutofeatureExecutor;

/** Delivers notifications using a dedicated bounded pool. */
public final class DefaultAutonotifyExecutor extends DefaultAutofeatureExecutor {

    /** Shared default executor for Autonotify. */
    public static final DefaultAutonotifyExecutor SINGLETON = new DefaultAutonotifyExecutor();

    private DefaultAutonotifyExecutor() {
        super("AutonotifyThreadPool");
    }
}
