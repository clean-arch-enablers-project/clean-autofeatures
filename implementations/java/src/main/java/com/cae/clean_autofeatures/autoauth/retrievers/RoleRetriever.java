package com.cae.clean_autofeatures.autoauth.retrievers;

import com.cae.clean_autofeatures.autoauth.models.Action;
import com.cae.clean_autofeatures.autoauth.models.Role;
import com.cae.clean_execution_context.Actor;

import java.util.Optional;

/** Finds an actor's assigned roles for one action and owner ID. */
public interface RoleRetriever {

    /**
     * Finds an assigned role for the given owner that explicitly forbids the action.
     * The action's affected owner types scope the lookup when present.
     * @param actor the actor requesting the action
     * @param action the action declared by the use case
     * @param ownerId the ownership boundary to look up
     * @return the matching role, or empty when none forbids the action
     */
    Optional<Role> findForbiddingRole(
        Actor actor,
        Action action,
        String ownerId);

    /**
     * Finds an assigned role for the given owner that explicitly allows the action.
     * The action's affected owner types scope the lookup when present.
     * @param actor the actor requesting the action
     * @param action the action declared by the use case
     * @param ownerId the ownership boundary to look up
     * @return the matching role, or empty when none allows the action
     */
    Optional<Role> findAllowingRole(
        Actor actor,
        Action action,
        String ownerId);
}
