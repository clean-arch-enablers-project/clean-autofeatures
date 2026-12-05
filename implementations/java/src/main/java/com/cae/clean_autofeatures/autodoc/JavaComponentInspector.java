package com.cae.clean_autofeatures.autodoc;

import com.cae.clean_autofeatures.autocache.annotations.Autocache;
import com.cae.clean_autofeatures.autocache.annotations.AutocacheKey;
import com.cae.clean_autofeatures.autodoc.Documentation.CacheDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.ComponentDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.FieldDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.MethodDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.ModelDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.ParameterDocumentation;
import com.cae.clean_autofeatures.autodoc.annotations.AutodocNote;
import com.cae.clean_autofeatures.autoverify.AutoverifyConfiguration;
import com.cae.clean_autofeatures.autoverify.annotations.Valid;
import com.cae.clean_ontology.OntologyRole;

import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Field;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.WildcardType;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/** Reads Java signatures and Autofeatures declarations for a catalog entry. */
final class JavaComponentInspector {

    private static final List<Class<? extends Annotation>> CONSTRAINT_TYPES =
            AutoverifyConfiguration.builtInConstraintTypes();
    private static final Set<OntologyRole> OPERATION_ROLES = Set.of(OntologyRole.USE_CASE, OntologyRole.PORT);

    private JavaComponentInspector() {}

    static ComponentDocumentation describe(Class<?> type, OntologyRole role) {
        var qualifiedName = Objects.requireNonNullElse(type.getCanonicalName(), type.getName());
        var fields = declaredFields(type).map(JavaComponentInspector::describeField).toList();
        var methods = describeMethods(type, OPERATION_ROLES.contains(role));
        return new ComponentDocumentation(qualifiedName, fields, methods, readNote(type), readCache(type));
    }

    private static Stream<Field> declaredFields(Class<?> type) {
        return Arrays.stream(type.getDeclaredFields())
                .filter(field -> !field.isSynthetic())
                .sorted(Comparator.comparing(Field::getName));
    }

    private static FieldDocumentation describeField(Field field) {
        var constraints = CONSTRAINT_TYPES.stream().filter(field::isAnnotationPresent).map(Class::getName).toList();
        return new FieldDocumentation(
                field.getName(), field.getGenericType().getTypeName(), describeModifiers(field.getModifiers()),
                readNote(field), constraints);
    }

    private static List<MethodDocumentation> describeMethods(Class<?> type, boolean publicOperations) {
        var methods = publicOperations ? publicMethods(type) : Arrays.stream(type.getDeclaredMethods());
        return methods
                .filter(method -> !method.isSynthetic())
                .sorted(Comparator.comparing(Method::getName).thenComparing(Method::toGenericString))
                .map(method -> describeMethod(method, publicOperations))
                .toList();
    }

    private static Stream<Method> publicMethods(Class<?> type) {
        return Arrays.stream(type.getMethods()).filter(method -> method.getDeclaringClass() != Object.class);
    }

    private static MethodDocumentation describeMethod(Method method, boolean publicOperation) {
        var returnType = method.getGenericReturnType();
        var modifiers = describeModifiers(method.getModifiers() & Modifier.methodModifiers());
        var parameters = Arrays.stream(method.getParameters())
                .map(parameter -> describeParameter(parameter, publicOperation))
                .toList();
        var exceptionTypes = Arrays.stream(method.getGenericExceptionTypes()).map(Type::getTypeName).toList();
        return new MethodDocumentation(
                method.getName(), returnType.getTypeName(), modifiers, parameters, method.isVarArgs(), exceptionTypes,
                readNote(method), describeModels(returnType), readCache(method));
    }

    private static List<String> describeModifiers(int flags) {
        return Arrays.stream(Modifier.toString(flags).split(" "))
                .filter(modifier -> !modifier.isEmpty())
                .toList();
    }

    private static ParameterDocumentation describeParameter(Parameter parameter, boolean publicOperation) {
        var type = parameter.getParameterizedType();
        var cacheKey = publicOperation && parameter.isAnnotationPresent(AutocacheKey.class) ? Boolean.TRUE : null;
        return new ParameterDocumentation(
                parameter.getName(), type.getTypeName(), parameter.isNamePresent(), readNote(parameter),
                describeModels(type), cacheKey);
    }

    private static List<ModelDocumentation> describeModels(Type type) {
        var models = new LinkedHashMap<Class<?>, ModelDocumentation>();
        collectModels(type, models);
        return List.copyOf(models.values());
    }

    private static void collectModels(Type type, Map<Class<?>, ModelDocumentation> models) {
        switch (type) {
            case Class<?> javaType -> collectClassModel(javaType, models);
            case ParameterizedType generic -> {
                collectModels(generic.getRawType(), models);
                for (var argument : generic.getActualTypeArguments()) {
                    collectModels(argument, models);
                }
            }
            case GenericArrayType array -> collectModels(array.getGenericComponentType(), models);
            case WildcardType wildcard -> Stream.concat(
                            Arrays.stream(wildcard.getLowerBounds()), Arrays.stream(wildcard.getUpperBounds()))
                    .forEach(bound -> collectModels(bound, models));
            default -> {
                // Unresolved type variables are represented by name in the signature.
            }
        }
    }

    private static void collectClassModel(Class<?> type, Map<Class<?>, ModelDocumentation> models) {
        if (type.isArray()) {
            collectModels(type.componentType(), models);
            return;
        }
        if (!isApplicationType(type) || models.containsKey(type)) {
            return;
        }
        var fields = modelFields(type).toList();
        models.put(type, new ModelDocumentation(
                type.getName(), fields.stream().map(JavaComponentInspector::describeField).toList()));
        fields.stream().filter(field -> field.isAnnotationPresent(Valid.class)).map(Field::getGenericType)
                .forEach(nested -> collectModels(nested, models));
    }

    private static Stream<Field> modelFields(Class<?> type) {
        return Stream.<Class<?>>iterate(type, Objects::nonNull, Class::getSuperclass)
                .filter(JavaComponentInspector::isApplicationType)
                .flatMap(JavaComponentInspector::declaredFields)
                .filter(field -> !Modifier.isStatic(field.getModifiers()));
    }

    private static boolean isApplicationType(Class<?> type) {
        var loader = type.getClassLoader();
        return loader != null && loader != ClassLoader.getPlatformClassLoader();
    }

    private static String readNote(AnnotatedElement element) {
        return Optional.ofNullable(element.getDeclaredAnnotation(AutodocNote.class))
                .map(AutodocNote::value)
                .orElse(null);
    }

    private static CacheDocumentation readCache(AnnotatedElement element) {
        return Optional.ofNullable(element.getDeclaredAnnotation(Autocache.class))
                .map(JavaComponentInspector::describeCache)
                .orElse(null);
    }

    private static CacheDocumentation describeCache(Autocache cache) {
        return new CacheDocumentation(
                cache.ttl(),
                cache.ttlTimeUnit(),
                cache.ttlBasedCleanupFrequency(),
                cache.ttlBasedCleanupFrequencyTimeUnit(),
                cache.size(),
                cache.evictionType(),
                cache.evictionBasedCleanupFrequency(),
                cache.evictionBasedCleanupFrequencyTimeUnit());
    }
}
