package com.cae.clean_autofeatures.autoverify.verifiers;

import com.cae.clean_autofeatures.autoverify.annotations.NotNull;

import java.util.Optional;
import java.util.function.BiConsumer;

import static com.cae.clean_autofeatures.autoverify.verifiers.InputVerifier.invalidInput;

/** Checks that a required field has a value. */
public final class NotNullVerifier implements FieldVerifier<NotNull> {

    /** Creates the built-in verifier for {@link NotNull}. */
    public NotNullVerifier() {
    }

    @Override
    public void verify(
        NotNull annotation,
        Object value,
        String path,
        BiConsumer<Object, String> verifyNested) {
        Optional.ofNullable(value).orElseThrow(() -> invalidInput(path, "is required"));
    }
}
