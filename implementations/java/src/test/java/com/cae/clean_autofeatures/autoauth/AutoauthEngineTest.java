package com.cae.clean_autofeatures.autoauth;

import com.cae.clean_autofeatures.autoauth.annotations.ResourceId;
import com.cae.clean_autofeatures.autoauth.annotations.ResourceOwnerId;
import com.cae.clean_autofeatures.autoauth.models.Action;
import com.cae.clean_autofeatures.autoauth.models.Role;
import com.cae.clean_autofeatures.autoauth.retrievers.OwnershipRetrievers;
import com.cae.clean_autofeatures.autoauth.retrievers.RoleRetriever;
import com.cae.clean_execution_context.Actor;
import com.cae.clean_execution_context.ExecutionContext;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;
import com.cae.clean_mapped_exceptions.specifics.NotAuthorizedMappedException;
import com.cae.clean_mapped_exceptions.specifics.NotFoundMappedException;
import com.cae.clean_ontology.BusinessEntity;
import com.cae.clean_ontology.UseCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.fail;

class AutoauthEngineTest {

    @Test
    void skipsTypesWithoutAnAuthorizationDeclaration() {
        var context = context(null);

        AutoauthEngine.SINGLETON.run(context, Object.class);

        assertEquals(List.of(), context.getInnerFlow().getAnnotations());
    }

    @Test
    void evaluatesTheSameInternalScopeRuleAgainstEachActor() {
        var engine = AutoauthEngine.SINGLETON;
        var allowed = context(new TestActor(List.of("enrollments.admin")), null);
        var denied = context(new TestActor(List.of("enrollments.sync", "suspended")), null);

        engine.run(allowed, SynchronizeEnrollments.class);
        assertThrows(NotAuthorizedMappedException.class, () -> engine.run(denied, SynchronizeEnrollments.class));

        assertOutcome("allowed", allowed);
        assertOutcome("denied", denied);
    }

    @ParameterizedTest
    @ValueSource(classes = {EdgeScopes.class, InvalidScopes.class, InvalidAction.class})
    void rejectsInvalidAuthorizationDeclarations(Class<?> useCaseType) {
        var context = context(null);

        assertThrows(InternalMappedException.class, () -> AutoauthEngine.SINGLETON.run(context, useCaseType));
        assertOutcome("failed", context);
    }

    @Test
    void requiresTheUseCaseClassContextAndActorWhenAuthorizing() {
        var engine = AutoauthEngine.SINGLETON;
        var context = context(null, null);

        assertThrows(InternalMappedException.class, () -> new AutoauthEngine(null));
        assertThrows(InternalMappedException.class, () -> new AutoauthConfiguration(null));
        assertThrows(InternalMappedException.class, () -> engine.run(context, null));
        assertThrows(InternalMappedException.class, () -> engine.run(null, SynchronizeEnrollments.class));
        assertThrows(InternalMappedException.class, () -> engine.run(context, SynchronizeEnrollments.class));
        assertOutcome("failed", context);
    }

    @Test
    void usesTheRetrieverConfiguredAfterTheEngineIsCreated() {
        var roles = new TestRoles(Map.of(), Map.of("user", roleOwnedBy("user")));
        var ownership = new OwnershipRetrievers().setDefaultRetriever(id -> List.of("user"));
        var configuration = new AutoauthConfiguration(ownership);
        var engine = new AutoauthEngine(configuration);
        var context = context(new UntypedInvitation("invitation-1"));

        assertThrows(InternalMappedException.class, () -> configuration.setRoleRetriever(null));
        assertSame(configuration, configuration.setRoleRetriever(roles));
        assertSame(OwnershipRetrievers.SINGLETON, AutoauthConfiguration.SINGLETON.ownershipRetrievers());

        engine.run(context, AcceptEnrollmentInvitation.class);

        assertOutcome("allowed", context);
    }

    @Test
    void usesDirectOwnerIdsWithoutLookingUpTheResource() {
        var actor = new TestActor(List.of());
        var context = context(actor, new InvitationOwners(List.of("company", 42, 43L), "invitation-1"));
        var roles = new TestRoles(Map.of(), Map.of("42", roleOwnedBy("42")));
        var ownership = new OwnershipRetrievers().setDefaultRetriever(id -> fail("Direct IDs take precedence"));

        engineWith(roles, ownership).run(context, AcceptEnrollmentInvitation.class);

        assertSame(actor, roles.actor);
        assertEquals("enrollment-invitations.accept", roles.action.getId());
        assertEquals(List.of(User.class.getName()), roles.action.getAffectedOwnerTypes());
        assertEquals(List.of("forbid:company", "forbid:42", "forbid:43", "allow:company", "allow:42"), roles.lookups);
        assertOutcome("allowed", context);
    }

