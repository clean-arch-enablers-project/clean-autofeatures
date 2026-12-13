package com.cae.clean_autofeatures.autodoc;

import com.cae.clean_autofeatures.autodoc.Documentation.ComponentDocumentation;
import com.cae.clean_autofeatures.autodoc.Documentation.InboundDependencyDocumentation;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AutodocCatalogTest {

    @Test
    void writesAndReplacesUtf8CatalogsWithoutApplicationClasses(@TempDir Path directory) throws IOException {
        var file = directory.resolve("autodoc.jsonl");
        var typeName = "example.Workspace$Documents";
        var component = new ComponentDocumentation(
                "example.Workspace.Documents", List.of(), List.of(), "Entrée du catalogue\nSecond line");
        var otherComponent = new ComponentDocumentation("example.Controller", List.of(), List.of(), null);
        var catalog = Map.of(typeName, new InboundDependencyDocumentation(component),
                "example.Controller", new InboundDependencyDocumentation(otherComponent));

        AutodocCatalog.write(file, catalog);

        var json = Files.readString(file);
        var lines = Files.readAllLines(file);
        assertEquals(2, lines.size());
        assertTrue(json.endsWith("\n"));
        var entry = JsonParser.parseString(lines.getLast()).getAsJsonObject();
        assertEquals(typeName, entry.get("binaryClassName").getAsString());
        assertEquals("INBOUND_DEPENDENCY", entry.get("role").getAsString());
        assertEquals(component.note(), entry.getAsJsonObject("component").get("note").getAsString());
        assertEquals(catalog, AutodocCatalog.read(file));

        var invalid = new HashMap<>(catalog);
        invalid.put(typeName, null);
        assertThrows(InternalMappedException.class, () -> AutodocCatalog.write(file, invalid));
        assertEquals(json, Files.readString(file));

        AutodocCatalog.write(file, Map.of());
        assertEquals(0, Files.size(file));
        assertTrue(AutodocCatalog.read(file).isEmpty());
        assertEquals(List.of(file), filesIn(directory));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "\n",
            "[]",
            "{invalid}",
            "{\"role\":\"INBOUND_DEPENDENCY\",\"component\":{}}",
            "{\"binaryClassName\":\"example.Documents\",\"component\":{}}",
            "{\"binaryClassName\":\"example.Documents\",\"role\":\"UNKNOWN\",\"component\":{}}",
            "{\"binaryClassName\":\"example.Documents\",\"role\":\"INBOUND_DEPENDENCY\"}"
    })
    void reportsMalformedCatalogs(String contents, @TempDir Path directory) throws IOException {
        var file = Files.writeString(directory.resolve("autodoc.jsonl"), contents);

        var failure = assertThrows(InternalMappedException.class, () -> AutodocCatalog.read(file));

        assertEquals("Autodoc could not read a catalog", failure.getBriefPublicMessage());
        assertEquals(file.toString(), failure.getDetails().orElseThrow());
    }

    @Test
    void rejectsDuplicateEntriesAndIdentifiesTheirLine(@TempDir Path directory) throws IOException {
        var name = "example.Documents";
        var component = new ComponentDocumentation(name, List.of(), List.of(), null);
        var file = directory.resolve("duplicate.jsonl");
        AutodocCatalog.write(file, Map.of(name, new InboundDependencyDocumentation(component)));
        var line = Files.readString(file);
        Files.writeString(file, line + line);

        var failure = assertThrows(InternalMappedException.class, () -> AutodocCatalog.read(file));

        assertEquals("Invalid Autodoc catalog line 2", failure.getCause().getMessage());
    }

    @Test
    void readsOnlyTheRequestedLineAndCanCloseEarly(@TempDir Path directory) throws IOException {
        var file = directory.resolve("autodoc.jsonl");
        var name = "example.Documents";
        var component = new ComponentDocumentation(name, List.of(), List.of(), null);
        var entry = new InboundDependencyDocumentation(component);
        AutodocCatalog.write(file, Map.of(name, entry));
        Files.writeString(file, Files.readString(file) + "invalid\n");

        try (var reader = AutodocCatalog.open(file)) {
            assertEquals(new AutodocCatalog.Entry(name, entry), reader.next().orElseThrow());
            var failure = assertThrows(InternalMappedException.class, reader::next);
            assertEquals("Invalid Autodoc catalog line 2", failure.getCause().getMessage());
        }

        var reader = AutodocCatalog.open(file);
        reader.close();
        assertTrue(reader.next().isEmpty());
        AutodocCatalog.write(file, Map.of());
        assertThrows(InternalMappedException.class, () -> AutodocCatalog.open(directory.resolve("missing.jsonl")));
    }

    @Test
    void closesTheInputStreamWhenTheReaderCloses() {
        var source = new ByteArrayInputStream(new byte[0]) {
            private boolean closed;

            @Override
            public void close() {
                this.closed = true;
            }
        };
        try (var reader = AutodocCatalog.openStream(source)) {
            assertTrue(reader.next().isEmpty());
            assertTrue(source.closed);
        }
        assertThrows(InternalMappedException.class, () -> AutodocCatalog.openStream(null));
    }

    @Test
    void mapsInputStreamCloseFailures() {
        var source = new ByteArrayInputStream(new byte[0]) {
            @Override
            public void close() throws IOException {
                throw new IOException("close failed");
            }
        };
        var reader = AutodocCatalog.openStream(source);
        var failure = assertThrows(InternalMappedException.class, reader::close);
        assertEquals("Autodoc could not close a catalog", failure.getBriefPublicMessage());
        assertEquals("input stream", failure.getDetails().orElseThrow());
    }

    @Test
    void mapsFailuresFromTheUnderlyingLineStream(@TempDir Path directory) {
        var path = directory.resolve("autodoc.jsonl");
        var unavailable = Stream.<String>generate(() -> {
            throw new UncheckedIOException(new IOException("read failed"));
        }).onClose(() -> {
            throw new UncheckedIOException(new IOException("close failed"));
        });
        var reader = new AutodocCatalog.Reader(path.toString(), unavailable);

        var readFailure = assertThrows(InternalMappedException.class, reader::next);
        assertEquals("Autodoc could not read a catalog", readFailure.getBriefPublicMessage());
        var closeFailure = assertThrows(InternalMappedException.class, reader::close);
        assertEquals("Autodoc could not close a catalog", closeFailure.getBriefPublicMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"\n", "\r\n"})
    void readsCatalogsFromThePreviousWriter(String lineEnding, @TempDir Path directory) throws IOException {
        var original = """
                {
                  "example.Documents": {
                    "role": "INBOUND_DEPENDENCY",
                    "component": {
                      "qualifiedName": "example.Documents",
                      "fields": [],
                      "methods": []
                    }
                  }
                }
                """;
        var file = Files.writeString(directory.resolve("autodoc.json"), original.replace("\n", lineEnding));
        var component = new ComponentDocumentation("example.Documents", List.of(), List.of(), null);
        assertEquals(Map.of("example.Documents", new InboundDependencyDocumentation(component)), AutodocCatalog.read(file));

        Files.writeString(file, "{}" + lineEnding);
        assertTrue(AutodocCatalog.read(file).isEmpty());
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
