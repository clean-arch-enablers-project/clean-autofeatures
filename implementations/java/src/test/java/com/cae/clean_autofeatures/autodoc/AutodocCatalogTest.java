package com.cae.clean_autofeatures.autodoc;

import com.cae.clean_autofeatures.autodoc.Documentation.ComponentDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.InboundDependencyDocumentation;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AutodocCatalogTest {

    @Test
    void writesAndReplacesUtf8CatalogsWithoutApplicationClasses(@TempDir Path directory) throws IOException {
        var file = directory.resolve("autodoc.json");
        var typeName = "example.Documents";
        var component = new ComponentDocumentation(typeName, List.of(), List.of(), "Entrée du catalogue");
        var catalog = Map.of(typeName, new InboundDependencyDocumentation(component));

        AutodocCatalog.write(file, catalog);

        var json = Files.readString(file);
        assertTrue(json.contains("\"role\": \"INBOUND_DEPENDENCY\""));
        assertTrue(json.contains("Entrée du catalogue"));
        assertEquals(catalog, AutodocCatalog.read(file));

        assertThrows(InternalMappedException.class,
                () -> AutodocCatalog.write(file, Collections.singletonMap(typeName, null)));
        assertEquals(json, Files.readString(file));

        AutodocCatalog.write(file, Map.of());
        assertTrue(AutodocCatalog.read(file).isEmpty());
        assertEquals(List.of(file), filesIn(directory));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "[]",
            "{invalid}",
            "{\"example.Documents\": {\"component\": {}}}",
            "{\"example.Documents\": {\"role\": \"UNKNOWN\", \"component\": {}}}",
            "{\"example.Documents\": {\"role\": \"INBOUND_DEPENDENCY\"}}"
    })
    void reportsMalformedCatalogs(String contents, @TempDir Path directory) throws IOException {
        var file = Files.writeString(directory.resolve("autodoc.json"), contents);

        var failure = assertThrows(InternalMappedException.class, () -> AutodocCatalog.read(file));

        assertEquals("Autodoc could not read a catalog", failure.getBriefPublicMessage());
        assertEquals(file.toString(), failure.getDetails().orElseThrow());
    }

    @Test
    void reportsMissingInputsAndCleansUpFailedWrites(@TempDir Path directory) throws IOException {
        var target = Files.createDirectory(directory.resolve("catalog"));
        var input = Files.writeString(target.resolve("input.txt"), "existing data");
        assertThrows(InternalMappedException.class, () -> AutodocCatalog.read(null));
        assertThrows(InternalMappedException.class, () -> AutodocCatalog.read(directory.resolve("missing.json")));
        assertThrows(InternalMappedException.class, () -> AutodocCatalog.write(null, Map.of()));
        assertThrows(InternalMappedException.class, () -> AutodocCatalog.write(target, null));

        var failure = assertThrows(InternalMappedException.class, () -> AutodocCatalog.write(target, Map.of()));

        assertEquals("Autodoc could not write a catalog", failure.getBriefPublicMessage());
        assertEquals(target.toString(), failure.getDetails().orElseThrow());
        assertEquals("existing data", Files.readString(input));
        assertEquals(List.of(target), filesIn(directory));
    }

    private static List<Path> filesIn(Path directory) throws IOException {
        try (var files = Files.list(directory)) {
            return files.toList();
        }
    }
}
