package com.cae.clean_autofeatures.observability;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class SensitiveMaskerTest {

    @Test
    void masksScalarValuesWithoutInvokingApplicationStringRepresentations() throws NoSuchFieldException {
        var settings = MaskingOptions.class.getDeclaredField("masked").getAnnotation(Sensitive.class);

        assertEquals("******", SensitiveMasker.mask(Status.ACTIVE, settings));
        assertEquals("*", SensitiveMasker.mask('x', settings));
        assertEquals("****", SensitiveMasker.mask(true, settings));
        assertEquals("*****", SensitiveMasker.mask(new BigDecimal("12.50"), settings));
        assertEquals("***", SensitiveMasker.mask(null, settings));
        assertEquals("***", SensitiveMasker.mask(new OpaqueValue(), settings));
    }

    @Test
    void masksUnicodeCharactersAndAppliesFixedLengthBeforePartialExposure() throws NoSuchFieldException {
        var left = MaskingOptions.class.getDeclaredField("left").getAnnotation(Sensitive.class);
        var right = MaskingOptions.class.getDeclaredField("right").getAnnotation(Sensitive.class);
        var fixed = MaskingOptions.class.getDeclaredField("fixed").getAnnotation(Sensitive.class);
        String lock = Character.toString(0x1F512);

        assertEquals(lock + "****", SensitiveMasker.mask(lock + "abcd", left));
        assertEquals("****" + lock, SensitiveMasker.mask("abcd" + lock, right));
        assertEquals("*", SensitiveMasker.mask(lock, right));
        assertEquals("*****", SensitiveMasker.mask(null, fixed));
        assertEquals("*****", SensitiveMasker.mask(new OpaqueValue(), fixed));
    }

    @Test
    void keepsTheOriginalValueForAnUnannotatedArgument() throws NoSuchMethodException {
        var ordinary = SensitiveMaskerTest.class.getDeclaredMethod("accept", Object.class).getParameters()[0];
        var value = new OpaqueValue();

        assertSame(value, SensitiveMasker.maskIfSensitive(value, ordinary));
        assertNull(SensitiveMasker.maskIfSensitive(null, ordinary));
    }

    private static void accept(Object argument) {
    }

    private enum Status {
        ACTIVE;

        @Override
        public String toString() {
            throw new AssertionError("Masking should use the enum constant name");
        }
    }

    private record MaskingOptions(
            @Sensitive Object masked,
            @Sensitive(unmaskedAmount = 1) Object left,
            @Sensitive(unmaskedAmount = 1, unmaskFromLeft = false) Object right,
            @Sensitive(unmaskedAmount = 2, defaultMaskedAmount = 5) Object fixed) {
    }

    private static final class OpaqueValue {
        @Override
        public String toString() {
            throw new AssertionError("Masking should not stringify application objects");
        }
    }
}
