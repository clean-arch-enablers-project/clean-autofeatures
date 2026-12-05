package com.cae.clean_autofeatures.autoauth;

import com.cae.clean_autofeatures.PreExecutionAutofeature;
import com.cae.clean_autofeatures.autoauth.models.Action;
import com.cae.clean_autofeatures.autoauth.models.Role;
import com.cae.clean_execution_context.Actor;
import com.cae.clean_execution_context.ExecutionContext;
import com.cae.clean_execution_context.InnerFlowUnit;
import com.cae.clean_mapped_exceptions.MappedException;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;
import com.cae.clean_mapped_exceptions.specifics.NotAuthorizedMappedException;
import com.cae.clean_mapped_exceptions.specifics.NotFoundMappedException;
import com.cae.clean_ontology.UseCase;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

import static com.cae.clean_ontology.UseCase.Authorization.RBAC;
import static com.cae.clean_ontology.UseCase.Authorization.SCOPES;

/** Evaluates the authorization declared by a use case before it runs. */
public class AutoauthEngine implements PreExecutionAutofeature {

    /** Engine using the shared Autoauth configuration. */
    public static final AutoauthEngine SINGLETON = new AutoauthEngine(AutoauthConfiguration.SINGLETON);

    private static final Set<UseCase.Authorization> PROTECTED_AUTHORIZATIONS = Set.of(SCOPES, RBAC);
    private static final Map<Class<?>, Predicate<Set<String>>> SCOPE_REQUIREMENTS = new ConcurrentHashMap<>();

    private final AutoauthConfiguration configuration;

    /**
     * Creates an engine using the supplied Autoauth configuration.
     * @param configuration the configuration for authorization lookups
     * @throws InternalMappedException if the configuration is null
     */
    public AutoauthEngine(AutoauthConfiguration configuration) {
        this.configuration = Optional.ofNullable(configuration)
                .orElseThrow(() -> new InternalMappedException("Autoauth requires a configuration"));
    }

    /**
     * Checks the use case's authorization and records the outcome on the inner flow when a check runs.
     * Skips types without a scope or RBAC requirement.
     * @param executionContext the context with the actor and any recorded input
     * @param useCaseType the class to inspect for the use-case declaration
     * @throws NotAuthorizedMappedException if authorization is denied
     * @throws NotFoundMappedException if a resource lookup yields no owners
     * @throws InternalMappedException if the declaration, context, or retriever configuration is invalid
     */
    public void run(ExecutionContext executionContext, Class<?> useCaseType) {
        var type = Optional.ofNullable(useCaseType)
                .orElseThrow(() -> new InternalMappedException("Autoauth requires a use-case class"));
        Optional.ofNullable(type.getDeclaredAnnotation(UseCase.class))
                .filter(declaration -> PROTECTED_AUTHORIZATIONS.contains(declaration.authorization()))
                .ifPresent(declaration -> this.enforceAuthorization(executionContext, type, declaration));
    }

    private void enforceAuthorization(
        ExecutionContext executionContext,
        Class<?> useCaseType,
        UseCase declaration) {
        var context = Optional.ofNullable(executionContext)
                .orElseThrow(() -> new InternalMappedException("Autoauth requires an execution context"));
        var flow = Optional.ofNullable(context.getInnerFlow())
                .orElseThrow(() -> new InternalMappedException("Autoauth requires an inner flow present in the context"));
        try {
            if (declaration.authorization() == SCOPES) {
                enforceScopes(context, useCaseType, declaration);
            } else {
                this.enforceRoles(context, flow, useCaseType);
            }
        } catch (NotAuthorizedMappedException failure) {
            flow.addAnnotation("autoauth: denied");
            throw failure;
        } catch (MappedException failure) {
            flow.addAnnotation("autoauth: failed");
            throw failure;
        } catch (RuntimeException cause) {
            flow.addAnnotation("autoauth: failed");
            throw new InternalMappedException("Autoauth could not complete authorization", cause);
        }
        flow.addAnnotation("autoauth: allowed");
    }

    private static void enforceScopes(
        ExecutionContext context,
        Class<?> useCaseType,
        UseCase declaration) {
        requireInternalUseCase(useCaseType, declaration);
        var requirement = SCOPE_REQUIREMENTS.computeIfAbsent(
                useCaseType,
                type -> ScopeExpression.compile(declaration.requirement(), type.getName()));
        var scopes = requireActor(context).getScopes();
        if (!requirement.test(Set.copyOf(scopes))) {
            throw denied();
        }
    }

    private static void requireInternalUseCase(Class<?> useCaseType, UseCase declaration) {
        if (declaration.boundary() != UseCase.Boundary.INTERNAL) {
            throw new InternalMappedException(
                    "Autoauth requires an internal use case for scope authorization",
                    useCaseType.getName()
            );
        }
    }

    private void enforceRoles(
        ExecutionContext context,
        InnerFlowUnit flow,
        Class<?> useCaseType) {
        var action = ActionConverter.convert(useCaseType)
                .orElseThrow(() -> new InternalMappedException(
                        "Autoauth requires a valid RBAC action",
                        useCaseType.getName())
                );
        var actor = requireActor(context);
        var input = flow.getInput()
                .orElseThrow(() -> new InternalMappedException("Autoauth requires recorded input for RBAC"));
        var ownerIds = this.resolveOwnerIds(input);
        this.requireRoleGrant(actor, action, ownerIds);
    }

    private List<String> resolveOwnerIds(Object input) {
        var ownerIds = AuthorizationIdentifiers.findOwnerIds(input);
        if (!ownerIds.isEmpty()) {
            return ownerIds;
        }
        return this.findResourceOwners(AuthorizationIdentifiers.requireResourceId(input));
    }

    private List<String> findResourceOwners(AuthorizationIdentifiers.Resource resource) {
        var retriever = this.configuration.ownershipRetrievers().findFor(resource.type())
                .orElseThrow(() -> new InternalMappedException("Autoauth requires an ownership retriever"));
        var owners = Optional.ofNullable(retriever.findOwnersFor(resource.id()))
                .orElseThrow(() -> new InternalMappedException("The Autoauth ownership retriever returned null"));
        if (owners.isEmpty()) {
            throw new NotFoundMappedException("Resource ownership could not be found");
        }
        if (owners.stream().anyMatch(ownerId -> ownerId == null || ownerId.isBlank())) {
            throw new InternalMappedException("The Autoauth ownership retriever returned an invalid owner ID");
        }
        return owners.stream().distinct().toList();
    }

    private void requireRoleGrant(
        Actor actor,
        Action action,
        List<String> ownerIds) {
        var retriever = this.configuration.roleRetriever()
                .orElseThrow(() -> new InternalMappedException("Autoauth requires a role retriever"));
        if (ownerIds.stream().anyMatch(ownerId -> retriever.findForbiddingRole(actor, action, ownerId)
                .filter(role -> belongsToOwner(role, ownerId))
                .isPresent())) {
            throw denied();
        }
        if (ownerIds.stream().noneMatch(ownerId -> retriever.findAllowingRole(actor, action, ownerId)
                .filter(role -> belongsToOwner(role, ownerId))
                .isPresent())) {
            throw denied();
        }
    }

    private static boolean belongsToOwner(Role role, String ownerId) {
        return ownerId.equals(role.getOwnerId());
    }

    private static Actor requireActor(ExecutionContext context) {
        return context.getActor()
                .orElseThrow(() -> new InternalMappedException("Autoauth requires an actor in the execution context"));
    }

    private static NotAuthorizedMappedException denied() {
        return new NotAuthorizedMappedException("The actor is not allowed to execute this use case");
    }
}
