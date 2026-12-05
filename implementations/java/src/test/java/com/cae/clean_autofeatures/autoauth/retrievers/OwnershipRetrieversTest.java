package com.cae.clean_autofeatures.autoauth.retrievers;

import com.cae.clean_autofeatures.autoauth.annotations.ResourceId;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;
import com.cae.clean_ontology.BusinessEntity;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OwnershipRetrieversTest {

    @Test
    void registersAndResolvesDistinctResourceTypes() {
        var registry = new OwnershipRetrievers();
        OwnershipRetriever invitations = id -> List.of("company-for-" + id, "user-for-" + id);
        OwnershipRetriever enrollments = id -> List.of("company-for-" + id);

        assertSame(registry, registry.register(EnrollmentInvitation.class, invitations)
                .register(Enrollment.class, enrollments));

        assertSame(invitations, registry.findFor(EnrollmentInvitation.class).orElseThrow());
        assertSame(enrollments, registry.findFor(Enrollment.class).orElseThrow());
        assertEquals(List.of("company-for-42", "user-for-42"),
                registry.findFor(EnrollmentInvitation.class).orElseThrow().findOwnersFor("42"));
    }

    @Test
    void replacesTheRetrieverForTheSameType() {
        var registry = new OwnershipRetrievers().register(Enrollment.class, id -> List.of("old"));
        OwnershipRetriever replacement = id -> List.of("new");

        registry.register(Enrollment.class, replacement);

        assertSame(replacement, registry.findFor(Enrollment.class).orElseThrow());
    }

    @Test
    void returnsEmptyWhenNoRetrieverIsRegistered() {
        var registry = new OwnershipRetrievers();

        assertTrue(registry.findFor(Enrollment.class).isEmpty());
        assertTrue(registry.findFor(null).isEmpty());
    }

    @Test
    void usesTheDefaultWhenTheResourceIdOmitsItsType() throws NoSuchFieldException {
        var registry = new OwnershipRetrievers();
        OwnershipRetriever fallback = id -> List.of("owner");
        var field = UntypedInput.class.getDeclaredField("resourceId");
        var resourceType = field.getDeclaredAnnotation(ResourceId.class).resourceType();

        assertSame(registry, registry.setDefaultRetriever(fallback));
        assertSame(fallback, registry.findFor(resourceType).orElseThrow());
        assertSame(fallback, registry.findFor(null).orElseThrow());
    }

    @Test
    void prefersTheRegisteredRetrieverAndFallsBackForUnregisteredTypes() {
        OwnershipRetriever fallback = id -> List.of("default-owner");
        OwnershipRetriever specific = id -> List.of("enrollment-owner");
        var registry = new OwnershipRetrievers()
                .setDefaultRetriever(fallback)
                .register(Enrollment.class, specific);

        assertSame(specific, registry.findFor(Enrollment.class).orElseThrow());
        assertSame(fallback, registry.findFor(EnrollmentInvitation.class).orElseThrow());
    }

    @Test
    void alsoRegistersAnOwnerAsAResource() {
        OwnershipRetriever retriever = id -> List.of(id);
        var registry = new OwnershipRetrievers().register(Company.class, retriever);

        assertSame(retriever, registry.findFor(Company.class).orElseThrow());
    }

    @Test
    void requiresABusinessEntityAndARetriever() {
        var registry = new OwnershipRetrievers();
        OwnershipRetriever retriever = id -> List.of(id);

        assertThrows(InternalMappedException.class, () -> registry.register(Object.class, retriever));
        assertThrows(InternalMappedException.class, () -> registry.register(null, retriever));
        assertThrows(InternalMappedException.class, () -> registry.register(Enrollment.class, null));
        assertThrows(InternalMappedException.class, () -> registry.setDefaultRetriever(null));
    }

    private record UntypedInput(@ResourceId String resourceId) {}

    @BusinessEntity
    private record EnrollmentInvitation(String id) {}

    @BusinessEntity(roles = BusinessEntity.Role.RESOURCE)
    private record Enrollment(String id) {}

    @BusinessEntity(roles = BusinessEntity.Role.OWNER)
    private record Company(String id) {}
}
