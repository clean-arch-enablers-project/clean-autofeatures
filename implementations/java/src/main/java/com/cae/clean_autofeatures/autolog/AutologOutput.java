package com.cae.clean_autofeatures.autolog;

import com.cae.clean_autofeatures.observability.FieldValueReader;
import com.cae.clean_autofeatures.observability.Sensitive;
import com.cae.clean_autofeatures.observability.SensitiveMasker;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Extracts masked values and renders them without invoking application objects' string representations. */
final class AutologOutput {
    private static final int MAX_DEPTH = 12;
    private static final Set<Class<?>> NUMBERS = Set.of(Byte.class, Short.class, Integer.class, Long.class,
            Float.class, Double.class, BigInteger.class, BigDecimal.class);

    private AutologOutput() {
    }

    static String render(Map<String, Object> entry, boolean structured) {
        var fields = new LinkedHashMap<String, Object>();
        var path = new IdentityHashMap<Object, Boolean>();
        entry.forEach((name, value) -> fields.put(name, extract(value, path, 0)));
        return structured ? encode(fields) : renderPlainText(fields);
    }

    private static String renderPlainText(Map<String, Object> fields) {
        var message = new StringBuilder("Inner flow ").append(quotePlainText(fields.get("unitId")))
                .append(" (").append(fields.get("direction")).append(')')
                .append(" under outer flow ").append(quotePlainText(fields.get("outerFlowId")))
                .append(" with correlation ID of ").append(quotePlainText(fields.get("correlationId")));
        appendOutcome(message, fields);
        message.append(" | Annotations: ").append(encode(fields.get("annotations")));

        var steps = (List<?>) fields.get("steps");
        message.append(" | Inner steps: ").append(steps.stream()
                .map(step -> quote(renderStep((Map<?, ?>) step)))
                .collect(Collectors.joining(", ", "[", "]")));
        appendDetails(message, fields);
        return message.toString();
    }

    private static String renderStep(Map<?, ?> fields) {
        var message = new StringBuilder("Step ").append(quotePlainText(fields.get("unitId")))
                .append(" (").append(fields.get("direction")).append(')');
        appendOutcome(message, fields);
        var annotations = (List<?>) fields.get("annotations");
        if (!annotations.isEmpty()) {
            message.append(" It recorded ").append(annotations.stream()
                    .map(AutologOutput::quotePlainText)
                    .collect(Collectors.joining(", "))).append('.');
        }
        appendDetails(message, fields);
        return message.toString();
    }

    private static void appendOutcome(StringBuilder message, Map<?, ?> fields) {
        message.append(" took about ").append(fields.get("latencyMillis")).append("ms and ");
        if (Boolean.TRUE.equals(fields.get("successful"))) {
            message.append("finished successfully.");
        } else {
            message.append("threw an exception: ").append(fields.get("exceptionType")).append('.');
        }
    }

    private static void appendDetails(StringBuilder message, Map<?, ?> fields) {
        if (fields.containsKey("input")) {
            message.append(" | Input: ").append(encode(fields.get("input")));
        }
        if (fields.containsKey("output")) {
            message.append(" | Output: ").append(encode(fields.get("output")));
        }
        if (fields.containsKey("stackTrace")) {
            message.append(" | Stack trace: ").append(encode(fields.get("stackTrace")));
        }
    }

    private static String quotePlainText(Object value) {
        String quoted = quote(String.valueOf(value));
        return "'" + quoted.substring(1, quoted.length() - 1).replace("'", "\\'") + "'";
    }

    private static Object extract(
        Object value,
        IdentityHashMap<Object, Boolean> path,
        int depth) {
        if (value == null || value instanceof String || value instanceof Boolean
                || NUMBERS.contains(value.getClass())) {
            return value;
        }
        if (value instanceof Enum<?> constant) {
            return constant.name();
        }
        if (value instanceof Character || value instanceof Instant || value instanceof UUID) {
            return value.toString();
        }
        if (depth >= MAX_DEPTH) {
            return "[depth limit]";
        }
        if (path.put(value, true) != null) {
            return "[circular reference]";
        }
        try {
            return extractNested(value, path, depth + 1);
        } finally {
            path.remove(value);
        }
    }

