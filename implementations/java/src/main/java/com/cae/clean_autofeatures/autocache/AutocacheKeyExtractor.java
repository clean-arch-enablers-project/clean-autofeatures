package com.cae.clean_autofeatures.autocache;

import com.cae.clean_autofeatures.autocache.annotations.AutocacheKey;
import com.cae.clean_autofeatures.observability.FieldValueReader;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/** Resolves a string key from an input used by a cached operation. */
public final class AutocacheKeyExtractor {

    private AutocacheKeyExtractor() {
    }

    /**
     * Uses a string input directly or reads a key from its concrete type.
     * An annotated field takes precedence over an annotated method.
     * @param input the cache key or the object declaring one
     * @return the non-null cache key
     * @throws InternalMappedException if the key is absent, unreadable, or declared incorrectly
     */
    public static String extract(Object input) {
        var supplied = Optional.ofNullable(input)
                .orElseThrow(() -> new InternalMappedException("Autocache needs an input to extract a key"));
        if (supplied instanceof String key) {
            return key;
        }
        return readAnnotatedKey(supplied);
    }

    private static String readAnnotatedKey(Object input) {
        var type = input.getClass();
        var fields = Arrays.stream(type.getDeclaredFields())
                .filter(field -> field.isAnnotationPresent(AutocacheKey.class))
                .toList();
        try {
            if (!fields.isEmpty()) {
                return readFieldKey(input, fields);
            }
            return readMethodKey(input);
        } catch (ReflectiveOperationException failure) {
            throw new InternalMappedException("Could not read @AutocacheKey", type.getName(), failure);
        }
    }

    private static String readFieldKey(Object input, List<Field> fields) throws ReflectiveOperationException {
        var field = fields.getFirst();
        if (fields.size() != 1 || field.getType() != String.class) {
            throw new InternalMappedException("Autocache needs one @AutocacheKey String field", input.getClass().getName());
        }
        return requireKey((String) FieldValueReader.read(input, field), field.getName());
    }

    private static String readMethodKey(Object input) throws ReflectiveOperationException {
        var type = input.getClass();
        var methods = Arrays.stream(type.getDeclaredMethods())
                .filter(method -> method.isAnnotationPresent(AutocacheKey.class))
                .toList();
        if (methods.size() != 1) {
            throw new InternalMappedException("Autocache needs one @AutocacheKey method", type.getName());
        }
        var method = methods.getFirst();
        if (method.getParameterCount() != 0 || method.getReturnType() != String.class) {
            throw new InternalMappedException(
                    "An @AutocacheKey method must take no arguments and return a String", method.toString());
        }
        method.trySetAccessible();
        return requireKey((String) method.invoke(input), method.getName());
    }

    private static String requireKey(String key, String member) {
        return Optional.ofNullable(key)
                .orElseThrow(() -> new InternalMappedException("@AutocacheKey returned null", member));
    }
}
