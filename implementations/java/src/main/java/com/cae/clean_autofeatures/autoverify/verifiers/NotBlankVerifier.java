package com.cae.clean_autofeatures.autoverify.verifiers;

import com.cae.clean_autofeatures.autoverify.annotations.NotBlank;

import java.util.Optional;
import java.util.function.BiConsumer;

import static com.cae.clean_autofeatures.autoverify.verifiers.InputVerifier.invalidDeclaration;
import static com.cae.clean_autofeatures.autoverify.verifiers.InputVerifier.invalidInput;

/** Checks that supplied text contains a non-whitespace character. */
public final class NotBlankVerifier implements FieldVerifier<NotBlank> {

    /** Creates the built-in verifier for {@link NotBlank}. */
    public NotBlankVerifier() {
    }

    @Override
    public void verifyDeclaration(
        NotBlank annotation,
        Class<?> fieldType,
        String path) {
        if (!CharSequence.class.isAssignableFrom(fieldType)) {
            throw invalidDeclaration(path, "@NotBlank requires text.");
        }
    }

    @Override
    public void verify(
        NotBlank annotation,
        Object value,
        String path,
        BiConsumer<Object, String> verifyNested) {
        Optional.ofNullable(value).ifPresent(supplied -> {
            if (((CharSequence) supplied).codePoints().allMatch(Character::isWhitespace)) {
                throw invalidInput(path, "must not be blank");
            }
        });
    }
}
