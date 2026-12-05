package com.cae.clean_autofeatures.autoauth;

import com.cae.clean_autofeatures.autoauth.retrievers.OwnershipRetrievers;
import com.cae.clean_autofeatures.autoauth.retrievers.RoleRetriever;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;

import java.util.Optional;

/** Holds the retrievers used for role-based authorization. */
public final class AutoauthConfiguration {

    /** Configuration used by the shared Autoauth engine. */
    public static final AutoauthConfiguration SINGLETON = new AutoauthConfiguration(OwnershipRetrievers.SINGLETON);

    private final OwnershipRetrievers ownershipRetrievers;
    private volatile RoleRetriever roleRetriever;

    /**
     * Creates a configuration using the supplied ownership registry.
     * @param ownershipRetrievers the registry for resource ownership lookups
     * @throws InternalMappedException if the ownership registry is null
     */
    public AutoauthConfiguration(OwnershipRetrievers ownershipRetrievers) {
        this.ownershipRetrievers = Optional.ofNullable(ownershipRetrievers)
                .orElseThrow(() -> new InternalMappedException("Autoauth requires an ownership retriever registry"));
    }

    /**
     * Supplies the application's role retriever for subsequent authorizations.
     * @param retriever the application's role retriever
     * @return this configuration
     * @throws InternalMappedException if the retriever is null
     */
    public AutoauthConfiguration setRoleRetriever(RoleRetriever retriever) {
        this.roleRetriever = Optional.ofNullable(retriever)
                .orElseThrow(() -> new InternalMappedException("Autoauth requires a role retriever"));
        return this;
    }

    Optional<RoleRetriever> roleRetriever() {
        return Optional.ofNullable(this.roleRetriever);
    }

    OwnershipRetrievers ownershipRetrievers() {
        return this.ownershipRetrievers;
    }
}
