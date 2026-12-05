package com.cae.clean_autofeatures.autodoc;

import com.cae.clean_autofeatures.DuringDeliveryAutofeature;
import com.cae.clean_autofeatures.autodoc.Documentation.BusinessEntityDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.ComponentDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.FieldDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.InboundDependencyDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.MethodDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.OutboundDependencyDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.ParameterDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.PortDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.UseCaseDocumentation;
import com.cae.clean_autofeatures.autodoc.annotations.AutodocNote;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;
import com.cae.clean_ontology.BusinessEntities;
import com.cae.clean_ontology.BusinessEntity;
import com.cae.clean_ontology.Ontology;
import com.cae.clean_ontology.OntologyRole;
import com.cae.clean_ontology.Port;
import com.cae.clean_ontology.UseCase;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.jar.JarFile;
import java.util.zip.ZipFile;

/** Catalogs the ontology declarations in selected application build outputs. */
public class AutodocEngine implements DuringDeliveryAutofeature {

    /** Shared Autodoc engine. */
    public static final AutodocEngine SINGLETON = new AutodocEngine();

    private static final Set<String> DESCRIPTOR_FILES = Set.of("module-info.class", "package-info.class");

    /** Creates an Autodoc engine. */
    public AutodocEngine() {}

    /**
     * Inspects ontology declarations and Java member signatures without initializing the selected classes.
     * @param outputs compiled class directories or JARs to include in the catalog
     * @param classLoader the loader that can resolve those classes and their dependencies
     * @return an immutable catalog of annotated types, ordered and keyed by binary class name
     * @throws InternalMappedException if an input is missing, an output cannot be read,
     * a class cannot be inspected, or a type declares conflicting ontology roles
     */
    public Map<String, Documentation> scan(List<Path> outputs, ClassLoader classLoader) {
        var selectedOutputs = Optional.ofNullable(outputs)
                .orElseThrow(() -> new InternalMappedException("Autodoc requires a list of build outputs"));
        var loader = Optional.ofNullable(classLoader)
                .orElseThrow(() -> new InternalMappedException("Autodoc requires a class loader"));
        var classes = discoverClassNames(selectedOutputs);
        var catalog = new TreeMap<String, Documentation>();
        for (var className : classes) {
            inspect(className, loader).ifPresent(entry -> catalog.put(className, entry));
        }
        return Collections.unmodifiableMap(catalog);
    }

    private static Set<String> discoverClassNames(List<Path> outputs) {
        var names = new TreeSet<String>();
        for (var output : outputs) {
            var path = Optional.ofNullable(output)
                    .orElseThrow(() -> new InternalMappedException("Autodoc requires a path for each build output"));
            collectClassNames(path, names);
        }
        return names;
    }

    private static void collectClassNames(Path output, Set<String> names) {
        try {
            if (Files.isDirectory(output)) {
                scanDirectory(output, names);
            } else {
                scanJar(output, names);
            }
        } catch (IOException | UncheckedIOException failure) {
            throw new InternalMappedException("Autodoc could not read a build output", output.toString(), failure);
        }
    }

    private static void scanDirectory(Path output, Set<String> names) throws IOException {
        try (var files = Files.walk(output)) {
            files.filter(Files::isRegularFile)
                    .map(output::relativize)
                    .map(path -> path.toString().replace(File.separatorChar, '/'))
                    .forEach(path -> addClassName(path, names));
        }
    }

    private static void scanJar(Path output, Set<String> names) throws IOException {
        try (var jar = new JarFile(output.toFile(), true, ZipFile.OPEN_READ, JarFile.runtimeVersion())) {
            jar.versionedStream().forEach(entry -> addClassName(entry.getName(), names));
        }
    }

    private static void addClassName(String path, Set<String> names) {
        if (!path.endsWith(".class") || path.startsWith("META-INF/")) {
            return;
        }
        var fileName = path.substring(path.lastIndexOf('/') + 1);
        if (!DESCRIPTOR_FILES.contains(fileName)) {
            names.add(path.substring(0, path.length() - ".class".length()).replace('/', '.'));
        }
    }