    private static Object extractNested(
        Object value,
        IdentityHashMap<Object, Boolean> path,
        int depth) {
        if (value instanceof Optional<?> optional) {
            return extract(optional.orElse(null), path, depth);
        }
        if (value instanceof Map<?, ?> map) {
            return extractMap(map, path, depth);
        }
        if (value instanceof Iterable<?> iterable) {
            return extractIterable(iterable, path, depth);
        }
        if (value.getClass().isArray()) {
            return extractArray(value, path, depth);
        }
        return extractFields(value, path, depth);
    }

    private static Map<String, Object> extractMap(
        Map<?, ?> map,
        IdentityHashMap<Object, Boolean> path,
        int depth) {
        var fields = new LinkedHashMap<String, Object>();
        map.forEach((key, item) -> {
            if (key instanceof String name) {
                fields.put(name, extract(item, path, depth));
            }
        });
        return fields;
    }

    private static List<Object> extractIterable(
        Iterable<?> iterable,
        IdentityHashMap<Object, Boolean> path,
        int depth) {
        var items = new ArrayList<>();
        iterable.forEach(item -> items.add(extract(item, path, depth)));
        return items;
    }

    private static List<Object> extractArray(
        Object array,
        IdentityHashMap<Object, Boolean> path,
        int depth) {
        var items = new ArrayList<>();
        for (int index = 0; index < Array.getLength(array); index++) {
            items.add(extract(Array.get(array, index), path, depth));
        }
        return items;
    }

    private static Map<String, Object> extractFields(
        Object value,
        IdentityHashMap<Object, Boolean> path,
        int depth) {
        var fields = new LinkedHashMap<String, Object>();
        for (Class<?> type = value.getClass(); type != Object.class; type = type.getSuperclass()) {
            for (var field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || field.isSynthetic()
                        || fields.containsKey(field.getName())) {
                    continue;
                }
                captureField(value, field, fields, path, depth);
            }
        }
        return fields;
    }

    private static void captureField(
        Object value,
        Field field,
        Map<String, Object> fields,
        IdentityHashMap<Object, Boolean> path,
        int depth) {
        try {
            var sensitive = field.getAnnotation(Sensitive.class);
            var fieldValue = FieldValueReader.read(value, field);
            fields.put(field.getName(), sensitive == null
                    ? extract(fieldValue, path, depth)
                    : SensitiveMasker.mask(fieldValue, sensitive));
        } catch (ReflectiveOperationException ignored) {
            // Fields that cannot be read are omitted.
        }
    }

    private static String encode(Object value) {
        switch (value) {
            case null -> {
                return "null";
            }
            case Map<?, ?> map -> {
                return map.entrySet().stream()
                        .map(field -> quote((String) field.getKey()) + ":" + encode(field.getValue()))
                        .collect(Collectors.joining(",", "{", "}"));
            }
            case ArrayList<?> items -> {
                return items.stream().map(AutologOutput::encode).collect(Collectors.joining(",", "[", "]"));
            }
            case String text -> {
                return quote(text);
            }
            default -> {
            }
        }
        if (value instanceof Double number && !Double.isFinite(number)
                || value instanceof Float floatNumber && !Float.isFinite(floatNumber)) {
            return quote(value.toString());
        }
        return value.toString();
    }

    private static String quote(String text) {
        var quoted = new StringBuilder("\"");
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            switch (character) {
                case '"' -> quoted.append("\\\"");
                case '\\' -> quoted.append("\\\\");
                default -> {
                    if (Character.isISOControl(character)) {
                        quoted.append("\\u").append(HexFormat.of().toHexDigits((short) character));
                    } else {
                        quoted.append(character);
                    }
                }
            }
        }
        return quoted.append('"').toString();
    }
}
