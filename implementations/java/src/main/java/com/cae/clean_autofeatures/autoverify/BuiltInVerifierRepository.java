package com.cae.clean_autofeatures.autoverify;

import com.cae.clean_autofeatures.autoverify.AutoverifyConfiguration.Registration;
import com.cae.clean_autofeatures.autoverify.annotations.NotBlank;
import com.cae.clean_autofeatures.autoverify.annotations.NotEmpty;
import com.cae.clean_autofeatures.autoverify.annotations.NotNull;
import com.cae.clean_autofeatures.autoverify.annotations.Valid;
import com.cae.clean_autofeatures.autoverify.verifiers.NotBlankVerifier;
import com.cae.clean_autofeatures.autoverify.verifiers.NotEmptyVerifier;
import com.cae.clean_autofeatures.autoverify.verifiers.NotNullVerifier;
import com.cae.clean_autofeatures.autoverify.verifiers.ValidVerifier;

import java.util.List;

/** Lists the annotation and verifier pairs that ship with Autoverify. */
final class BuiltInVerifierRepository {

    private BuiltInVerifierRepository() {}

    static List<Registration<?>> registrations() {
        return List.of(
                new Registration<>(NotNull.class, new NotNullVerifier()),
                new Registration<>(NotEmpty.class, new NotEmptyVerifier()),
                new Registration<>(NotBlank.class, new NotBlankVerifier()),
                new Registration<>(Valid.class, new ValidVerifier())
        );
    }
}
