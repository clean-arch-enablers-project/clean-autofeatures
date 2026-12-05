package com.cae.clean_autofeatures.autoverify.verifiers;

import com.cae.clean_mapped_exceptions.specifics.InputMappedException;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;

import java.lang.annotation.Annotation;
import java.util.function.BiConsumer;

/**
 * Verifies a field annotated with a specific input constraint.
 * @param <A> the annotation associated with this verifier
 */
@FunctionalInterface
public interface FieldVerifier<A extends Annotation> {

    /**
     * Checks whether the annotation is valid for the field declaration before Autoverify reads its value.
     * The default implementation accepts all declarations.
     * @param annotation the annotation applied to the field
     * @param fieldType the declared type of the field
     * @param path the field's path from the workflow input
     * @throws InternalMappedException if the annotation is misconfigured
     */
    default void verifyDeclaration(
        A annotation,
        Class<?> fieldType,
        String path) {
    }

    /**
     * Checks the field value. Verifiers can request verification of a nested model using its full path.
     * @param annotation the annotation applied to the field
     * @param value the value of the field, which may be null
     * @param path the field's path from the workflow input
     * @param verifyNested verifies a non-null nested model using an object and its path
     * @throws InputMappedException if the value violates the constraint
     * @throws InternalMappedException if the annotation is misconfigured or verification cannot run
     */
    void verify(
        A annotation,
        Object value,
        String path,
        BiConsumer<Object, String> verifyNested);
}
