package com.cae.clean_autofeatures.observability;

import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;

import java.lang.reflect.Parameter;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Optional;
import java.util.Set;

/** Applies the masking options from {@link Sensitive} to a single value. */
public final class SensitiveMasker {

    private static final Set<Class<?>> NUMBERS = Set.of(Byte.class, Short.class, Integer.class, Long.class,
            Float.class, Double.class, BigInteger.class, BigDecimal.class);

    private SensitiveMasker() {
    }

    /**
     * Masks an argument when its parameter declares {@link Sensitive}.
     * @param value the argument value, which may be null
     * @param parameter the parameter declaration for the argument
     * @return the masked string if the parameter is sensitive, or the original argument otherwise
     * @throws InternalMappedException if the parameter is null
     */
    public static Object maskIfSensitive(Object value, Parameter parameter) {
        var declaredParameter = Optional.ofNullable(parameter)
                .orElseThrow(() -> new InternalMappedException(
                        "SensitiveMasker needs a valid Parameter",
                        "It was null"
                ));
        return Optional.ofNullable(declaredParameter.getAnnotation(Sensitive.class))
                .<Object>map(sensitive -> mask(value, sensitive))
                .orElse(value);
    }

    /**
     * Masks a value using the supplied annotation settings. A positive fixed mask length takes precedence.
     * With length-based masking, a nonempty scalar value always has at least one character masked.
     * Null values and values without a supported scalar representation use three asterisks unless
     * the annotation specifies a positive fixed mask length.
     * @param value the value to mask, which may be null
     * @param sensitive the annotation that supplies the masking options
     * @return the masked representation of the value
     * @throws InternalMappedException if the annotation is null
     */
    public static String mask(Object value, Sensitive sensitive) {
        var settings = Optional.ofNullable(sensitive)
                .orElseThrow(() -> new InternalMappedException(
                        "SensitiveMasker needs a valid Sensitive annotation",
                        "It was null"
                ));
        int fixedMaskLength = settings.defaultMaskedAmount();
        if (fixedMaskLength > 0) {
            return "*".repeat(fixedMaskLength);
        }
        return scalarText(value).map(text -> maskByLength(text, settings)).orElse("***");
    }

    private static Optional<String> scalarText(Object value) {
        if (value == null) {
            return Optional.empty();
        }
        if (value instanceof Enum<?> constant) {
            return Optional.of(constant.name());
        }
        if (value instanceof String || value instanceof Character || value instanceof Boolean
                || NUMBERS.contains(value.getClass())) {
            return Optional.of(value.toString());
        }
        return Optional.empty();
    }

    private static String maskByLength(String original, Sensitive settings) {
        int length = original.codePointCount(0, original.length());
        int visible = Math.clamp(settings.unmaskedAmount(), 0, Math.max(0, length - 1));
        String hidden = "*".repeat(length - visible);
        if (settings.unmaskFromLeft()) {
            return original.substring(0, original.offsetByCodePoints(0, visible)) + hidden;
        }
        return hidden + original.substring(original.offsetByCodePoints(0, length - visible));
    }
}
