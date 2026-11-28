package com.cae.clean_autofeatures;

import com.cae.clean_execution_context.ExecutionContext;

/** An autofeature that participates in workflow execution. */
public interface ExecutionContextBasedAutofeature {

    /**
     * Runs the autofeature with the supplied execution context.
     * @param executionContext the context for the workflow being processed
     */
    void run(ExecutionContext executionContext);

}
