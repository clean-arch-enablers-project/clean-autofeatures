package com.cae.clean_autofeatures.autodoc;

import com.cae.clean_autofeatures.autodoc.Documentation.BusinessEntityDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.FieldDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.InboundDependencyDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.MethodDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.OutboundDependencyDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.ParameterDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.PortDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.UseCaseDocumentation;
import com.cae.clean_autofeatures.autodoc.annotations.AutodocNote;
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
import java.util.List;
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
    void catalogsTheSelectedTypesWithoutInitializingThem(@TempDir Path output) throws IOException {
        writeClassFiles(output, Workspace.class, RenameDocument.class, DocumentStore.class,
                WebhookRelay.class, CatalogPublisher.class, Helper.class);
        Files.writeString(output.resolve("README.txt"), "not a class");
        Files.createDirectories(output.resolve("META-INF"));
        Files.write(output.resolve("META-INF/Hidden.class"), new byte[0]);
        Files.write(output.resolve("module-info.class"), new byte[0]);
        Files.write(output.resolve("package-info.class"), new byte[0]);

        var catalog = AutodocEngine.SINGLETON.scan(List.of(output), LOADER);

        assertEquals(List.of(CatalogPublisher.class.getName(), DocumentStore.class.getName(), RenameDocument.class.getName(),
                WebhookRelay.class.getName(), Workspace.class.getName()), List.copyOf(catalog.keySet()));
        assertFalse(relayInitialized);
        assertFalse(catalog.containsKey(ExternalEntity.class.getName()));
        assertThrows(UnsupportedOperationException.class, catalog::clear);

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

        var inbound = assertInstanceOf(InboundDependencyDocumentation.class, catalog.get(WebhookRelay.class.getName()));
        assertEquals(OntologyRole.INBOUND_DEPENDENCY, inbound.role());
        assertEquals(WebhookRelay.class.getCanonicalName(), inbound.component().qualifiedName());
        var outbound = assertInstanceOf(OutboundDependencyDocumentation.class, catalog.get(CatalogPublisher.class.getName()));
        assertEquals(OntologyRole.OUTBOUND_DEPENDENCY, outbound.role());
        assertEquals(CatalogPublisher.class.getCanonicalName(), outbound.component().qualifiedName());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void documentsDeclaredSignaturesWithOrWithoutParameterNames(boolean preserveNames, @TempDir Path output) throws Exception {
        var source = Files.writeString(output.resolve("DocumentStore.java"), """
                package example;

                import com.cae.clean_ontology.Port;
                import java.io.IOException;
                import java.util.List;
                import java.util.function.Supplier;

                @Port(necessityType = Port.NecessityType.PERSISTENCE_LAYER)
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
            var catalog = AutodocEngine.SINGLETON.scan(List.of(output), loader);
            var component = catalog.get("example.DocumentStore").component();

            assertEquals("example.DocumentStore", component.qualifiedName());
            assertEquals(List.of(
                    new FieldDocumentation("INDEX", "java.util.List<java.lang.String>", "private static final", null),
                    new FieldDocumentation("size", "int", "private", null)), component.fields());
            assertEquals(List.of(
                    new MethodDocumentation("find", "java.util.List<java.lang.String>", "private static", List.of(
                            new ParameterDocumentation(preserveNames ? "ids" : "arg0",
                                    "java.util.List<java.lang.String>", preserveNames, null),
                            new ParameterDocumentation(preserveNames ? "tags" : "arg1",
                                    "java.lang.String[]", preserveNames, null)),
                            true, List.of("java.io.IOException"), null),
                    new MethodDocumentation("find", "java.util.List<java.lang.String>", "public", List.of(
                            new ParameterDocumentation(preserveNames ? "limit" : "arg0", "int", preserveNames, null)),
                            false, List.of(), null),
                    new MethodDocumentation("get", "java.lang.String", "public", List.of(), false, List.of(), null)),
                    component.methods());
            assertThrows(UnsupportedOperationException.class, component.fields()::clear);
            assertThrows(UnsupportedOperationException.class, component.methods()::clear);
            assertThrows(UnsupportedOperationException.class, component.methods().getFirst().parameters()::clear);
        }
    }

    @Test
    void catalogsDeveloperNotesOnTypesFieldsMethodsAndParameters(@TempDir Path output) throws IOException {
        writeClassFiles(output, RenameDocument.class);

        var catalog = AutodocEngine.SINGLETON.scan(List.of(output), LOADER);
        var component = catalog.get(RenameDocument.class.getName()).component();

        assertEquals("Renaming preserves the document identifier.", component.note());
        assertEquals("The title shown to workspace members.", component.fields().getFirst().note());
        var method = component.methods().getFirst();
        assertEquals("A rename changes the display title.", method.note());
        assertEquals("This title has already been validated.", method.parameters().getFirst().note());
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

        var catalog = AutodocEngine.SINGLETON.scan(List.of(output), LOADER);
        var component = catalog.get(Workspace.class.getName()).component();

        assertEquals(Workspace.class.getName(), component.qualifiedName());
        assertEquals(List.of(new FieldDocumentation("id", "java.lang.String", "private final", null)), component.fields());
    }

    @Test
    void reportsATypeThatDeclaresConflictingTopLevelRoles(@TempDir Path output) throws IOException {
        writeClassFiles(output, ConflictingType.class);

        var failure = assertThrows(InternalMappedException.class, () -> AutodocEngine.SINGLETON.scan(List.of(output), LOADER));

        assertEquals("Autodoc found conflicting ontology roles", failure.getBriefPublicMessage());
        assertEquals(ConflictingType.class.getName() + " declares [INBOUND_DEPENDENCY, OUTBOUND_DEPENDENCY]",
                failure.getDetails().orElseThrow());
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

        var catalog = AutodocEngine.SINGLETON.scan(List.of(output, jar), LOADER);

        assertEquals(List.of(DocumentStore.class.getName(), Workspace.class.getName()), List.copyOf(catalog.keySet()));
        assertEquals(catalog, AutodocEngine.SINGLETON.scan(List.of(jar, output), LOADER));
    }

    @Test
    void reportsMissingScanInputsAndUnreadableOutputs(@TempDir Path directory) {
        var engine = AutodocEngine.SINGLETON;

        assertTrue(engine.scan(List.of(), LOADER).isEmpty());
        assertThrows(InternalMappedException.class, () -> engine.scan(null, LOADER));
        assertThrows(InternalMappedException.class, () -> engine.scan(List.of(), null));
        assertThrows(InternalMappedException.class, () -> engine.scan(Collections.singletonList(null), LOADER));

        var missing = directory.resolve("missing.jar");
        var failure = assertThrows(InternalMappedException.class, () -> engine.scan(List.of(missing), LOADER));
        assertEquals(missing.toString(), failure.getDetails().orElseThrow());
        assertInstanceOf(IOException.class, failure.getCause());
    }

    @Test
    void reportsAnOutputClassThatTheLoaderCannotResolve(@TempDir Path output) throws IOException {
        var packageDirectory = Files.createDirectory(output.resolve("missing"));
        Files.write(packageDirectory.resolve("Document.class"), new byte[0]);

        var failure = assertThrows(InternalMappedException.class,
                () -> AutodocEngine.SINGLETON.scan(List.of(output), LOADER));

        assertEquals("missing.Document", failure.getDetails().orElseThrow());
        assertInstanceOf(ClassNotFoundException.class, failure.getCause());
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
        void execute(@AutodocNote("This title has already been validated.") String newTitle) {
            this.title = newTitle;
        }
    }

    @Port(necessityType = Port.NecessityType.PERSISTENCE_LAYER)
    private interface DocumentStore {}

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
