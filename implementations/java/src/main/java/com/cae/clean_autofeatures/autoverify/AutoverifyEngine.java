package com.cae.clean_autofeatures.autoverify;

import com.cae.clean_autofeatures.ExecutionContextBasedAutofeature;
import com.cae.clean_autofeatures.PreExecutionAutofeature;
import com.cae.clean_autofeatures.autoverify.verifiers.InputVerifier;
import com.cae.clean_execution_context.ExecutionContext;
import com.cae.clean_mapped_exceptions.specifics.InputMappedException;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;

import java.util.Optional;

/** Checks declared input constraints before the workflow executes. */
public class AutoverifyEngine implements PreExecutionAutofeature, ExecutionContextBasedAutofeature {

    /** Engine that uses the shared verification configuration. */
    public static final AutoverifyEngine SINGLETON = new AutoverifyEngine(AutoverifyConfiguration.SINGLETON);

    private final AutoverifyConfiguration configuration;

    /**
     * Creates an engine using the supplied verifier registry.
     * @param configuration the configuration containing the annotation and verifier pairs
     * @throws InternalMappedException if the configuration is null
     */
    public AutoverifyEngine(AutoverifyConfiguration configuration) {
        this.configuration = Optional.ofNullable(configuration)
                .orElseThrow(() -> new InternalMappedException(
                        "Autoverify needs a valid AutoverifyConfiguration",
                        "It was null"
                ));
    }

    /**
     * Verifies the started inner flow's recorded input in the configured mode and annotates the flow with the result.
     * When the flow has no input, verification is skipped.
     * @param executionContext the context of the workflow about to run
     * @throws InputMappedException if an input value violates a constraint
     * @throws InternalMappedException if the context is null, a constraint is unsupported, or verification cannot run
     */
    @Override
    public void run(ExecutionContext executionContext) {
        var flow = Optional.ofNullable(executionContext)
                .map(ExecutionContext::getInnerFlow)
                .orElseThrow(() -> new InternalMappedException(
                        "Autoverify needs a valid ExecutionContext",
                        "It was null"
                ));
        flow.getInput().ifPresent(input -> {
            try {
                var settings = this.configuration.snapshot();
                new InputVerifier(settings.registrations(), settings.verificationMode()).verify(input);
            } catch (InputMappedException failure) {
                flow.addAnnotation("autoverify: rejected");
                throw failure;
            } catch (InternalMappedException failure) {
                flow.addAnnotation("autoverify: failed");
                throw failure;
            } catch (RuntimeException cause) {
                flow.addAnnotation("autoverify: failed");
                throw new InternalMappedException("Could not verify workflow input", cause);
            }
            flow.addAnnotation("autoverify: passed");
        });
    }
}
