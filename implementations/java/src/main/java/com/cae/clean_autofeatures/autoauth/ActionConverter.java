package com.cae.clean_autofeatures.autoauth;

import com.cae.clean_autofeatures.autoauth.models.Action;
import com.cae.clean_ontology.BusinessEntities;
import com.cae.clean_ontology.UseCase;

import java.util.Arrays;
import java.util.Optional;

/** Converts an edge use-case declaration into an action for role-based authorization. */
public final class ActionConverter {

    private ActionConverter() {}

    /**
     * Creates an action from the RBAC requirement of an edge use case.
     * Uses the simple class name as the action name and the fully qualified names for owner types.
     * Only an explicitly declared read operation is marked read-only.
     * @param useCaseType the class declaring the use case, which may be null
     * @return a new action, or empty if the class lacks an edge RBAC declaration with a nonblank
     * action ID or any declared affected type lacks the owner role
     */
    public static Optional<Action> convert(Class<?> useCaseType) {
        return Optional.ofNullable(useCaseType)
                .map(type -> type.getDeclaredAnnotation(UseCase.class))
                .filter(ActionConverter::declaresAnEdgeRbacAction)
                .filter(ActionConverter::declaresOnlyOwnerTypes)
                .map(declaration -> createAction(useCaseType, declaration));
    }

    private static boolean declaresAnEdgeRbacAction(UseCase declaration) {
        return declaration.boundary() == UseCase.Boundary.EDGE
                && declaration.authorization() == UseCase.Authorization.RBAC
                && !declaration.requirement().isBlank();
    }

    private static boolean declaresOnlyOwnerTypes(UseCase declaration) {
        return Arrays.stream(declaration.affectedOwnerTypes())
                .allMatch(BusinessEntities::isOwner);
    }

    private static Action createAction(Class<?> useCaseType, UseCase declaration) {
        var action = new Action();
        action.setId(declaration.requirement());
        action.setName(useCaseType.getSimpleName());
        action.setReadonly(declaration.operationType() == UseCase.OperationType.READ);
        action.setAffectedOwnerTypes(Arrays.stream(declaration.affectedOwnerTypes()).map(Class::getName).toList());
        return action;
    }
}
