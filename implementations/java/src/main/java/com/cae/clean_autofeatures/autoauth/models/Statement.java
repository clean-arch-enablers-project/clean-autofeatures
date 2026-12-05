package com.cae.clean_autofeatures.autoauth.models;

import java.util.List;

/** An explicit allow or deny decision for a list of actions. */
public class Statement {

    private String id;
    private boolean allows;
    private List<Action> actions;

    /** Creates an empty statement. */
    public Statement() {}

    /** {@return the statement identifier} */
    public String getId() {
        return this.id;
    }

    /**
     * Sets the statement identifier.
     * @param id the statement identifier
     */
    public void setId(String id) {
        this.id = id;
    }

    /** {@return whether the statement allows its actions} */
    public boolean isAllows() {
        return this.allows;
    }

    /**
     * Specifies whether the statement allows its actions.
     * @param allows whether the statement allows its actions
     */
    public void setAllows(boolean allows) {
        this.allows = allows;
    }

    /** {@return the actions covered by this statement} */
    public List<Action> getActions() {
        return this.actions;
    }

    /**
     * Sets the actions covered by this statement.
     * @param actions the actions covered by this statement
     */
    public void setActions(List<Action> actions) {
        this.actions = actions;
    }
}
