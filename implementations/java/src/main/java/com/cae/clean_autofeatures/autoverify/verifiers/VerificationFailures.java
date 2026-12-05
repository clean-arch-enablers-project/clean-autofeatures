package com.cae.clean_autofeatures.autoverify.verifiers;

import com.cae.clean_autofeatures.autoverify.VerificationMode;
import com.cae.clean_mapped_exceptions.MappedException;
import com.cae.clean_mapped_exceptions.specifics.InputMappedException;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** Applies a verification run's failure policy. */
final class VerificationFailures {

    private final VerificationMode mode;
    private final List<Failure> failures = new ArrayList<>();

    VerificationFailures(VerificationMode mode) {
        this.mode = mode;
    }

    boolean attempt(String path, Runnable verification) {
        if (this.mode == VerificationMode.EAGER) {
            verification.run();
            return true;
        }
        try {
            verification.run();
            return true;
        } catch (InputMappedException | InternalMappedException failure) {
            this.failures.add(new Failure(path, failure));
        } catch (RuntimeException cause) {
            this.failures.add(new Failure(path, new InternalMappedException("Could not verify workflow input", cause)));
        }
        return false;
    }

    void throwIfPresent() {
        if (this.failures.isEmpty()) {
            return;
        }

        var aggregate = this.aggregateFailures();
        this.failures.forEach(failure -> aggregate.addSuppressed(failure.exception()));
        throw aggregate;
    }

    private MappedException aggregateFailures() {
        if (this.failures.stream().anyMatch(failure -> failure.exception() instanceof InternalMappedException)) {
            String details = this.failures.stream()
                    .map(Failure::diagnosticMessage)
                    .collect(Collectors.joining(System.lineSeparator()));
            return new InternalMappedException("Could not verify workflow input", details);
        }
        String message = this.failures.stream()
                .map(Failure::publicMessage)
                .collect(Collectors.joining(System.lineSeparator()));
        return new InputMappedException(message);
    }

    private record Failure(String path, MappedException exception) {

        String publicMessage() {
            return this.withFieldPath(this.exception.getBriefPublicMessage());
        }

        String diagnosticMessage() {
            return this.withFieldPath(this.exception.getMessage());
        }

        private String withFieldPath(String message) {
            if (this.path.isEmpty() || message.contains("'" + this.path + "'")) {
                return message;
            }
            return "Field '" + this.path + "'. " + message;
        }
    }
}
