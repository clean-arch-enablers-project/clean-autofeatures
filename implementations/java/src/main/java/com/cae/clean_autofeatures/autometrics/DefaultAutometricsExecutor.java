package com.cae.clean_autofeatures.autometrics;

import com.cae.clean_autofeatures.concurrency.DefaultAutofeatureExecutor;

/** Runs asynchronous metrics work in a dedicated bounded pool. */
public final class DefaultAutometricsExecutor extends DefaultAutofeatureExecutor {
    /** Shared default executor for Autometrics. */
    public static final DefaultAutometricsExecutor SINGLETON = new DefaultAutometricsExecutor();

    private DefaultAutometricsExecutor() {
        super("AutometricsThreadPool");
    }
}
