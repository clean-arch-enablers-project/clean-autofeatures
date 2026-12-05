package com.cae.clean_autofeatures.autoauth.models;

import java.util.List;

/** An action a policy statement can allow or forbid. */
public class Action {

    private String id;
    private String name;
    private boolean readonly;
    private List<String> affectedOwnerTypes;

    /** Creates an empty action. */
    public Action() {}

    /** {@return the action identifier} */
    public String getId() {
        return this.id;
    }

    /**
     * Sets the action identifier.
     * @param id the action identifier
     */
    public void setId(String id) {
        this.id = id;
    }

    /** {@return the action name} */
    public String getName() {
        return this.name;
    }

    /**
     * Sets the action name.
     * @param name the action name
     */
    public void setName(String name) {
        this.name = name;
    }

    /** {@return whether the action only reads information} */
    public boolean isReadonly() {
        return this.readonly;
    }

    /**
     * Specifies whether the action only reads information.
     * @param readonly whether the action only reads information
     */
    public void setReadonly(boolean readonly) {
        this.readonly = readonly;
    }

    /** {@return the names of the owner types affected by the action} */
    public List<String> getAffectedOwnerTypes() {
        return this.affectedOwnerTypes;
    }

    /**
     * Sets the names of the owner types affected by the action.
     * @param affectedOwnerTypes the names of the owner types affected by the action
     */
    public void setAffectedOwnerTypes(List<String> affectedOwnerTypes) {
        this.affectedOwnerTypes = affectedOwnerTypes;
    }
}
