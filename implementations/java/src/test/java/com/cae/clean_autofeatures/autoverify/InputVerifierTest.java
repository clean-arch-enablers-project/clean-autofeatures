package com.cae.clean_autofeatures.autoverify;

import com.cae.clean_autofeatures.autoverify.annotations.NotNull;
import com.cae.clean_autofeatures.autoverify.verifiers.InputVerifier;
import com.cae.clean_autofeatures.autoverify.verifiers.NotNullVerifier;
import com.cae.clean_mapped_exceptions.specifics.InputMappedException;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InputVerifierTest {

    @Test
    void verifiesDirectlyWithTheRegisteredConstraints() {
        var registration = new AutoverifyConfiguration.Registration<>(NotNull.class, new NotNullVerifier());
        var verifier = new InputVerifier(List.of(registration));

        verifier.verify(new Input("NB-1"));
        var failure = assertThrows(InputMappedException.class, () -> verifier.verify(new Input(null)));

        assertEquals("Input field 'sku' is required.", failure.getBriefPublicMessage());
    }

    @Test
    void checksTheSameInputInBothConcurrentVerifications() throws Exception {
        var entered = new CountDownLatch(1);
        var resume = new CountDownLatch(1);
        var calls = new AtomicInteger();
        var registration = new AutoverifyConfiguration.Registration<>(NotNull.class, (annotation, value, path, nested) -> {
            if (calls.incrementAndGet() == 1) {
                entered.countDown();
                try {
                    assertTrue(resume.await(5, TimeUnit.SECONDS));
                } catch (InterruptedException interruption) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(interruption);
                }
            }
            throw new InputMappedException("SKU is required");
        });
        var verifier = new InputVerifier(List.of(registration));
        var input = new Input(null);

        try (var executor = Executors.newSingleThreadExecutor()) {
            var first = executor.submit(() -> assertThrows(InputMappedException.class, () -> verifier.verify(input)));
            try {
                assertTrue(entered.await(5, TimeUnit.SECONDS));
                assertThrows(InputMappedException.class, () -> verifier.verify(input));
            } finally {
                resume.countDown();
            }
            first.get(5, TimeUnit.SECONDS);
        }
        assertEquals(2, calls.get());
    }

    @Test
    void rejectsAMissingVerificationMode() {
        assertThrows(InternalMappedException.class, () -> new InputVerifier(List.of(), null));
    }

    @Test
    void reportsAFailureAtTheRootWithoutInventingAFieldPath() {
        var verifier = new InputVerifier(List.of(), VerificationMode.FULL);

        var failure = assertThrows(InternalMappedException.class, () -> verifier.verify(null));

        assertEquals(1, failure.getSuppressed().length);
        assertEquals(failure.getSuppressed()[0].getMessage(), failure.getDetails().orElseThrow());
    }

    private record Input(@NotNull String sku) {
    }
}
