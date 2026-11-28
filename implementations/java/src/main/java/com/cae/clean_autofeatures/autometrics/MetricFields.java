package com.cae.clean_autofeatures.autometrics;

import com.cae.clean_autofeatures.autometrics.annotations.MetricField;
import com.cae.clean_autofeatures.observability.FieldValueReader;
import com.cae.clean_autofeatures.observability.Sensitive;

import java.lang.reflect.Modifier;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;

/** Selects explicitly opted-in I/O values for the metric schema. */
final class MetricFields {

    private MetricFields() {
    }

    static Map<String, Object> extract(Object data) {
        var fields = new LinkedHashMap<String, Object>();
        var seenNames = new HashSet<String>();
        for (Class<?> type = data.getClass(); type != Object.class; type = type.getSuperclass()) {
            for (var field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || field.isSynthetic() || !seenNames.add(field.getName())
                        || !field.isAnnotationPresent(MetricField.class) || field.isAnnotationPresent(Sensitive.class)) {
                    continue;
                }
                try {
                    Object value = FieldValueReader.read(data, field);
                    if (value != null) {
                        fields.put(field.getName(), value);
                    }
                } catch (ReflectiveOperationException ignored) {
                    // Fields that cannot be read are omitted.
                }
            }
        }
        return fields;
    }
}
