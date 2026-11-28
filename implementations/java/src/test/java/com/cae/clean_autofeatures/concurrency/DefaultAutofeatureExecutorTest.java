package com.cae.clean_autofeatures.concurrency;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicReference;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DefaultAutofeatureExecutorTest {

    @Test
    void runsTasksOnNamedDaemonWorkersAndRejectsAfterShutdown() throws Exception {
        var executor = new TestExecutor();
        var completed = new CompletableFuture<Thread>();

        try (executor) {
            executor.execute(() -> completed.complete(Thread.currentThread()));
            var worker = completed.get(5, SECONDS);
            assertTrue(worker.getName().startsWith("AutofeatureTest-"));
            assertTrue(worker.isDaemon());
        }

        assertThrows(RejectedExecutionException.class, () -> executor.execute(() -> { }));
    }

    @Test
    void runsOnTheSubmittingThreadWhenWorkersAndQueueAreFull() {
        var release = new CountDownLatch(1);
        var executedOn = new AtomicReference<Thread>();
        var submittingThread = Thread.currentThread();
        try (var executor = new TestExecutor()) {
            try {
                int workersAndQueueCapacity = 10 + 100;
                for (int index = 0; index < workersAndQueueCapacity; index++) {
                    executor.execute(() -> {
                        assertNotSame(submittingThread, Thread.currentThread(), "The executor saturated early");
                        awaitRelease(release);
                    });
                }
                executor.execute(() -> executedOn.set(Thread.currentThread()));

                assertSame(submittingThread, executedOn.get());
            } finally {
                release.countDown();
            }
        }
    }

    @Test
    @Timeout(25)
    void interruptsUnfinishedTasksAfterTheShutdownGracePeriod() throws Exception {
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var interrupted = new CountDownLatch(1);

        var executor = new TestExecutor();
        try {
            executor.execute(() -> runUntilReleased(started, release, interrupted));
            assertTrue(started.await(5, SECONDS));

            executor.close();

            assertTrue(interrupted.await(5, SECONDS));
        } finally {
            release.countDown();
            executor.close();
        }
    }

    @Test
    void preservesTheClosingThreadsInterruptStatus() throws Exception {
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var workerInterrupted = new CountDownLatch(1);
        var closerInterrupted = new CompletableFuture<Boolean>();

        var executor = new TestExecutor();
        try {
            executor.execute(() -> runUntilReleased(started, release, workerInterrupted));
            assertTrue(started.await(5, SECONDS));

            Thread.ofPlatform().daemon().start(() -> {
                Thread.currentThread().interrupt();
                executor.close();
                closerInterrupted.complete(Thread.currentThread().isInterrupted());
            });

            assertTrue(closerInterrupted.get(5, SECONDS));
            assertTrue(workerInterrupted.await(5, SECONDS));
        } finally {
            release.countDown();
            executor.close();
        }
    }

    private static void awaitRelease(CountDownLatch release) {
        try {
            release.await();
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
        }
    }

    private static void runUntilReleased(CountDownLatch started, CountDownLatch release,
                                         CountDownLatch interrupted) {
        started.countDown();
        try {
            release.await();
        } catch (InterruptedException failure) {
            interrupted.countDown();
            Thread.currentThread().interrupt();
        }
    }

    private static final class TestExecutor extends DefaultAutofeatureExecutor {

        private TestExecutor() {
            super("AutofeatureTest");
        }
    }
}
