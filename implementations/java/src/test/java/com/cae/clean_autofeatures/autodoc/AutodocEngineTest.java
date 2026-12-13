package com.cae.clean_autofeatures.autodoc;

import com.cae.clean_autofeatures.autocache.AutocacheEvictionTypes;
import com.cae.clean_autofeatures.autocache.annotations.Autocache;
import com.cae.clean_autofeatures.autocache.annotations.AutocacheKey;
import com.cae.clean_autofeatures.autodoc.Documentation.BusinessEntityDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.CacheDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.ComponentDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.FieldDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.InboundDependencyDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.MethodDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.ModelDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.OutboundDependencyDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.ParameterDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.PortDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.UseCaseDocumentation;
import com.cae.clean_autofeatures.autodoc.annotations.AutodocNote;
import com.cae.clean_autofeatures.autoverify.annotations.NotBlank;
import com.cae.clean_autofeatures.autoverify.annotations.NotEmpty;
import com.cae.clean_autofeatures.autoverify.annotations.NotNull;
import com.cae.clean_autofeatures.autoverify.annotations.Valid;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;
import com.cae.clean_ontology.BusinessEntity;
import com.cae.clean_ontology.InboundDependency;
import com.cae.clean_ontology.OntologyRole;
import com.cae.clean_ontology.OutboundDependency;
import com.cae.clean_ontology.Port;
import com.cae.clean_ontology.UseCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import javax.tools.ToolProvider;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AutodocEngineTest {

    private static final ClassLoader LOADER = AutodocEngineTest.class.getClassLoader();
    private static boolean relayInitialized;

    @Test
    void generatesOneOrderedCatalogPerRoleAndClearsAbsentRolesOnRescan(@TempDir Path directory) throws IOException {
        var output = directory.resolve("classes");
        writeClassFiles(output, Workspace.class, ExternalEntity.class, RenameDocument.class, DocumentStore.class,
                WebhookRelay.class, CatalogPublisher.class);
        var destination = directory.resolve("META-INF/cae/autodoc");
        var engine = AutodocEngine.SINGLETON;
        var catalogs = engine.scanByRole(List.of(output), LOADER, destination);
        assertEquals(Map.of(
                OntologyRole.BUSINESS_ENTITY, destination.resolve("business-entities.jsonl"),
                OntologyRole.USE_CASE, destination.resolve("use-cases.jsonl"),
                OntologyRole.PORT, destination.resolve("ports.jsonl"),
                OntologyRole.INBOUND_DEPENDENCY, destination.resolve("inbound-dependencies.jsonl"),
                OntologyRole.OUTBOUND_DEPENDENCY, destination.resolve("outbound-dependencies.jsonl")), catalogs);
        var expected = Map.of(
                OntologyRole.BUSINESS_ENTITY, List.of(ExternalEntity.class.getName(), Workspace.class.getName()),
                OntologyRole.USE_CASE, List.of(RenameDocument.class.getName()),
                OntologyRole.PORT, List.of(DocumentStore.class.getName()),
                OntologyRole.INBOUND_DEPENDENCY, List.of(WebhookRelay.class.getName()),
                OntologyRole.OUTBOUND_DEPENDENCY, List.of(CatalogPublisher.class.getName()));
        for (var catalog : catalogs.entrySet()) {
            try (var reader = AutodocCatalog.open(catalog.getValue())) {
                var entries = collectEntries(reader);
                assertEquals(expected.get(catalog.getKey()), List.copyOf(entries.keySet()));
                assertTrue(entries.values().stream().allMatch(entry -> entry.role() == catalog.getKey()));
            }
        }
        assertEquals(catalogs, engine.scanByRole(List.of(), LOADER, destination));
        for (var catalog : catalogs.values()) {
            assertEquals(0, Files.size(catalog));
        }
    }

    @Test
    void streamsGeneratedCatalogsFromAJarWithoutApplicationClasses(@TempDir Path directory) throws IOException {
        var output = directory.resolve("classes");
        writeClassFiles(output, RenameDocument.class);
        var engine = AutodocEngine.SINGLETON;
        AutodocGenerator.main(new String[]{output.toString()});
        var catalogs = output.resolve("META-INF/cae/autodoc");
        var jar = directory.resolve("catalogs.jar");
        try (var archive = new JarOutputStream(Files.newOutputStream(jar))) {
            for (var name : List.of("use-cases.jsonl", "ports.jsonl")) {
                archive.putNextEntry(new JarEntry("META-INF/cae/autodoc/" + name));
                Files.copy(catalogs.resolve(name), archive);
                archive.closeEntry();
            }
        }

        try (var loader = new URLClassLoader(new URL[]{jar.toUri().toURL()}, null)) {
            assertThrows(ClassNotFoundException.class, () -> loader.loadClass(RenameDocument.class.getName()));
            try (var reader = engine.openBundledCatalog(OntologyRole.USE_CASE, loader)) {
                var entry = reader.next().orElseThrow();
                assertEquals(RenameDocument.class.getName(), entry.binaryClassName());
                assertEquals("documents.rename", assertInstanceOf(UseCaseDocumentation.class, entry.documentation()).requirement());
                assertTrue(reader.next().isEmpty());
            }
            var thread = Thread.currentThread();
            var previousLoader = thread.getContextClassLoader();
            thread.setContextClassLoader(loader);
            try (var reader = engine.openBundledCatalog(OntologyRole.USE_CASE)) {
                assertEquals(RenameDocument.class.getName(), reader.next().orElseThrow().binaryClassName());
            } finally {
                thread.setContextClassLoader(previousLoader);
            }
            try (var reader = engine.openBundledCatalog(OntologyRole.PORT, loader)) {
                assertTrue(reader.next().isEmpty());
            }
            var missing = assertThrows(InternalMappedException.class,
                    () -> engine.openBundledCatalog(OntologyRole.BUSINESS_ENTITY, loader));
            assertEquals("META-INF/cae/autodoc/business-entities.jsonl", missing.getDetails().orElseThrow());
            assertThrows(InternalMappedException.class, () -> engine.openBundledCatalog(null, loader));
            assertThrows(InternalMappedException.class, () -> engine.openBundledCatalog(OntologyRole.USE_CASE, null));
        }
    }

    @Test
    void generatorRequiresACompiledClassesDirectoryArgument() {
        assertThrows(IllegalArgumentException.class, () -> AutodocGenerator.main(new String[0]));
    }

    @Test
    void preservesRoleCatalogsOnScanFailureAndRejectsUnrelatedDestinationFiles(@TempDir Path directory) throws IOException {
        var output = directory.resolve("classes");
        var destination = directory.resolve("catalogs");
        var engine = AutodocEngine.SINGLETON;
        writeClassFiles(output, CatalogPublisher.class, Workspace.class);
        var catalogs = engine.scanByRole(List.of(output), LOADER, destination);
        var entities = catalogs.get(OntologyRole.BUSINESS_ENTITY);
        var original = Files.readString(entities);
        writeClassFiles(output, ConflictingType.class);
        assertThrows(InternalMappedException.class, () -> engine.scanByRole(List.of(output), LOADER, destination));
        assertEquals(original, Files.readString(entities));

        var unrelated = Files.writeString(destination.resolve("README.txt"), "existing data");
        assertThrows(InternalMappedException.class, () -> engine.scanByRole(List.of(), LOADER, destination));
        assertThrows(InternalMappedException.class, () -> engine.scanByRole(List.of(), LOADER, unrelated));
        assertThrows(InternalMappedException.class, () -> engine.scanByRole(List.of(), LOADER, null));
        assertEquals("existing data", Files.readString(unrelated));
        assertEquals(original, Files.readString(entities));
        var obstructed = Files.createDirectory(directory.resolve("obstructed"));
        var rolePath = Files.createDirectory(obstructed.resolve("ports.jsonl"));
        assertThrows(InternalMappedException.class, () -> engine.scanByRole(List.of(), LOADER, obstructed));
        assertTrue(Files.isDirectory(rolePath));
        try (var files = Files.list(directory)) {
            assertEquals(List.of(destination, output, obstructed), files.sorted().toList());
        }
    }

    @Test
    void restoresPreviousRoleCatalogsWhenTheStagedDirectoryCannotBePublished(@TempDir Path directory) throws IOException {
        var destination = Files.createDirectory(directory.resolve("catalogs"));
        var existing = Files.writeString(destination.resolve("ports.jsonl"), "previous catalog");
        var backup = directory.resolve("previous");

        assertThrows(IOException.class,
                () -> AutodocCatalog.publishRoleFiles(directory.resolve("missing"), destination, backup));

        assertEquals("previous catalog", Files.readString(existing));
        assertFalse(Files.exists(backup));
    }

    @Test
    void catalogsTheSelectedTypesWithoutInitializingThem(@TempDir Path output) throws IOException {
        writeClassFiles(output, Workspace.class, RenameDocument.class, DocumentStore.class,
                WebhookRelay.class, CatalogPublisher.class, Helper.class);
        Files.writeString(output.resolve("README.txt"), "not a class");
        Files.createDirectories(output.resolve("META-INF"));
        Files.write(output.resolve("META-INF/Hidden.class"), new byte[0]);
        Files.write(output.resolve("module-info.class"), new byte[0]);
        Files.write(output.resolve("package-info.class"), new byte[0]);

        var catalogFile = output.resolve("autodoc.jsonl");
        Map<String, Documentation> catalog;
        try (var reader = AutodocEngine.SINGLETON.scan(List.of(output), LOADER, catalogFile)) {
            assertTrue(Files.isRegularFile(catalogFile));
            catalog = collectEntries(reader);
            assertTrue(reader.next().isEmpty());
        }
        var restored = AutodocCatalog.read(catalogFile);
        assertEquals(catalog, restored);
        assertEquals(List.copyOf(catalog.keySet()), List.copyOf(restored.keySet()));
        assertThrows(UnsupportedOperationException.class, restored::clear);

        assertEquals(List.of(CatalogPublisher.class.getName(), DocumentStore.class.getName(), RenameDocument.class.getName(),
                WebhookRelay.class.getName(), Workspace.class.getName()), List.copyOf(catalog.keySet()));
        assertFalse(relayInitialized);
        assertFalse(catalog.containsKey(ExternalEntity.class.getName()));

        var workspace = assertInstanceOf(BusinessEntityDocumentation.class, catalog.get(Workspace.class.getName()));
        assertEquals(OntologyRole.BUSINESS_ENTITY, workspace.role());
        assertEquals(Workspace.class.getCanonicalName(), workspace.component().qualifiedName());
        assertNull(workspace.component().note());
        assertEquals(List.of(BusinessEntity.Role.OWNER, BusinessEntity.Role.RESOURCE), workspace.businessRoles());
        assertEquals(List.of("Workspace"), workspace.canonicalNames());
        assertThrows(UnsupportedOperationException.class, workspace.businessRoles()::clear);

        var rename = assertInstanceOf(UseCaseDocumentation.class, catalog.get(RenameDocument.class.getName()));
        assertEquals(OntologyRole.USE_CASE, rename.role());
        assertEquals(RenameDocument.class.getCanonicalName(), rename.component().qualifiedName());
        assertEquals(UseCase.Boundary.EDGE, rename.boundary());
        assertEquals(UseCase.Authorization.RBAC, rename.authorization());
        assertEquals("documents.rename", rename.requirement());
        assertEquals(UseCase.OperationType.MANIPULATION, rename.operationType());
        assertEquals(List.of(Workspace.class.getName()), rename.affectedOwnerTypes());
        assertThrows(UnsupportedOperationException.class, rename.affectedOwnerTypes()::clear);

        var store = assertInstanceOf(PortDocumentation.class, catalog.get(DocumentStore.class.getName()));
        assertEquals(OntologyRole.PORT, store.role());
        assertEquals(DocumentStore.class.getCanonicalName(), store.component().qualifiedName());
        assertEquals(Port.NecessityType.PERSISTENCE_LAYER, store.necessityType());
        assertEquals(List.of("find"), store.component().methods().stream().map(MethodDocumentation::name).toList());
        assertEquals(Boolean.TRUE, store.component().methods().getFirst().parameters().getFirst().cacheKey());

        var inbound = assertInstanceOf(InboundDependencyDocumentation.class, catalog.get(WebhookRelay.class.getName()));
        assertEquals(OntologyRole.INBOUND_DEPENDENCY, inbound.role());
        assertEquals(WebhookRelay.class.getCanonicalName(), inbound.component().qualifiedName());
        var outbound = assertInstanceOf(OutboundDependencyDocumentation.class, catalog.get(CatalogPublisher.class.getName()));
        assertEquals(OntologyRole.OUTBOUND_DEPENDENCY, outbound.role());
        assertEquals(new ComponentDocumentation(CatalogPublisher.class.getCanonicalName(), List.of(), List.of(), null),
                outbound.component());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void documentsDeclaredSignaturesWithOrWithoutParameterNames(boolean preserveNames, @TempDir Path output) throws Exception {
        var source = Files.writeString(output.resolve("DocumentStore.java"), """
                package example;

                import com.cae.clean_ontology.InboundDependency;
                import java.io.IOException;
                import java.util.List;
                import java.util.function.Supplier;

                @InboundDependency
                public class DocumentStore implements Supplier<String> {
                    private static final List<String> INDEX = List.of();
                    private int size;

                    public String get() {
                        return INDEX.getFirst();
                    }

                    public List<String> find(int limit) {
                        return INDEX;
                    }

                    private static List<String> find(List<String> ids, String... tags) throws IOException {
                        return ids;
                    }
                }
                """);
        var ontologyPath = Path.of(Port.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        var arguments = new ArrayList<>(List.of("-classpath", ontologyPath.toString(), "-d", output.toString()));
        if (preserveNames) {
            arguments.add("-parameters");
        }
        arguments.add(source.toString());
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, arguments.toArray(String[]::new)));

        try (var loader = new URLClassLoader(new URL[]{output.toUri().toURL()}, LOADER)) {
            var catalog = scanCatalog(List.of(output), loader, output.resolve("autodoc.jsonl"));
            var component = catalog.get("example.DocumentStore").component();

            assertEquals("example.DocumentStore", component.qualifiedName());
            assertEquals(List.of(
                    new FieldDocumentation("INDEX", "java.util.List<java.lang.String>", List.of("private", "static", "final"), null),
                    new FieldDocumentation("size", "int", List.of("private"), null)), component.fields());
            assertEquals(List.of(
                    new MethodDocumentation("find", "java.util.List<java.lang.String>", List.of("private", "static"), List.of(
                            new ParameterDocumentation(preserveNames ? "ids" : "arg0",
                                    "java.util.List<java.lang.String>", preserveNames, null),
                            new ParameterDocumentation(preserveNames ? "tags" : "arg1",
                                    "java.lang.String[]", preserveNames, null)),
                            true, List.of("java.io.IOException"), null),
                    new MethodDocumentation("find", "java.util.List<java.lang.String>", List.of("public"), List.of(
                            new ParameterDocumentation(preserveNames ? "limit" : "arg0", "int", preserveNames, null)),
                            false, List.of(), null),
                    new MethodDocumentation("get", "java.lang.String", List.of("public"), List.of(), false, List.of(), null)),
                    component.methods());
            assertThrows(UnsupportedOperationException.class, component.fields()::clear);
            assertThrows(UnsupportedOperationException.class, component.methods()::clear);
            assertThrows(UnsupportedOperationException.class, component.fields().getFirst().modifiers()::clear);
            assertThrows(UnsupportedOperationException.class, component.methods().getFirst().modifiers()::clear);
            assertThrows(UnsupportedOperationException.class, component.methods().getFirst().parameters()::clear);
        }
    }

    @Test
    void catalogsDeveloperNotesOnTypesFieldsMethodsAndParameters(@TempDir Path output) throws IOException {
        writeClassFiles(output, RenameDocument.class);

        var catalog = scanCatalog(List.of(output), LOADER, output.resolve("autodoc.jsonl"));
        var component = catalog.get(RenameDocument.class.getName()).component();

        assertEquals("Renaming preserves the document identifier.", component.note());
        assertEquals("The title shown to workspace members.", component.fields().getFirst().note());
        var method = component.methods().getFirst();
        assertEquals("A rename changes the display title.", method.note());
        assertEquals("This title has already been validated.", method.parameters().getFirst().note());
    }

    @Test
    void catalogsInputAndOutputModelsAndCacheDeclarations(@TempDir Path output) throws IOException {
        writeClassFiles(output, LoadDocument.class);

        var catalogFile = output.resolve("autodoc.jsonl");
        var catalog = scanCatalog(List.of(output), LOADER, catalogFile);
        assertEquals(catalog, AutodocCatalog.read(catalogFile));
        var component = catalog.get(LoadDocument.class.getName()).component();
        var methods = component.methods();
        assertEquals(List.of("batch", "execute", "inspect", "load"),
                methods.stream().map(MethodDocumentation::name).toList());
        var load = methods.get(3);
        var input = load.parameters().getFirst();

        assertEquals(new CacheDocumentation(5, TimeUnit.MINUTES, 5, TimeUnit.MINUTES, 50,
                AutocacheEvictionTypes.LRU, 250, TimeUnit.MILLISECONDS), component.cache());
        assertEquals(new CacheDocumentation(30, TimeUnit.SECONDS, 12, TimeUnit.SECONDS, 100,
                AutocacheEvictionTypes.LFU, 2, TimeUnit.SECONDS), load.cache());
        assertEquals(List.of(
                new ModelDocumentation(LoadRequest.class.getName(), List.of(
                        new FieldDocumentation("documentId", "java.lang.String", List.of("private"), null,
                                List.of(NotBlank.class.getName())),
                        new FieldDocumentation("filter", LoadFilter.class.getName(), List.of("private"), null,
                                List.of(Valid.class.getName())),
                        new FieldDocumentation("next", LoadRequest.class.getName(), List.of("private"), null,
                                List.of(Valid.class.getName())),
                        new FieldDocumentation("tenantId", "java.lang.String", List.of("private"), null,
                                List.of(NotNull.class.getName())))),
                new ModelDocumentation(LoadFilter.class.getName(), List.of(
                        new FieldDocumentation("tags", "java.util.List<java.lang.String>", List.of("private", "final"), null,
                                List.of(NotEmpty.class.getName()))))),
                input.models());
        assertNull(input.cacheKey());
        assertEquals(List.of(new ModelDocumentation(LoadResult.class.getName(), List.of(
                new FieldDocumentation("title", "java.lang.String", List.of("private", "final"), null)))),
                load.returnModels());

        var execute = methods.get(1);
        assertEquals(Boolean.TRUE, execute.parameters().getFirst().cacheKey());
        var inspect = methods.get(2);
        assertTrue(inspect.parameters().getFirst().models().isEmpty());
        assertNull(inspect.parameters().getFirst().cacheKey());
        assertEquals(List.of(new ModelDocumentation(AlternateKey.class.getName(), List.of(
                new FieldDocumentation("value", "java.lang.String", List.of("private", "final"), null)))),
                inspect.parameters().get(1).models());
        assertNull(inspect.parameters().get(1).cacheKey());
        assertTrue(methods.getFirst().parameters().getFirst().models().isEmpty());

        assertThrows(UnsupportedOperationException.class, load.returnModels()::clear);
        assertThrows(UnsupportedOperationException.class, load.parameters().getFirst().models()::clear);
        assertThrows(UnsupportedOperationException.class, load.parameters().getFirst().models().getFirst().fields()::clear);
        assertThrows(UnsupportedOperationException.class,
                load.parameters().getFirst().models().getFirst().fields().getFirst().constraints()::clear);
    }

    @Test
    void skipsCapturedFieldsAndUsesTheBinaryNameForLocalTypes(@TempDir Path output) throws IOException {
        var ownerId = output.getFileName().toString();

        @BusinessEntity
        class Workspace {
            private final String id = "workspace-1";

            String ownerId() {
                return ownerId;
            }
        }

        writeClassFiles(output, Workspace.class);

        var catalog = scanCatalog(List.of(output), LOADER, output.resolve("autodoc.jsonl"));
        var component = catalog.get(Workspace.class.getName()).component();

        assertEquals(Workspace.class.getName(), component.qualifiedName());
        assertEquals(List.of(new FieldDocumentation("id", "java.lang.String", List.of("private", "final"), null)), component.fields());
        assertEquals(List.of(), component.methods().getFirst().modifiers());
    }

    @Test
    void preservesThePreviousCatalogWhenATypeDeclaresConflictingRoles(@TempDir Path output) throws IOException {
        writeClassFiles(output, CatalogPublisher.class, ConflictingType.class);
        var catalogFile = Files.writeString(output.resolve("autodoc.jsonl"), "previous catalog");

        var failure = assertThrows(InternalMappedException.class,
                () -> AutodocEngine.SINGLETON.scan(List.of(output), LOADER, catalogFile));

        assertEquals("Autodoc found conflicting ontology roles", failure.getBriefPublicMessage());
        assertEquals(ConflictingType.class.getName() + " declares [INBOUND_DEPENDENCY, OUTBOUND_DEPENDENCY]",
                failure.getDetails().orElseThrow());
        assertEquals("previous catalog", Files.readString(catalogFile));
        try (var files = Files.list(output)) {
            assertFalse(files.anyMatch(file -> file.getFileName().toString().startsWith(".autodoc-")));
        }
    }

    @Test
    void readsDirectoriesAndJarsInOneScan(@TempDir Path directory) throws IOException {
        var output = Files.createDirectory(directory.resolve("classes"));
        writeClassFiles(output, Workspace.class);
        var jar = directory.resolve("application.jar");
        try (var archive = new JarOutputStream(Files.newOutputStream(jar))) {
            for (var type : List.of(Workspace.class, DocumentStore.class)) {
                archive.putNextEntry(new JarEntry(classFileName(type)));
                archive.write(classBytes(type));
                archive.closeEntry();
            }
        }

        var catalogFile = directory.resolve("autodoc.jsonl");
        var catalog = scanCatalog(List.of(output, jar), LOADER, catalogFile);

        assertEquals(List.of(DocumentStore.class.getName(), Workspace.class.getName()), List.copyOf(catalog.keySet()));
        assertEquals(catalog, scanCatalog(List.of(jar, output), LOADER, catalogFile));
    }

    @Test
    void reportsMissingScanInputsAndUnreadableOutputs(@TempDir Path directory) {
        var engine = AutodocEngine.SINGLETON;
        var catalogFile = directory.resolve("autodoc.jsonl");

        try (var reader = engine.scan(List.of(), LOADER, catalogFile)) {
            assertTrue(reader.next().isEmpty());
        }
        assertThrows(InternalMappedException.class, () -> engine.scan(null, LOADER, catalogFile));
        assertThrows(InternalMappedException.class, () -> engine.scan(List.of(), null, catalogFile));
        assertThrows(InternalMappedException.class, () -> engine.scan(List.of(), LOADER, null));
        assertThrows(InternalMappedException.class, () -> engine.scan(Collections.singletonList(null), LOADER, catalogFile));

        var missing = directory.resolve("missing.jar");
        var failure = assertThrows(InternalMappedException.class, () -> engine.scan(List.of(missing), LOADER, catalogFile));
        assertEquals(missing.toString(), failure.getDetails().orElseThrow());
        assertInstanceOf(IOException.class, failure.getCause());
    }

    @Test
    void reportsAnOutputClassThatTheLoaderCannotResolve(@TempDir Path output) throws IOException {
        var packageDirectory = Files.createDirectory(output.resolve("missing"));
        Files.write(packageDirectory.resolve("Document.class"), new byte[0]);

        var failure = assertThrows(InternalMappedException.class,
                () -> AutodocEngine.SINGLETON.scan(List.of(output), LOADER, output.resolve("autodoc.jsonl")));

        assertEquals("missing.Document", failure.getDetails().orElseThrow());
        assertInstanceOf(ClassNotFoundException.class, failure.getCause());
    }

    @Test
    void reportsFailedPublicationAndClosesTheStagedReader(@TempDir Path directory) throws IOException {
        var target = Files.createDirectory(directory.resolve("catalog.jsonl"));
        var sentinel = Files.writeString(target.resolve("sentinel.txt"), "existing data");

        var failure = assertThrows(InternalMappedException.class,
                () -> AutodocEngine.SINGLETON.scan(List.of(), LOADER, target));

        assertEquals("Autodoc could not write a catalog", failure.getBriefPublicMessage());
        assertEquals("existing data", Files.readString(sentinel));
        try (var files = Files.list(directory)) {
            assertEquals(List.of(target), files.toList());
        }
    }

    private static Map<String, Documentation> scanCatalog(
        List<Path> outputs,
        ClassLoader loader,
        Path catalogFile) {
        try (var reader = AutodocEngine.SINGLETON.scan(outputs, loader, catalogFile)) {
            return collectEntries(reader);
        }
    }

    private static Map<String, Documentation> collectEntries(AutodocCatalog.Reader reader) {
        var entries = new LinkedHashMap<String, Documentation>();
        for (var next = reader.next(); next.isPresent(); next = reader.next()) {
            var entry = next.orElseThrow();
            entries.put(entry.binaryClassName(), entry.documentation());
        }
        return entries;
    }

    private static void writeClassFiles(Path output, Class<?>... types) throws IOException {
        for (var type : types) {
            var target = output.resolve(classFileName(type));
            Files.createDirectories(target.getParent());
            Files.write(target, classBytes(type));
        }
    }

    private static byte[] classBytes(Class<?> type) throws IOException {
        try (var source = type.getResourceAsStream("/" + classFileName(type))) {
            assertNotNull(source);
            return source.readAllBytes();
        }
    }

    private static String classFileName(Class<?> type) {
        return type.getName().replace('.', '/') + ".class";
    }

    @BusinessEntity(canonicalNames = "Workspace", roles = BusinessEntity.Role.OWNER)
    private record Workspace(String id) {}

    @UseCase(boundary = UseCase.Boundary.EDGE, authorization = UseCase.Authorization.RBAC,
            requirement = "documents.rename", operationType = UseCase.OperationType.MANIPULATION,
            affectedOwnerTypes = Workspace.class)
    @AutodocNote("Renaming preserves the document identifier.")
    private static class RenameDocument {
        @AutodocNote("The title shown to workspace members.")
        private String title;

        @AutodocNote("A rename changes the display title.")
        public void execute(@AutodocNote("This title has already been validated.") String newTitle) {
            this.title = newTitle;
        }
    }

    @Port(necessityType = Port.NecessityType.PERSISTENCE_LAYER)
    private interface DocumentStore {
        String find(@AutocacheKey String documentId);

        private String normalize(String documentId) {
            return documentId.strip();
        }
    }

    @UseCase(boundary = UseCase.Boundary.EDGE, authorization = UseCase.Authorization.RBAC,
            requirement = "documents.load", operationType = UseCase.OperationType.READ,
            affectedOwnerTypes = Workspace.class)
    @Autocache(ttl = 5, ttlTimeUnit = TimeUnit.MINUTES, evictionType = AutocacheEvictionTypes.LRU)
    private static class LoadDocument extends LoadOperation {

        public <T> void batch(List<T>[] requests) {}

        public void inspect(java.sql.Date date, AlternateKey[] keys) {}

        @Autocache(ttl = 30, ttlTimeUnit = TimeUnit.SECONDS, size = 100, evictionType = AutocacheEvictionTypes.LFU,
                ttlBasedCleanupFrequency = 12, ttlBasedCleanupFrequencyTimeUnit = TimeUnit.SECONDS,
                evictionBasedCleanupFrequency = 2, evictionBasedCleanupFrequencyTimeUnit = TimeUnit.SECONDS)
        public List<? extends LoadResult> load(LoadRequest request) {
            return List.of();
        }

        private void validate(LoadRequest request) {}
    }

    private static class LoadOperation {

        public LoadResult execute(@AutocacheKey String documentId) {
            return new LoadResult(documentId);
        }
    }

    private static class LoadRequest extends TenantRequest {
        private static final int MAX_TITLE_LENGTH = 30;

        @AutocacheKey
        @NotBlank
        private String documentId;

        @Valid
        private LoadFilter filter;

        @Valid
        private LoadRequest next;
    }

    private static class TenantRequest {
        @NotNull
        private String tenantId;
    }

    private record LoadFilter(@NotEmpty List<String> tags) {}

    private record LoadResult(String title) {}

    private record AlternateKey(String value) {}

    @InboundDependency
    private static class WebhookRelay {
        static {
            AutodocEngineTest.relayInitialized = true;
        }
    }

    @OutboundDependency
    private static class CatalogPublisher {}

    @InboundDependency
    @OutboundDependency
    private static class ConflictingType {}

    @BusinessEntity
    private record ExternalEntity(String id) {}

    @AutodocNote("Helps with formatting.")
    private static class Helper {}
}
