package com.cae.clean_autofeatures.autoverify;

import com.cae.clean_autofeatures.autoverify.verifiers.FieldVerifier;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;

import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;

/** Configures Autoverify's verification mode and registered verifiers. */
public final class AutoverifyConfiguration {

    /** Configuration used by the shared Autoverify engine. */
    public static final AutoverifyConfiguration SINGLETON = new AutoverifyConfiguration();

    private final Map<Class<? extends Annotation>, Registration<?>> verifiers = new LinkedHashMap<>();
    private VerificationMode verificationMode = VerificationMode.EAGER;

    /** Creates a configuration with the built-in constraints registered in verification order. */
    public AutoverifyConfiguration() {
        for (var registration : BuiltInVerifierRepository.registrations()) {
            this.verifiers.put(registration.annotationType(), registration);
        }
    }

    /** {@return the annotation types supported by the built-in verifiers, in verification order} */
    public static List<Class<? extends Annotation>> builtInConstraintTypes() {
        return BuiltInVerifierRepository.registrations().stream()
                .<Class<? extends Annotation>>map(Registration::annotationType)
                .toList();
    }

    /**
     * Sets when Autoverify reports verification failures.
     * @param verificationMode the mode for subsequent runs
     * @return this configuration
     * @throws InternalMappedException if the mode is null
     */
    public synchronized AutoverifyConfiguration setVerificationMode(VerificationMode verificationMode) {
        this.verificationMode = Optional.ofNullable(verificationMode)
                .orElseThrow(() -> new InternalMappedException(
                        "Autoverify needs a valid verification mode",
                        "It was null"
                ));
        return this;
    }

    /**
     * Returns the configured verification mode.
     * @return the mode for subsequent runs, eager by default
     */
    public synchronized VerificationMode getVerificationMode() {
        return this.verificationMode;
    }

    /**
     * Registers a verifier for a runtime field annotation. Registering the same annotation again replaces
     * its verifier and keeps its position in the verification order. Each run uses a snapshot of the registry.
     * @param <A> the annotation type
     * @param annotationType the annotation to handle
     * @param verifier the strategy for that annotation
     * @return this configuration
     * @throws InternalMappedException if the annotation type or verifier is null
     */
    public synchronized <A extends Annotation> AutoverifyConfiguration registerVerifier(Class<A> annotationType, FieldVerifier<A> verifier) {
        var type = Optional.ofNullable(annotationType)
                .orElseThrow(() -> new InternalMappedException(
                        "Autoverify needs a valid annotation type",
                        "It was null"
                ));
        var strategy = Optional.ofNullable(verifier)
                .orElseThrow(() -> new InternalMappedException(
                        "Autoverify needs a valid field verifier",
                        "It was null"
                ));
        this.verifiers.put(type, new Registration<>(type, strategy));
        return this;
    }

    synchronized Settings snapshot() {
        return new Settings(this.verificationMode, List.copyOf(this.verifiers.values()));
    }

    record Settings(VerificationMode verificationMode, List<Registration<?>> registrations) {
    }

    /**
     * Binds a verifier to its annotation type for dispatch.
     * @param <A> the annotation type
     * @param annotationType the registered annotation type
     * @param verifier the verification strategy
     */
    public record Registration<A extends Annotation>(Class<A> annotationType, FieldVerifier<A> verifier) {

        /**
         * Checks whether the field declares the registered annotation.
         * @param field the input field
         * @return whether the annotation is present
         */
        public boolean appliesTo(Field field) {
            return field.isAnnotationPresent(this.annotationType);
        }

        /**
         * Checks the declaration on a field that has the registered annotation.
         * @param field the annotated field
         * @param path the field's path from the workflow input
         */
        public void verifyDeclaration(Field field, String path) {
            this.verifier.verifyDeclaration(field.getAnnotation(this.annotationType), field.getType(), path);
        }

        /**
         * Checks the value of a field that has the registered annotation.
         * @param field the annotated field
         * @param value the field value, which may be null
         * @param path the field's path from the workflow input
         * @param verifyNested verifies a nested model at its full path
         */
        public void verify(
            Field field,
            Object value,
            String path,
            BiConsumer<Object, String> verifyNested) {
            this.verifier.verify(field.getAnnotation(this.annotationType), value, path, verifyNested);
        }
    }
}
