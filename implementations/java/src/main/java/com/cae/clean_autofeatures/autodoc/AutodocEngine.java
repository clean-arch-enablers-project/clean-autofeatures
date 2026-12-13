package com.cae.clean_autofeatures.autodoc;

import com.cae.clean_autofeatures.autodoc.AutodocCatalog.Entry;
import com.cae.clean_autofeatures.autodoc.Documentation.BusinessEntityDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.ComponentDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.InboundDependencyDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.OutboundDependencyDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.PortDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.UseCaseDocumentation;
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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.jar.JarFile;
import java.util.stream.Stream;
import java.util.zip.ZipFile;

/** Catalogs the ontology declarations in selected application build outputs. */
public class AutodocEngine {

    /** Shared Autodoc engine. */
    public static final AutodocEngine SINGLETON = new AutodocEngine();

    private static final Set<String> DESCRIPTOR_FILES = Set.of("module-info.class", "package-info.class");

    /** Creates an Autodoc engine. */
    public AutodocEngine() {}

    /**
     * Inspects classes without initializing them, writes each entry to the catalog, and opens the finished file.
     * @param outputs compiled class directories or JARs to include in the catalog
     * @param classLoader the loader that can resolve those classes and their dependencies
     * @param catalogFile the destination JSON Lines file
     * @return a closeable reader of the generated entries in binary class name order
     * @throws InternalMappedException if an input is missing, an output cannot be read,
     * a class cannot be inspected, a type declares conflicting ontology roles, or the catalog cannot be written
     */
    public AutodocCatalog.Reader scan(
        List<Path> outputs,
        ClassLoader classLoader,
        Path catalogFile) {
        return AutodocCatalog.writeAndOpen(catalogFile, entries(outputs, classLoader));
    }

    /**
     * Inspects the selected classes without initializing them and writes one UTF-8 JSON Lines file per role.
     * Every role gets a file, even when it has no entries. Entries are ordered by binary class name.
     * @param outputs compiled class directories or JARs to include in the catalog
     * @param classLoader the loader that can resolve those classes and their dependencies
     * @param catalogDirectory a dedicated output directory containing only role catalogs, if it already exists
     * @return immutable paths to the generated catalogs keyed by role
     * @throws InternalMappedException if an input is missing, a class cannot be inspected,
     * a type declares conflicting ontology roles, or the catalogs cannot be written
     */
    public Map<OntologyRole, Path> scanByRole(
        List<Path> outputs,
        ClassLoader classLoader,
        Path catalogDirectory) {
        return AutodocCatalog.writeByRole(catalogDirectory, entries(outputs, classLoader));
    }

    /**
     * Opens the role's bundled JSON Lines catalog under {@code META-INF/cae/autodoc/}.
     * The reader decodes one entry at a time without scanning application classes.
     * @param role the ontology role to read
     * @param classLoader the application class loader that can open the packaged resource
     * @return a fresh reader the caller must close when finished
     * @throws InternalMappedException if an argument or the resource is missing
     */
    public AutodocCatalog.Reader openBundledCatalog(OntologyRole role, ClassLoader classLoader) {
        return AutodocCatalog.openBundled(role, classLoader);
    }

    /**
     * Opens the role's bundled catalog using the current thread's context class loader.
     * @param role the ontology role to read
     * @return a fresh reader the caller must close when finished
     * @throws InternalMappedException if the role, context class loader, or resource is missing
     */
    public AutodocCatalog.Reader openBundledCatalog(OntologyRole role) {
        return openBundledCatalog(role, Thread.currentThread().getContextClassLoader());
    }

    private static Stream<Entry> entries(List<Path> outputs, ClassLoader classLoader) {
        var selectedOutputs = Optional.ofNullable(outputs)
                .orElseThrow(() -> new InternalMappedException("Autodoc requires a list of build outputs"));
        var loader = Optional.ofNullable(classLoader)
                .orElseThrow(() -> new InternalMappedException("Autodoc requires a class loader"));
        return discoverClassNames(selectedOutputs).stream()
                .flatMap(name -> inspect(name, loader).stream().map(documentation -> new Entry(name, documentation)));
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
        var component = JavaComponentInspector.describe(type, role);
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
}
