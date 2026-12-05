package com.cae.clean_autofeatures.observability;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Optional;

/** Reads object fields for Autofeatures that inspect execution data. */
public final class FieldValueReader {

    private FieldValueReader() {
    }

    /**
     * Reads a field directly when permitted. Otherwise, tries a public JavaBean getter
     * or the corresponding record accessor.
     * @param instance the object holding the field
     * @param field the field to read
     * @return the field or accessor value, which may be null
     * @throws ReflectiveOperationException if the value could not be read
     */
    public static Object read(Object instance, Field field) throws ReflectiveOperationException {
        if (field.trySetAccessible()) {
            return field.get(instance);
        }
        var getter = findGetter(instance.getClass(), field)
                .orElseThrow(() -> new NoSuchMethodException(field.getName()));
        return getter.invoke(instance);
    }

    private static Optional<Method> findGetter(Class<?> type, Field field) {
        String name = field.getName();
        Class<?> fieldType = field.getType();
        if (field.getDeclaringClass().isRecord()) {
            return findGetter(type, name, fieldType);
        }

        String suffix = accessorSuffix(name);
        if (fieldType == boolean.class || fieldType == Boolean.class) {
            return findGetter(type, "is" + suffix, fieldType)
                    .or(() -> findGetter(type, "get" + suffix, fieldType));
        }
        return findGetter(type, "get" + suffix, fieldType);
    }

    private static String accessorSuffix(String name) {
        int firstCharacter = name.codePointAt(0);
        return Character.toString(Character.toUpperCase(firstCharacter))
                + name.substring(Character.charCount(firstCharacter));
    }

    private static Optional<Method> findGetter(
        Class<?> type,
        String name,
        Class<?> fieldType) {
        try {
            var getter = type.getMethod(name);
            if (!Modifier.isStatic(getter.getModifiers()) && fieldType.isAssignableFrom(getter.getReturnType())) {
                return Optional.of(getter);
            }
        } catch (NoSuchMethodException ignored) {
            // This accessor name is unavailable.
        }
        return Optional.empty();
    }
}
