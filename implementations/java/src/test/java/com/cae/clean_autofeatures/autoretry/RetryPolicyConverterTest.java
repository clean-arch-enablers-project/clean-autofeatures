package com.cae.clean_autofeatures.autoretry;

import com.cae.clean_autofeatures.autoretry.annotations.Autoretry;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;
import com.cae.clean_trier.retry.RetryPolicy;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RetryPolicyConverterTest {

    @Test
    void convertsPoliciesAndUsesTheLastDeclarationForEachExceptionType() throws NoSuchMethodException {
        var annotation = Port.class.getMethod("load").getAnnotation(Autoretry.class);

        var policies = RetryPolicyConverter.convert(annotation);

        assertEquals(Map.of(
                IOException.class, RetryPolicy.of(3, 50, TimeUnit.MILLISECONDS),
                TimeoutException.class, RetryPolicy.of(2, 1, TimeUnit.SECONDS)
        ), policies);
        assertThrows(UnsupportedOperationException.class, () -> policies.clear());
    }

    @Test
    void convertsAnEmptyDeclarationToAnEmptyMap() throws NoSuchMethodException {
        var annotation = Port.class.getMethod("withoutRetries").getAnnotation(Autoretry.class);

        assertEquals(Map.of(), RetryPolicyConverter.convert(annotation));
    }

    @Test
    void reportsInvalidSettingsWithTheirExceptionTypeAndTrierCause() throws NoSuchMethodException {
        var annotation = Port.class.getMethod("withInvalidPolicy").getAnnotation(Autoretry.class);

        var failure = assertThrows(InternalMappedException.class, () -> RetryPolicyConverter.convert(annotation));

        assertTrue(failure.getDetails().orElseThrow().contains(IOException.class.getName()));
        assertInstanceOf(IllegalArgumentException.class, failure.getCause());
    }

    @Test
    void rejectsAMissingAnnotation() {
        assertThrows(InternalMappedException.class, () -> RetryPolicyConverter.convert(null));
    }

    private interface Port {
        @Autoretry({
                @Autoretry.Policy(
                        exceptionType = IOException.class, maxRetries = 1, baseTime = 0, timeUnit = TimeUnit.SECONDS),
                @Autoretry.Policy(
                        exceptionType = TimeoutException.class, maxRetries = 2, baseTime = 1, timeUnit = TimeUnit.SECONDS),
                @Autoretry.Policy(exceptionType = IOException.class, maxRetries = 3, baseTime = 50,
                        timeUnit = TimeUnit.MILLISECONDS)
        })
        void load();

        @Autoretry({})
        void withoutRetries();

        @Autoretry(@Autoretry.Policy(
                exceptionType = IOException.class, maxRetries = -1, baseTime = 0, timeUnit = TimeUnit.SECONDS))
        void withInvalidPolicy();
    }
}