    private static Optional<Documentation> inspect(String className, ClassLoader classLoader) {
        try {
            var type = Class.forName(className, false, classLoader);
            var roles = Ontology.rolesOf(type);
            if (roles.isEmpty()) {
                return Optional.empty();
            }
            if (roles.size() > 1) {
                throw new InternalMappedException(
                        "Autodoc found conflicting ontology roles", className + " declares " + roles);
            }
            return Optional.of(describe(type, roles.getFirst()));
        } catch (InternalMappedException failure) {
            throw failure;
        } catch (ClassNotFoundException | LinkageError | RuntimeException failure) {
            throw new InternalMappedException("Autodoc could not inspect a class", className, failure);
        }
    }

    private static Documentation describe(Class<?> type, OntologyRole role) {
        var component = describeComponent(type);
        return switch (role) {
            case BUSINESS_ENTITY -> describeBusinessEntity(type, component);
            case USE_CASE -> describeUseCase(type.getDeclaredAnnotation(UseCase.class), component);
            case PORT -> new PortDocumentation(component, type.getDeclaredAnnotation(Port.class).necessityType());
            case INBOUND_DEPENDENCY -> new InboundDependencyDocumentation(component);
            case OUTBOUND_DEPENDENCY -> new OutboundDependencyDocumentation(component);
        };
    }

    private static BusinessEntityDocumentation describeBusinessEntity(Class<?> type, ComponentDocumentation component) {
        var entity = type.getDeclaredAnnotation(BusinessEntity.class);
        return new BusinessEntityDocumentation(component, List.of(entity.canonicalNames()), BusinessEntities.rolesOf(type));
    }

    private static UseCaseDocumentation describeUseCase(UseCase useCase, ComponentDocumentation component) {
        return new UseCaseDocumentation(
                component,
                useCase.boundary(),
                useCase.authorization(),
                useCase.requirement(),
                useCase.operationType(),
                Arrays.stream(useCase.affectedOwnerTypes()).map(Class::getName).toList());
    }

    private static ComponentDocumentation describeComponent(Class<?> type) {
        var qualifiedName = Objects.requireNonNullElse(type.getCanonicalName(), type.getName());
        return new ComponentDocumentation(qualifiedName, describeFields(type), describeMethods(type), readNote(type));
    }

    private static List<FieldDocumentation> describeFields(Class<?> type) {
        return Arrays.stream(type.getDeclaredFields())
                .filter(field -> !field.isSynthetic())
                .sorted(Comparator.comparing(Field::getName))
                .map(AutodocEngine::describeField)
                .toList();
    }

    private static FieldDocumentation describeField(Field field) {
        return new FieldDocumentation(
                field.getName(), field.getGenericType().getTypeName(), Modifier.toString(field.getModifiers()),
                readNote(field));
    }

    private static List<MethodDocumentation> describeMethods(Class<?> type) {
        return Arrays.stream(type.getDeclaredMethods())
                .filter(method -> !method.isSynthetic())
                .sorted(Comparator.comparing(Method::getName).thenComparing(Method::toGenericString))
                .map(AutodocEngine::describeMethod)
                .toList();
    }

    private static MethodDocumentation describeMethod(Method method) {
        var modifiers = Modifier.toString(method.getModifiers() & Modifier.methodModifiers());
        var parameters = Arrays.stream(method.getParameters()).map(AutodocEngine::describeParameter).toList();
        var exceptionTypes = Arrays.stream(method.getGenericExceptionTypes()).map(Type::getTypeName).toList();
        return new MethodDocumentation(
                method.getName(), method.getGenericReturnType().getTypeName(), modifiers,
                parameters, method.isVarArgs(), exceptionTypes, readNote(method));
    }

    private static ParameterDocumentation describeParameter(Parameter parameter) {
        return new ParameterDocumentation(
                parameter.getName(), parameter.getParameterizedType().getTypeName(), parameter.isNamePresent(),
                readNote(parameter));
    }

    private static String readNote(AnnotatedElement element) {
        return Optional.ofNullable(element.getDeclaredAnnotation(AutodocNote.class))
                .map(AutodocNote::value)
                .orElse(null);
    }
}