    @Test
    void anApplicableDenialWinsBeforeAnyAllowLookup() {
        var roles = new TestRoles(Map.of("user", roleOwnedBy("user")), Map.of("company", roleOwnedBy("company")));
        var context = context(new InvitationOwners(List.of("company", "user"), "invitation-1"));
        var engine = engineWith(roles, new OwnershipRetrievers());

        assertThrows(NotAuthorizedMappedException.class, () -> engine.run(context, AcceptEnrollmentInvitation.class));

        assertEquals(List.of("forbid:company", "forbid:user"), roles.lookups);
        assertOutcome("denied", context);
    }

    @Test
    void rejectsAnAllowingRoleOwnedBySomeoneElse() {
        var roles = new TestRoles(Map.of(), Map.of("user", roleOwnedBy("different-user")));
        var context = context(new InvitationOwners(List.of("user"), "invitation-1"));
        var engine = engineWith(roles, new OwnershipRetrievers());

        assertThrows(NotAuthorizedMappedException.class, () -> engine.run(context, AcceptEnrollmentInvitation.class));
        assertOutcome("denied", context);
    }

    @Test
    void resolvesOwnersThroughTheDeclaredResourceTypeWhenDirectIdsAreAbsent() {
        var invitation = UUID.fromString("758cde1c-199f-4e0f-bb65-7d4c8eb4664a");
        var context = context(new TypedInvitation(null, invitation));
        var roles = new TestRoles(Map.of("company", roleOwnedBy("unrelated")), Map.of("user", roleOwnedBy("user")));
        var registry = new OwnershipRetrievers()
                .setDefaultRetriever(id -> fail("A type-specific retriever is registered"))
                .register(EnrollmentInvitation.class, id -> {
                    assertEquals(invitation.toString(), id);
                    return List.of("company", "user", "user");
                });

        engineWith(roles, registry).run(context, AcceptEnrollmentInvitation.class);

        assertEquals(List.of("forbid:company", "forbid:user", "allow:company", "allow:user"), roles.lookups);
        assertOutcome("allowed", context);
    }

    @Test
    void resolvesOwnersThroughTheDefaultRetrieverWhenTheResourceTypeIsOmitted() {
        var context = context(new UntypedInvitation("invitation-1"));
        var roles = new TestRoles(Map.of(), Map.of("user", roleOwnedBy("user")));
        var registry = new OwnershipRetrievers().setDefaultRetriever(id -> List.of("user"));

        engineWith(roles, registry).run(context, AcceptEnrollmentInvitation.class);

        assertOutcome("allowed", context);
    }

    @Test
    void reportsMissingRoleAndOwnershipRetrievers() {
        var engine = new AutoauthEngine(new AutoauthConfiguration(new OwnershipRetrievers()));
        var direct = context(new InvitationOwners(List.of("user"), "invitation-1"));
        var indirect = context(new UntypedInvitation("invitation-1"));

        assertThrows(InternalMappedException.class, () -> engine.run(direct, AcceptEnrollmentInvitation.class));
        assertThrows(InternalMappedException.class, () -> engine.run(indirect, AcceptEnrollmentInvitation.class));
        assertOutcome("failed", direct);
        assertOutcome("failed", indirect);
    }

    @ParameterizedTest
    @MethodSource("invalidInputs")
    void reportsMissingOrInvalidIdentifiers(Object input) {
        var context = context(input);

        assertThrows(InternalMappedException.class, () -> AutoauthEngine.SINGLETON.run(context, AcceptEnrollmentInvitation.class));
        assertOutcome("failed", context);
    }

    static Stream<Object> invalidInputs() {
        return Stream.of(null, new Object(), new UntypedInvitation(" "), new DuplicateResourceIds("a", "b"),
                new InvalidResourceType("a"), new StaticOwnerId(), new UnsupportedOwnerId(true));
    }

    @Test
    void reportsNotFoundWhenOwnershipLookupReturnsNoOwners() {
        var context = context(new UntypedInvitation("missing"));
        var registry = new OwnershipRetrievers().setDefaultRetriever(id -> List.of());

        assertThrows(NotFoundMappedException.class, () -> new AutoauthEngine(new AutoauthConfiguration(registry))
                .run(context, AcceptEnrollmentInvitation.class));
        assertOutcome("failed", context);
    }

    @ParameterizedTest
    @MethodSource("invalidLookupResults")
    void failsClosedWhenOwnershipLookupReturnsInvalidIds(List<String> ownerIds) {
        var context = context(new UntypedInvitation("invitation-1"));
        var registry = new OwnershipRetrievers().setDefaultRetriever(id -> ownerIds);

        assertThrows(InternalMappedException.class, () -> new AutoauthEngine(new AutoauthConfiguration(registry))
                .run(context, AcceptEnrollmentInvitation.class));
        assertOutcome("failed", context);
    }

