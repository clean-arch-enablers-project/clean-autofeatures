package com.cae.clean_autofeatures.concurrency;

import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Runs autofeature tasks with a bounded queue and caller-runs backpressure. */
public abstract class DefaultAutofeatureExecutor implements Executor, AutoCloseable {

    private final ThreadPoolExecutor pool;

    /**
     * Creates a pool whose workers start on demand and drain on JVM shutdown.
     * @param poolName the name used for workers and the shutdown hook
     */
    protected DefaultAutofeatureExecutor(String poolName) {
        this.pool = createPool(poolName);
        Runtime.getRuntime().addShutdownHook(
                Thread.ofPlatform().name(poolName + "-ShutdownHook").unstarted(this::close));
    }

    private static ThreadPoolExecutor createPool(String poolName) {
        return new ThreadPoolExecutor(
                5,
                10,
                60,
                TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(100),
                Thread.ofPlatform().daemon().name(poolName + "-", 1).factory(),
                (task, executor) -> {
                    if (executor.isShutdown()) {
                        throw new RejectedExecutionException(poolName + " is shut down");
                    }
                    task.run();
                });
    }

    /**
     * Schedules an autofeature task. If the pool and queue are full, the caller runs it.
     * @param task the autofeature task
     * @throws RejectedExecutionException if the executor is shut down
     */
    @Override
    public final void execute(Runnable task) {
        this.pool.execute(task);
    }

    /** Shuts down this pool, allowing up to eight seconds for accepted tasks to finish. */
    @Override
    public final void close() {
        this.pool.shutdown();
        try {
            if (!this.pool.awaitTermination(8, TimeUnit.SECONDS)) {
                this.pool.shutdownNow();
            }
        } catch (InterruptedException interruption) {
            this.pool.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
