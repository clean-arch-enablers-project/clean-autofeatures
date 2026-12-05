package com.cae.clean_autofeatures.autoauth.retrievers;

import java.util.List;

/** Resolves owner IDs for a resource using application data. */
@FunctionalInterface
public interface OwnershipRetriever {

    /**
     * Finds the owners of a resource.
     * @param resourceId the identifier of the resource
     * @return a non-null list of owner IDs, empty when ownership cannot be found
     */
    List<String> findOwnersFor(String resourceId);

}