    static Stream<List<String>> invalidLookupResults() {
        return Stream.of(null, List.of(" "), Arrays.asList("user", null));
    }

    @Test
    void recordsAndWrapsAnUnexpectedRetrieverFailure() {
        var context = context(new UntypedInvitation("invitation-1"));
        var cause = new IllegalStateException("ownership unavailable");
        var registry = new OwnershipRetrievers().setDefaultRetriever(id -> {
            throw cause;
        });

        var failure = assertThrows(InternalMappedException.class, () -> new AutoauthEngine(new AutoauthConfiguration(registry))
                .run(context, AcceptEnrollmentInvitation.class));

        assertSame(cause, failure.getCause());
        assertOutcome("failed", context);
    }

    private static AutoauthEngine engineWith(RoleRetriever roles, OwnershipRetrievers ownership) {
        return new AutoauthEngine(new AutoauthConfiguration(ownership).setRoleRetriever(roles));
    }

    private static ExecutionContext context(Object input) {
        return context(new TestActor(List.of()), input);
    }

    private static ExecutionContext context(Actor actor, Object input) {
        var context = ExecutionContext.of("request", actor);
        context.startInnerFlowAsLocal("workflow", input);
        return context;
    }

    private static void assertOutcome(String outcome, ExecutionContext context) {
        assertEquals(List.of("autoauth: " + outcome), context.getInnerFlow().getAnnotations());
    }

    private static Role roleOwnedBy(String ownerId) {
        var role = new Role();
        role.setOwnerId(ownerId);
        return role;
    }

    @UseCase(boundary = UseCase.Boundary.INTERNAL, authorization = UseCase.Authorization.SCOPES,
            requirement = "(enrollments.sync || enrollments.admin) && !suspended")
    private static class SynchronizeEnrollments {}

    @UseCase(boundary = UseCase.Boundary.EDGE, authorization = UseCase.Authorization.SCOPES,
            requirement = "enrollments.sync")
    private static class EdgeScopes {}

    @UseCase(boundary = UseCase.Boundary.INTERNAL, authorization = UseCase.Authorization.SCOPES,
            requirement = "enrollments.sync &&")
    private static class InvalidScopes {}

    @UseCase(boundary = UseCase.Boundary.EDGE, authorization = UseCase.Authorization.RBAC, requirement = " ")
    private static class InvalidAction {}

    @UseCase(boundary = UseCase.Boundary.EDGE, authorization = UseCase.Authorization.RBAC,
            requirement = "enrollment-invitations.accept", affectedOwnerTypes = User.class)
    private static class AcceptEnrollmentInvitation {}

    @BusinessEntity
    private record EnrollmentInvitation(String id) {}

    @BusinessEntity(roles = BusinessEntity.Role.OWNER)
    private record User(String id) {}

    private record InvitationOwners(@ResourceOwnerId List<?> ownerIds, @ResourceId String invitationId) {}

    private record TypedInvitation(
            @ResourceOwnerId String ownerId, @ResourceId(resourceType = EnrollmentInvitation.class) UUID invitationId) {}

    private record UntypedInvitation(@ResourceId String invitationId) {}

    private record DuplicateResourceIds(@ResourceId String first, @ResourceId String second) {}

    private record InvalidResourceType(@ResourceId(resourceType = String.class) String resourceId) {}

    private record UnsupportedOwnerId(@ResourceOwnerId boolean ownerId) {}

    private static class StaticOwnerId {
        @ResourceOwnerId
        static final String OWNER_ID = "shared";
    }

    private record TestActor(List<String> scopes) implements Actor {
        @Override
        public String getId() {
            return "actor";
        }

        @Override
        public List<String> getScopes() {
            return this.scopes;
        }
    }

    private static final class TestRoles implements RoleRetriever {

        private final Map<String, Role> forbidding;
        private final Map<String, Role> allowing;
        private final List<String> lookups = new ArrayList<>();
        private Actor actor;
        private Action action;

        private TestRoles(Map<String, Role> forbidding, Map<String, Role> allowing) {
            this.forbidding = forbidding;
            this.allowing = allowing;
        }

        @Override
        public Optional<Role> findForbiddingRole(
            Actor actor,
            Action action,
            String ownerId) {
            this.lookups.add("forbid:" + ownerId);
            return Optional.ofNullable(this.forbidding.get(ownerId));
        }

        @Override
        public Optional<Role> findAllowingRole(
            Actor actor,
            Action action,
            String ownerId) {
            this.actor = actor;
            this.action = action;
            this.lookups.add("allow:" + ownerId);
            return Optional.ofNullable(this.allowing.get(ownerId));
        }
    }
}
