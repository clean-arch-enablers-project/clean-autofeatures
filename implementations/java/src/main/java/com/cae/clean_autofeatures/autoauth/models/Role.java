package com.cae.clean_autofeatures.autoauth.models;

/** A policy assigned within one ownership boundary. */
public class Role {

    private String id;
    private String name;
    private String description;
    private Policy policy;
    private String ownerId;

    /** Creates an empty role. */
    public Role() {}

    /** {@return the role identifier} */
    public String getId() {
        return this.id;
    }

    /**
     * Sets the role identifier.
     * @param id the role identifier
     */
    public void setId(String id) {
        this.id = id;
    }

    /** {@return the role name} */
    public String getName() {
        return this.name;
    }

    /**
     * Sets the role name.
     * @param name the role name
     */
    public void setName(String name) {
        this.name = name;
    }

    /** {@return the role description} */
    public String getDescription() {
        return this.description;
    }

    /**
     * Sets the role description.
     * @param description the role description
     */
    public void setDescription(String description) {
        this.description = description;
    }

    /** {@return the policy associated with the role} */
    public Policy getPolicy() {
        return this.policy;
    }

    /**
     * Sets the policy associated with the role.
     * @param policy the policy associated with the role
     */
    public void setPolicy(Policy policy) {
        this.policy = policy;
    }

    /** {@return the ID of the owner of this role} */
    public String getOwnerId() {
        return this.ownerId;
    }

    /**
     * Sets the ID of the owner of this role.
     * @param ownerId the ID of the owner of this role
     */
    public void setOwnerId(String ownerId) {
        this.ownerId = ownerId;
    }
}
