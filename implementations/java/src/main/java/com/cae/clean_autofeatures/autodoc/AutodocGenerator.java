package com.cae.clean_autofeatures.autodoc;

import java.nio.file.Path;
import java.util.List;

/** Build entry point that generates Autodoc catalogs for packaging with an application. */
public final class AutodocGenerator {

    private AutodocGenerator() {}

    /**
     * Scans the compiled classes and writes the role catalogs into their resource directory.
     * The context class loader must be able to resolve the application classes and dependencies.
     * @param args a single argument containing the compiled classes directory
     * @throws IllegalArgumentException if the number of arguments is incorrect
     */
    public static void main(String[] args) {
        if (args.length != 1) {
            throw new IllegalArgumentException("Usage: AutodocGenerator <compiled-classes-directory>");
        }
        var classes = Path.of(args[0]);
        var loader = Thread.currentThread().getContextClassLoader();
        AutodocEngine.SINGLETON.scanByRole(
                List.of(classes), loader, classes.resolve(AutodocCatalog.RESOURCE_DIRECTORY));
    }
}
