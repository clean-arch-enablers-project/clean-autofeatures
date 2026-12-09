package com.cae.clean_autofeatures;

import com.cae.clean_execution_context.ExecutionContext;

/** An autofeature that participates in workflow execution. */
public interface ExecutionContextBasedAutofeature {

    /**
     * Identifies when the workflow integration should call this autofeature.
     * @return the execution phase for this autofeature
     */
    Phase getPhase();

    /**
     * Runs the autofeature with the supplied execution context.
     * @param executionContext the context for the workflow being processed
     */
    void run(ExecutionContext executionContext);

    /** The points in a workflow when context-based autofeatures can run. */
    enum Phase {
        /** After the inner flow starts and before the workflow operation runs. */
        PRE_EXEC,
        /** After the workflow outcome has been recorded. */
        POST_EXEC
    }

}
