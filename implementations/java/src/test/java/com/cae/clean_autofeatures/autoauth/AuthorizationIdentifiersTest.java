package com.cae.clean_autofeatures.autoauth;

import com.cae.clean_autofeatures.autoauth.annotations.ResourceOwnerId;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.ToolProvider;
import java.lang.module.ModuleFinder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AuthorizationIdentifiersTest {

    @Test
    void reportsAnOwnerFieldThatCannotBeRead(@TempDir Path directory) throws Exception {
        var descriptor = Files.writeString(directory.resolve("module-info.java"), """
                module autoauth.inputs {
                    exports fixture;
                }
                """);
        var source = Files.writeString(directory.resolve("ClosedInput.java"), """
                package fixture;
                import com.cae.clean_autofeatures.autoauth.annotations.ResourceOwnerId;

                public class ClosedInput {
                    @ResourceOwnerId private final String ownerId = "user";
                }
                """);
        var classes = Files.createDirectory(directory.resolve("classes"));
        var markerClasses = Path.of(ResourceOwnerId.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        var compiler = ToolProvider.getSystemJavaCompiler();
        assertEquals(0, compiler.run(null, null, null,
                "-d", classes.toString(), "--class-path", markerClasses.toString(),
                "--add-reads", "autoauth.inputs=ALL-UNNAMED", descriptor.toString(), source.toString()));

        var boot = ModuleLayer.boot();
        var configuration = boot.configuration()
                .resolve(ModuleFinder.of(classes), ModuleFinder.of(), Set.of("autoauth.inputs"));
        var controller = ModuleLayer.defineModulesWithOneLoader(
                configuration, List.of(boot), ResourceOwnerId.class.getClassLoader());
        var module = controller.layer().findModule("autoauth.inputs").orElseThrow();
        controller.addReads(module, ResourceOwnerId.class.getModule());
        var input = module.getClassLoader().loadClass("fixture.ClosedInput").getConstructor().newInstance();

        var failure = assertThrows(InternalMappedException.class, () -> AuthorizationIdentifiers.findOwnerIds(input));

        assertInstanceOf(NoSuchMethodException.class, failure.getCause());
    }
}
