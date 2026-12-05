package com.cae.clean_autofeatures.autoauth.retrievers;

import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;
import com.cae.clean_ontology.BusinessEntities;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Registers the retriever that resolves owner IDs for each resource type. */
public class OwnershipRetrievers {

    /** Shared registry for Autoauth integrations. */
    public static final OwnershipRetrievers SINGLETON = new OwnershipRetrievers();

    private final Map<Class<?>, OwnershipRetriever> retrievers = new ConcurrentHashMap<>();
    private volatile OwnershipRetriever defaultRetriever;

    /** Creates an empty ownership retriever registry. */
    public OwnershipRetrievers() {}

    /**
     * Sets the fallback for resource IDs with no type or no matching registration.
     * @param retriever the fallback retriever
     * @return this registry for further configuration
     * @throws InternalMappedException if the retriever is null
     */
    public OwnershipRetrievers setDefaultRetriever(OwnershipRetriever retriever) {
        this.defaultRetriever = requireRetriever(retriever);
        return this;
    }

    /**
     * Registers or replaces the retriever for a resource type.
     * @param resourceType the business entity type identified by the resource ID
     * @param retriever the retriever for that exact type
     * @return this registry for further registration
     * @throws InternalMappedException if the type is not a business entity or either argument is null
     */
    public OwnershipRetrievers register(Class<?> resourceType, OwnershipRetriever retriever) {
        var type = Optional.ofNullable(resourceType)
                .filter(BusinessEntities::isResource)
                .orElseThrow(() -> new InternalMappedException("Autoauth requires a resource type declaring @BusinessEntity"));
        this.retrievers.put(type, requireRetriever(retriever));
        return this;
    }

    /**
     * Looks up a retriever by the exact resource type, falling back to the configured default.
     * @param resourceType the declared resource type, or {@link Void} or null when unspecified
     * @return the matching retriever or the default, empty when neither is configured
     */
    public Optional<OwnershipRetriever> findFor(Class<?> resourceType) {
        return Optional.ofNullable(resourceType)
                .map(this.retrievers::get)
                .or(() -> Optional.ofNullable(this.defaultRetriever));
    }

    private static OwnershipRetriever requireRetriever(OwnershipRetriever retriever) {
        return Optional.ofNullable(retriever)
                .orElseThrow(() -> new InternalMappedException("Autoauth requires an ownership retriever"));
    }
}
