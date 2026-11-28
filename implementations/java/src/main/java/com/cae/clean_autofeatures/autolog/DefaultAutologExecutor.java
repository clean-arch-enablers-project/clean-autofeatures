package com.cae.clean_autofeatures.autolog;

import com.cae.clean_autofeatures.concurrency.DefaultAutofeatureExecutor;

/** Runs asynchronous logging with a bounded queue and caller-runs backpressure. */
public final class DefaultAutologExecutor extends DefaultAutofeatureExecutor {
    /** Shared default executor. Its workers start on demand and drain on JVM shutdown. */
    public static final DefaultAutologExecutor SINGLETON = new DefaultAutologExecutor();

    private DefaultAutologExecutor() {
        super("AutologThreadPool");
    }
}
