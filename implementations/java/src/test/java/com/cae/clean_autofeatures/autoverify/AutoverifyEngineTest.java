package com.cae.clean_autofeatures.autoverify;

import com.cae.clean_autofeatures.autoverify.annotations.NotBlank;
import com.cae.clean_autofeatures.autoverify.annotations.NotEmpty;
import com.cae.clean_autofeatures.autoverify.annotations.NotNull;
import com.cae.clean_autofeatures.autoverify.annotations.Valid;
import com.cae.clean_execution_context.Direction;
import com.cae.clean_execution_context.ExecutionContext;
import com.cae.clean_mapped_exceptions.MappedException;
import com.cae.clean_mapped_exceptions.specifics.InputMappedException;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AutoverifyEngineTest {

    @Test
    void annotatesTheFlowForValidInput() {
        var context = contextFor(new ProductInput("Notebook", "office", List.of(new Variant("NB-1"))));

        AutoverifyEngine.SINGLETON.run(context);

        var flow = context.getInnerFlow();
        assertEquals(List.of("autoverify: passed"), flow.getAnnotations());
        assertTrue(flow.getSteps().isEmpty());
        assertNull(flow.getEndTime());
    }

    @Test
    void skipsVerificationWhenTheFlowHasNoRecordedInput() {
        var context = contextFor(null);

        AutoverifyEngine.SINGLETON.run(context);

        assertTrue(context.getInnerFlow().getAnnotations().isEmpty());
        assertTrue(context.getInnerFlow().getSteps().isEmpty());
    }

    @Test
    void requiresNullChecksOnlyWhereDeclared() {
        var context = contextFor(new OptionalInput(null, null, null));

        AutoverifyEngine.SINGLETON.run(context);

        assertEquals(List.of("autoverify: passed"), context.getInnerFlow().getAnnotations());
        assertInvalidInput(new ProductInput(null, "office", List.of(new Variant("NB-1"))),
                "Input field 'name' is required.");
    }

    @Test
    void reportsBlankTextAndEmptyTextOrCollections() {
        var variants = List.of(new Variant("NB-1"));
        assertInvalidInput(new ProductInput("  ", "office", variants), "Input field 'name' must not be blank.");
        assertInvalidInput(new ProductInput("Notebook", "", variants), "Input field 'category' must not be empty.");
        assertInvalidInput(new ProductInput("Notebook", "office", List.of()), "Input field 'variants' must not be empty.");
    }

    @Test
    void verifiesNestedObjectsAndReportsTheCollectionIndex() {
        assertInvalidInput(new ProductInput("Notebook", "office", List.of(new Variant("NB-1"), new Variant("\t"))),
                "Input field 'variants[1].sku' must not be blank.");
        assertInvalidInput(new OptionalInput(null, null, new Variant(null)), "Input field 'variant.sku' is required.");

        var variants = new ArrayList<Variant>();
        variants.add(null);
        variants.add(new Variant("NB-1"));
        var context = contextFor(new ProductInput("Notebook", "office", variants));
        AutoverifyEngine.SINGLETON.run(context);
    }

    @Test
    void verifiesInheritedPojoFieldsAndHandlesCycles() {
        assertInvalidInput(new LinkedInput(" "), "Input field 'name' must not be blank.");
        var input = new LinkedInput("Notebook");
        assertSame(this, input.owner());
        var context = contextFor(input);

        AutoverifyEngine.SINGLETON.run(context);

        assertEquals(List.of("autoverify: passed"), context.getInnerFlow().getAnnotations());
    }

    @Test
    void recordsUnsupportedDeclarationsAsInternalFailures() {
        assertInternalFailure(new InvalidTextConstraint(null), "quantity");
        assertInternalFailure(new InvalidNestedInput(List.of("NB-1")), "items[0]");
        assertInternalFailure(new InvalidPrimitiveConstraint(2), "quantity");
    }

    @ParameterizedTest
    @MethodSource("unsupportedNestedValues")
    void rejectsNestedCollectionItemsThatAreNotInputModels(Object item) {
        assertInternalFailure(new NestedItems(List.of(item)), "items[0]");
    }

    private static Stream<Object> unsupportedNestedValues() {
        return Stream.of(new int[]{2}, Direction.OUTBOUND, 2, true, 'x',
                List.of("NB-1"), Map.of("sku", "NB-1"), Optional.empty());
    }

    @Test
    void recordsFailuresInValidationMachineryWithTheirCause() {
        var cause = new IllegalStateException("Collection could not be read");
        var input = new ProductInput("Notebook", "office", new AbstractList<>() {
            @Override
            public Variant get(int index) {
                throw cause;
            }

            @Override
            public int size() {
                throw cause;
            }
        });
        var context = contextFor(input);

        var failure = assertThrows(InternalMappedException.class, () -> AutoverifyEngine.SINGLETON.run(context));

        assertSame(cause, failure.getCause());
        assertEquals(List.of("autoverify: failed"), context.getInnerFlow().getAnnotations());
    }

    @Test
    void dispatchesCustomConstraintsOnNestedFieldsAlongsideBuiltIns() {
        var configuration = new AutoverifyConfiguration().registerVerifier(Minimum.class,
                (annotation, value, path, verifyNested) -> Optional.ofNullable(value).ifPresent(supplied -> {
                    if ((int) supplied < annotation.value()) {
                        throw new InputMappedException("Input field '" + path + "' must be at least " + annotation.value());
                    }
                }));
        var engine = new AutoverifyEngine(configuration);
        var valid = contextFor(new StockRequest(new Stock(3)));
        var tooSmall = contextFor(new StockRequest(new Stock(2)));
        var missing = contextFor(new StockRequest(null));

        engine.run(valid);

        assertEquals(List.of("autoverify: passed"), valid.getInnerFlow().getAnnotations());
        var failure = assertThrows(InputMappedException.class, () -> engine.run(tooSmall));
        assertEquals("Input field 'stock.quantity' must be at least 3", failure.getBriefPublicMessage());
        assertEquals(List.of("autoverify: rejected"), tooSmall.getInnerFlow().getAnnotations());
        var required = assertThrows(InputMappedException.class, () -> engine.run(missing));
        assertEquals("Input field 'stock' is required.", required.getBriefPublicMessage());
    }

    @Test
    void replacesTheVerifierWhenTheSameAnnotationIsRegisteredAgain() {
        var configuration = new AutoverifyConfiguration()
                .registerVerifier(Minimum.class, (annotation, value, path, verifyNested) -> {
                    throw new InputMappedException("First verifier");
                })
                .registerVerifier(Minimum.class, (annotation, value, path, verifyNested) -> {
                    throw new InputMappedException("Replacement verifier");
                });
        var context = contextFor(new Stock(3));
        var engine = new AutoverifyEngine(configuration);

        var failure = assertThrows(InputMappedException.class, () -> engine.run(context));

        assertEquals("Replacement verifier", failure.getBriefPublicMessage());
    }

    @Test
    void mapsMissingRegistryArgumentsToInternalFailures() {
        var configuration = new AutoverifyConfiguration();

        assertThrows(InternalMappedException.class, () -> new AutoverifyEngine(null));
        assertThrows(InternalMappedException.class, () -> new AutoverifyEngine(configuration).run(null));
        assertThrows(InternalMappedException.class, () -> configuration.registerVerifier(null,
                (annotation, value, path, verifyNested) -> { }));
        assertThrows(InternalMappedException.class, () -> configuration.registerVerifier(Minimum.class, null));
        assertThrows(InternalMappedException.class, () -> configuration.setVerificationMode(null));
        assertEquals(VerificationMode.EAGER, configuration.getVerificationMode());
    }

    @Test
    void verifiesEagerlyByDefaultAndReportsOnlyTheFirstViolation() {
        var configuration = new AutoverifyConfiguration();
        var context = contextFor(new FullInput(null, ""));
        var engine = new AutoverifyEngine(configuration);

        var failure = assertThrows(InputMappedException.class, () -> engine.run(context));

        assertEquals(VerificationMode.EAGER, configuration.getVerificationMode());
        assertEquals(0, failure.getSuppressed().length);
        assertTrue(Set.of("Input field 'variants' is required.", "Input field 'category' must not be empty.")
                .contains(failure.getBriefPublicMessage()));
        assertEquals(List.of("autoverify: rejected"), context.getInnerFlow().getAnnotations());
    }

    @Test
    void fullVerificationAggregatesViolationsAcrossFieldsAndNestedItems() {
        var configuration = new AutoverifyConfiguration().setVerificationMode(VerificationMode.FULL);
        var engine = new AutoverifyEngine(configuration);
        var context = contextFor(new FullInput(List.of(new Variant(" "), new Variant(null)), ""));

        var failure = assertThrows(InputMappedException.class, () -> engine.run(context));

        var messages = Set.of(
                "Input field 'variants[0].sku' must not be blank.",
                "Input field 'variants[1].sku' is required.",
                "Input field 'category' must not be empty.",
                "Input field 'category' must not be blank.");
        assertEquals(VerificationMode.FULL, configuration.getVerificationMode());
        assertEquals(messages, Set.copyOf(failure.getBriefPublicMessage().lines().toList()));
        assertEquals(failure.getBriefPublicMessage(), failure.getMessage());
        assertEquals(messages.size(), failure.getSuppressed().length);
        assertEquals(messages, Set.copyOf(Arrays.stream(failure.getSuppressed())
                .map(InputMappedException.class::cast)
                .map(MappedException::getBriefPublicMessage)
                .toList()));
        assertEquals(List.of("autoverify: rejected"), context.getInnerFlow().getAnnotations());

        var valid = contextFor(new FullInput(List.of(new Variant("NB-1")), "office"));
        engine.run(valid);
        assertEquals(List.of("autoverify: passed"), valid.getInnerFlow().getAnnotations());
    }

    @Test
    void fullVerificationAddsTheFieldPathToCustomFailureMessages() {
        var problem = new InputMappedException("At least three items are required.");
        var configuration = new AutoverifyConfiguration()
                .setVerificationMode(VerificationMode.FULL)
                .registerVerifier(Minimum.class, (annotation, value, path, verifyNested) -> {
                    throw problem;
                });
        var engine = new AutoverifyEngine(configuration);
        var context = contextFor(new StockRequest(new Stock(2)));

        var failure = assertThrows(InputMappedException.class, () -> engine.run(context));

        assertEquals("Field 'stock.quantity'. At least three items are required.", failure.getMessage());
        assertSame(problem, failure.getSuppressed()[0]);
    }

    @Test
    void fullVerificationContinuesAfterAnInvalidDeclarationOrNestedModel() {
        var configuration = new AutoverifyConfiguration()
                .setVerificationMode(VerificationMode.FULL)
                .registerVerifier(Minimum.class, (annotation, value, path, verifyNested) -> {
                    throw new IllegalStateException("Inventory checker failed");
                });
        var engine = new AutoverifyEngine(configuration);
        var context = contextFor(new MixedInput(List.of("unsupported", new Variant(" ")), null, 2));

        var failure = assertThrows(InternalMappedException.class, () -> engine.run(context));

        assertEquals(5, failure.getSuppressed().length);
        assertEquals("Could not verify workflow input", failure.getBriefPublicMessage());
        String message = failure.getMessage();
        assertTrue(message.contains("Field 'variants[0]'"));
        assertTrue(message.contains("Input field 'variants[1].sku' must not be blank."));
        assertTrue(message.contains("Field 'quantity'. @NotEmpty requires text or a collection."));
        assertTrue(message.contains("Input field 'quantity' is required."));
        assertTrue(message.contains("Field 'stock'. Could not verify workflow input | Original: "
                + "java.lang.IllegalStateException: Inventory checker failed"));
        assertEquals(List.of("autoverify: failed"), context.getInnerFlow().getAnnotations());
    }

    private static void assertInvalidInput(Object input, String message) {
        var context = contextFor(input);
        var failure = assertThrows(InputMappedException.class, () -> AutoverifyEngine.SINGLETON.run(context));

        assertEquals(message, failure.getBriefPublicMessage());
        assertEquals(List.of("autoverify: rejected"), context.getInnerFlow().getAnnotations());
        assertTrue(context.getInnerFlow().getSteps().isEmpty());
        assertNull(context.getInnerFlow().getEndTime());
    }

    private static void assertInternalFailure(Object input, String field) {
        var context = contextFor(input);
        var failure = assertThrows(InternalMappedException.class, () -> AutoverifyEngine.SINGLETON.run(context));

        assertTrue(failure.getDetails().orElseThrow().contains("'" + field + "'"));
        assertEquals(List.of("autoverify: failed"), context.getInnerFlow().getAnnotations());
        assertTrue(context.getInnerFlow().getSteps().isEmpty());
    }

    private static ExecutionContext contextFor(Object input) {
        var context = ExecutionContext.of("request-42");
        context.startInnerFlowAsInbound("create-product", input);
        return context;
    }

    private record ProductInput(@NotNull @NotBlank String name, @NotEmpty String category,
                                @NotNull @NotEmpty @Valid List<Variant> variants) {
    }

    private record Variant(@NotNull @NotBlank String sku) {
    }

    private record OptionalInput(@NotEmpty String category, @NotBlank String name, @Valid Variant variant) {
    }

    private record InvalidTextConstraint(@NotBlank Integer quantity) {
    }

    private record InvalidNestedInput(@Valid List<String> items) {
    }

    private record InvalidPrimitiveConstraint(@Valid int quantity) {
    }

    private record NestedItems(@Valid List<?> items) {
    }

    private record FullInput(@NotNull @Valid List<Variant> variants, @NotEmpty @NotBlank String category) {
    }

    private record MixedInput(@Valid List<?> variants, @NotEmpty @NotNull Integer quantity, @Minimum(3) int stock) {
    }

    @Retention(RetentionPolicy.RUNTIME)
    @Target({ElementType.FIELD, ElementType.RECORD_COMPONENT})
    private @interface Minimum {
        int value();
    }

    private record Stock(@Minimum(3) int quantity) {
    }

    private record StockRequest(@NotNull @Valid Stock stock) {
    }

    private static class NamedInput {
        @NotBlank
        private final String name;

        NamedInput(String name) {
            this.name = name;
        }
    }

    private final class LinkedInput extends NamedInput {
        @NotNull
        private static final String UNUSED_SCHEMA_VERSION = null;
        @Valid
        private final LinkedInput related = this;

        LinkedInput(String name) {
            super(name);
        }

        AutoverifyEngineTest owner() {
            return AutoverifyEngineTest.this;
        }
    }
}
