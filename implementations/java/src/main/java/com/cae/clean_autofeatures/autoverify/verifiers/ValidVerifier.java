package com.cae.clean_autofeatures.autoverify.verifiers;

import com.cae.clean_autofeatures.autoverify.annotations.Valid;

import java.util.Collection;
import java.util.Optional;
import java.util.function.BiConsumer;

import static com.cae.clean_autofeatures.autoverify.verifiers.InputVerifier.invalidDeclaration;
import static com.cae.clean_autofeatures.autoverify.verifiers.InputVerifier.isNotModelType;

/** Checks declared constraints on a nested input model or on the models in a collection. */
public final class ValidVerifier implements FieldVerifier<Valid> {

    /** Creates the built-in verifier for {@link Valid}. */
    public ValidVerifier() {
    }

    @Override
    public void verifyDeclaration(
        Valid annotation,
        Class<?> fieldType,
        String path) {
        if (!Collection.class.isAssignableFrom(fieldType) && isNotModelType(fieldType)) {
            throw invalidDeclaration(path, "@Valid requires an input object or a collection of input objects.");
        }
    }

    @Override
    public void verify(
        Valid annotation,
        Object value,
        String path,
        BiConsumer<Object, String> verifyNested) {
        Optional.ofNullable(value).ifPresent(supplied -> {
            if (supplied instanceof Collection<?> collection) {
                verifyCollection(collection, path, verifyNested);
            } else {
                verifyNested.accept(supplied, path);
            }
        });
    }

    private static void verifyCollection(
        Collection<?> collection,
        String path,
        BiConsumer<Object, String> verifyNested) {
        int index = 0;
        for (var item : collection) {
            if (item != null) {
                verifyNested.accept(item, path + "[" + index + "]");
            }
            index++;
        }
    }
}
