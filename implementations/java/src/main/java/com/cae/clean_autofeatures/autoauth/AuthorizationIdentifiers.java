package com.cae.clean_autofeatures.autoauth;

import com.cae.clean_autofeatures.autoauth.annotations.ResourceId;
import com.cae.clean_autofeatures.autoauth.annotations.ResourceOwnerId;
import com.cae.clean_autofeatures.observability.FieldValueReader;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;
import com.cae.clean_ontology.BusinessEntities;

import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Reads the identifiers declared on a recorded use-case input. */
final class AuthorizationIdentifiers {

    private AuthorizationIdentifiers() {}

    static List<String> findOwnerIds(Object input) {
        var ownerIds = new LinkedHashSet<String>();
        for (var field : findIdentifierFields(input.getClass(), ResourceOwnerId.class)) {
            var value = readField(input, field);
            if (value instanceof Collection<?> collection) {
                collection.forEach(id -> asIdentifier(id, field).ifPresent(ownerIds::add));
            } else {
                asIdentifier(value, field).ifPresent(ownerIds::add);
            }
        }
        return List.copyOf(ownerIds);
    }

    static Resource requireResourceId(Object input) {
        var fields = findIdentifierFields(input.getClass(), ResourceId.class);
        if (fields.size() != 1) {
            throw new InternalMappedException(
                    "Autoauth requires owner IDs or a single @ResourceId field",
                    input.getClass().getName()
            );
        }
        var field = fields.getFirst();
        var id = asIdentifier(readField(input, field), field)
                .orElseThrow(() -> new InternalMappedException("Autoauth requires a resource ID", field.toString()));
        return new Resource(id, requireResourceType(field));
    }

    private static List<Field> findIdentifierFields(Class<?> inputType, Class<? extends Annotation> marker) {
        var fields = new ArrayList<Field>();
        for (Class<?> type = inputType; type != Object.class; type = type.getSuperclass()) {
            for (var field : type.getDeclaredFields()) {
                if (field.isAnnotationPresent(marker)) {
                    fields.add(field);
                }
            }
        }
        return fields;
    }

    private static Object readField(Object input, Field field) {
        if (Modifier.isStatic(field.getModifiers())) {
            throw new InternalMappedException("Autoauth identifiers must be instance fields", field.toString());
        }
        try {
            return FieldValueReader.read(input, field);
        } catch (ReflectiveOperationException cause) {
            throw new InternalMappedException("Could not read an Autoauth identifier", field.toString(), cause);
        }
    }

    private static Optional<String> asIdentifier(Object value, Field field) {
        return switch (value) {
            case null -> Optional.empty();
            case String text -> Optional.of(text).filter(id -> !id.isBlank());
            case UUID uuid -> Optional.of(uuid.toString());
            case Integer number -> Optional.of(number.toString());
            case Long number -> Optional.of(number.toString());
            default -> throw new InternalMappedException("Unsupported Autoauth identifier type", field.toString());
        };
    }

    private static Class<?> requireResourceType(Field field) {
        var type = field.getDeclaredAnnotation(ResourceId.class).resourceType();
        if (type != Void.class && !BusinessEntities.isResource(type)) {
            throw new InternalMappedException("Autoauth requires a resource type declaring @BusinessEntity", field.toString());
        }
        return type;
    }

    record Resource(String id, Class<?> type) {}
}
