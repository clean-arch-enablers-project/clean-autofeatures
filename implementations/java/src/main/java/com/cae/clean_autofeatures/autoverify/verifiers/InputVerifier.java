package com.cae.clean_autofeatures.autoverify.verifiers;

import com.cae.clean_autofeatures.autoverify.AutoverifyConfiguration.Registration;
import com.cae.clean_autofeatures.autoverify.VerificationMode;
import com.cae.clean_autofeatures.observability.FieldValueReader;
import com.cae.clean_mapped_exceptions.specifics.InputMappedException;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.function.BiConsumer;

/** Traverses the input and dispatches its declared constraints to registered verifiers. */
public final class InputVerifier {

    private final List<Registration<?>> registrations;
    private final VerificationMode mode;

    /**
     * Creates an eager verifier with the configured annotation registrations.
     * @param registrations the verifier registrations in execution order
     */
    public InputVerifier(List<Registration<?>> registrations) {
        this(registrations, VerificationMode.EAGER);
    }

    /**
     * Creates a verifier with the configured annotation registrations and verification mode.
     * @param registrations the verifier registrations in execution order
     * @param mode the failure reporting mode
     * @throws InternalMappedException if the mode is null
     */
    public InputVerifier(List<Registration<?>> registrations, VerificationMode mode) {
        this.registrations = registrations;
        this.mode = Optional.ofNullable(mode)
                .orElseThrow(() -> new InternalMappedException(
                        "Autoverify needs a valid verification mode",
                        "It was null"
                ));
    }

    /**
     * Verifies the constraints on an input object and its declared nested models.
     * Tracks cycles independently for each call. Concurrent callers must supply thread-safe verifier strategies.
     * @param input the workflow input
     */
    public void verify(Object input) {
        var failures = new VerificationFailures(this.mode);
        Set<Object> active = Collections.newSetFromMap(new IdentityHashMap<>());
        failures.attempt("", () -> this.verifyFields(input, "", failures, active));
        failures.throwIfPresent();
    }

    private void verifyFields(
        Object input,
        String prefix,
        VerificationFailures failures,
        Set<Object> active) {
        if (!active.add(input)) {
            return;
        }
        try {
            this.verifyInstanceFields(input, prefix, failures, active);
        } finally {
            active.remove(input);
        }
    }

    private void verifyInstanceFields(
        Object input,
        String prefix,
        VerificationFailures failures,
        Set<Object> active) {
        for (Class<?> type = input.getClass(); type != Object.class; type = type.getSuperclass()) {
            for (var field : type.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers()) && !field.isSynthetic()) {
                    String path = prefix + field.getName();
                    failures.attempt(path, () -> this.verifyField(input, field, path, failures, active));
                }
            }
        }
    }

    private void verifyField(
        Object input,
        Field field,
        String path,
        VerificationFailures failures,
        Set<Object> active) {
        var registrations = this.findApplicableVerifiers(field, path, failures);
        if (registrations.isEmpty()) {
            return;
        }

        var supplied = readFieldValue(input, field, path);
        BiConsumer<Object, String> verifyNested =
                (value, nestedPath) -> this.verifyNested(value, nestedPath, failures, active);
        for (var registration : registrations) {
            failures.attempt(path, () -> registration.verify(field, supplied, path, verifyNested));
        }
    }

    private List<Registration<?>> findApplicableVerifiers(
        Field field,
        String path,
        VerificationFailures failures) {
        var applicable = new ArrayList<Registration<?>>();
        for (var registration : this.registrations) {
            if (registration.appliesTo(field) && failures.attempt(path, () -> registration.verifyDeclaration(field, path))) {
                applicable.add(registration);
            }
        }
        return applicable;
    }

    private static Object readFieldValue(
        Object input,
        Field field,
        String path) {
        try {
            return FieldValueReader.read(input, field);
        } catch (ReflectiveOperationException cause) {
            throw new InternalMappedException("Could not verify workflow input", "Could not read field '" + path + "'.", cause);
        }
    }

    private void verifyNested(
        Object value,
        String path,
        VerificationFailures failures,
        Set<Object> active) {
        failures.attempt(path, () -> {
            if (isNotModelType(value.getClass())) {
                throw invalidDeclaration(path, "Nested verification requires an input object here.");
            }
            this.verifyFields(value, path + ".", failures, active);
        });
    }

    static boolean isNotModelType(Class<?> type) {
        return type.isPrimitive() || type.isArray() || Enum.class.isAssignableFrom(type)
                || CharSequence.class.isAssignableFrom(type) || Number.class.isAssignableFrom(type)
                || type == Boolean.class || type == Character.class
                || Iterable.class.isAssignableFrom(type) || Map.class.isAssignableFrom(type) || type == Optional.class;
    }

    static InputMappedException invalidInput(String path, String reason) {
        return new InputMappedException("Input field '" + path + "' " + reason + ".");
    }

    static InternalMappedException invalidDeclaration(String path, String reason) {
        return new InternalMappedException("Invalid input constraint", "Field '" + path + "'. " + reason);
    }
}
