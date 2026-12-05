package com.cae.clean_autofeatures.autometrics;

import com.cae.clean_autofeatures.autolog.AutologConfiguration;
import com.cae.clean_autofeatures.autolog.AutologEngine;
import com.cae.clean_autofeatures.autolog.LogWriter;
import com.cae.clean_autofeatures.autometrics.annotations.MetricField;
import com.cae.clean_autofeatures.autoverify.AutoverifyEngine;
import com.cae.clean_autofeatures.observability.Sensitive;
import com.cae.clean_execution_context.ExecutionContext;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.ToolProvider;
import java.lang.module.ModuleFinder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MetricFieldsTest {

    @Test
    void selectsInheritedFieldsAndKeepsShadowedSensitiveFieldsOutOfMetrics() {
        var input = new ChildInput();

        assertSame(this, input.owner());
        assertEquals(Map.of("source", "storefront"), MetricFields.extract(input));
    }

    @Test
    void handlesInputFieldsInAClosedPackage(@TempDir Path directory) throws Exception {
        var descriptor = Files.writeString(directory.resolve("module-info.java"), """
                module metric.inputs {
                    exports fixture;
                }
                """);
        var inputSource = Files.writeString(directory.resolve("MetricInput.java"), """
                package fixture;

                import com.cae.clean_autofeatures.autometrics.annotations.MetricField;
                import com.cae.clean_autofeatures.autoverify.annotations.NotBlank;
                import com.cae.clean_autofeatures.autoverify.annotations.NotNull;
                import com.cae.clean_autofeatures.observability.Sensitive;

                public class MetricInput {
                    @MetricField @NotBlank private final String channel = "";
                    @MetricField private final boolean available = false;
                    @MetricField private final Boolean boxed = false;
                    @MetricField private final String withoutGetter = "hidden";
                    @MetricField private final String incompatible = "hidden";
                    @MetricField private final String staticGetter = "hidden";
                    @MetricField private final String broken = "hidden";
                    @MetricField private final String nullable = "hidden";
                    @MetricField @Sensitive private final String secret = "secret";

                    public String getChannel() {
                        return "web";
                    }

                    public boolean isAvailable() {
                        return true;
                    }

                    public Boolean getBoxed() {
                        return true;
                    }

                    public int getIncompatible() {
                        return 0;
                    }

                    public static String getStaticGetter() {
                        return "hidden";
                    }

                    public String getBroken() {
                        throw new IllegalStateException("unavailable");
                    }

                    public String getNullable() {
                        return null;
                    }

                    public String getSecret() {
                        return this.secret;
                    }

                    public record Receipt(@MetricField int quantity) {}

                    public static class UnreadableInput {
                        @NotNull private final String reference = "hidden";
                    }
                }
                """);
        var classes = Files.createDirectory(directory.resolve("classes"));
        var annotationClasspath = Path.of(MetricField.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        var compiler = ToolProvider.getSystemJavaCompiler();
        assertEquals(0, compiler.run(null, null, null,
                "-d", classes.toString(),
                "--class-path", annotationClasspath.toString(),
                "--add-reads", "metric.inputs=ALL-UNNAMED",
                descriptor.toString(), inputSource.toString()));

        var boot = ModuleLayer.boot();
        var configuration = boot.configuration().resolve(ModuleFinder.of(classes), ModuleFinder.of(), Set.of("metric.inputs"));
        var controller = ModuleLayer.defineModulesWithOneLoader(
                configuration, List.of(boot), MetricField.class.getClassLoader());
        var module = controller.layer().findModule("metric.inputs").orElseThrow();
        controller.addReads(module, MetricField.class.getModule());

        var loader = module.getClassLoader();
        var inputType = loader.loadClass("fixture.MetricInput");
        assertFalse(inputType.getDeclaredField("channel").trySetAccessible());
        var input = inputType.getConstructor().newInstance();
        var receiptType = loader.loadClass("fixture.MetricInput$Receipt");
        var output = receiptType.getConstructor(int.class).newInstance(2);
        assertEquals(Map.of("channel", "web", "available", true, "boxed", true), MetricFields.extract(input));
        assertEquals(Map.of("quantity", 2), MetricFields.extract(output));

        var messages = new ArrayList<String>();
        var autolog = new AutologEngine(new AutologConfiguration()
                .setAsync(false)
                .setStructured(true)
                .setInnerFlowIOIncluded(true)
                .addLogWriter(new LogWriter() {
                    @Override
                    public void writeInfo(String message) {
                        messages.add(message);
                    }

                    @Override
                    public void writeWarning(String message) {
                        throw new AssertionError(message);
                    }

                    @Override
                    public void writeError(String message) {
                        throw new AssertionError(message);
                    }
                }));
        var context = ExecutionContext.of("request-42");
        context.startInnerFlowAsLocal("place-order", input).complete(output);
        autolog.run(context);

        assertEquals(1, messages.size());
        String log = messages.getFirst();
        assertTrue(log.contains("\"channel\":\"web\""));
        assertTrue(log.contains("\"available\":true"));
        assertTrue(log.contains("\"boxed\":true"));
        assertTrue(log.contains("\"nullable\":null"));
        assertTrue(log.contains("\"secret\":\"******\""));
        assertTrue(log.contains("\"output\":{\"quantity\":2}"));
        assertFalse(log.contains("\"secret\":\"secret\""));
        assertFalse(log.contains("\"withoutGetter\":"));
        assertFalse(log.contains("\"broken\":"));
        assertFalse(log.contains("\"incompatible\":"));
        assertFalse(log.contains("\"staticGetter\":"));

        var validContext = ExecutionContext.of("request-43");
        var validFlow = validContext.startInnerFlowAsLocal("place-order", input);
        AutoverifyEngine.SINGLETON.run(validContext);
        assertEquals(List.of("autoverify: passed"), validFlow.getAnnotations());

        var unreadable = loader.loadClass("fixture.MetricInput$UnreadableInput").getConstructor().newInstance();
        var invalidContext = ExecutionContext.of("request-44");
        var invalidFlow = invalidContext.startInnerFlowAsLocal("place-order", unreadable);
        var failure = assertThrows(InternalMappedException.class, () -> AutoverifyEngine.SINGLETON.run(invalidContext));
        assertTrue(failure.getDetails().orElseThrow().contains("'reference'"));
        assertEquals(List.of("autoverify: failed"), invalidFlow.getAnnotations());
    }

    private static class ParentInput {
        @MetricField
        private static final String CONSTANT = "constant";
        @MetricField
        private final String source = "storefront";
        @MetricField
        private final String reference = "parent reference";
    }

    private final class ChildInput extends ParentInput {
        @MetricField
        @Sensitive
        private final String reference = "private reference";

        MetricFieldsTest owner() {
            return MetricFieldsTest.this;
        }
    }
}
