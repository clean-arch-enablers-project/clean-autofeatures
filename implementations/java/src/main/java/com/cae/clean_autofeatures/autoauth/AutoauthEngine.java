package com.cae.clean_autofeatures.autoauth;

import com.cae.clean_autofeatures.ExecutionContextBasedAutofeature;
import com.cae.clean_autofeatures.PreExecutionAutofeature;
import com.cae.clean_execution_context.ExecutionContext;

/** Placeholder for the pre-execution authorization engine. */
public class AutoauthEngine implements PreExecutionAutofeature, ExecutionContextBasedAutofeature {

    /** Shared authorization placeholder. */
    public static final AutoauthEngine SINGLETON = new AutoauthEngine();

    /** Creates an authorization placeholder. */
    public AutoauthEngine() {
    }

    /**
     * Accepts the context at the authorization hook. The current implementation performs no checks.
     * @param executionContext the workflow context supplied by the integration
     */
    @Override
    public void run(ExecutionContext executionContext) {

    }
}
