package com.cae.clean_autofeatures.autoverify.verifiers;

import com.cae.clean_autofeatures.autoverify.annotations.NotEmpty;

import java.util.Collection;
import java.util.Optional;
import java.util.function.BiConsumer;

import static com.cae.clean_autofeatures.autoverify.verifiers.InputVerifier.invalidDeclaration;
import static com.cae.clean_autofeatures.autoverify.verifiers.InputVerifier.invalidInput;

/** Checks that supplied text or a collection has at least one character or item. */
public final class NotEmptyVerifier implements FieldVerifier<NotEmpty> {

    /** Creates the built-in verifier for {@link NotEmpty}. */
    public NotEmptyVerifier() {
    }

    @Override
    public void verifyDeclaration(
        NotEmpty annotation,
        Class<?> fieldType,
        String path) {
        if (!CharSequence.class.isAssignableFrom(fieldType) && !Collection.class.isAssignableFrom(fieldType)) {
            throw invalidDeclaration(path, "@NotEmpty requires text or a collection.");
        }
    }

    @Override
    public void verify(
        NotEmpty annotation,
        Object value,
        String path,
        BiConsumer<Object, String> verifyNested) {
        Optional.ofNullable(value).ifPresent(supplied -> {
            boolean empty = supplied instanceof CharSequence text ? text.isEmpty() : ((Collection<?>) supplied).isEmpty();
            if (empty) {
                throw invalidInput(path, "must not be empty");
            }
        });
    }
}
