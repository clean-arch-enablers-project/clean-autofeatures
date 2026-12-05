package com.cae.clean_autofeatures.autoauth;

import com.cae.clean_ontology.BusinessEntity;
import com.cae.clean_ontology.UseCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ActionConverterTest {

    @Test
    void convertsTheDeclaredActionAndOwnerTypes() {
        var action = ActionConverter.convert(ViewInvitation.class).orElseThrow();

        assertEquals("enrollment-invitations.view", action.getId());
        assertEquals("ViewInvitation", action.getName());
        assertTrue(action.isReadonly());
        assertEquals(List.of(Company.class.getName(), User.class.getName()), action.getAffectedOwnerTypes());
    }

    @ParameterizedTest
    @ValueSource(classes = {CreateInvitation.class, UnspecifiedOperation.class})
    void marksOnlyExplicitReadOperationsAsReadOnly(Class<?> useCaseType) {
        var action = ActionConverter.convert(useCaseType).orElseThrow();

        assertFalse(action.isReadonly());
        assertEquals(List.of(), action.getAffectedOwnerTypes());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(classes = {Object.class, ScopeBased.class, InternalRbac.class, BlankActionId.class, InvalidOwner.class})
    void returnsEmptyForInvalidActionDeclarations(Class<?> useCaseType) {
        assertTrue(ActionConverter.convert(useCaseType).isEmpty());
    }

    @BusinessEntity(roles = BusinessEntity.Role.OWNER)
    private record Company(String id) {}

    @BusinessEntity(roles = {BusinessEntity.Role.ACTOR, BusinessEntity.Role.OWNER})
    private record User(String id) {}

    @UseCase(boundary = UseCase.Boundary.EDGE, authorization = UseCase.Authorization.RBAC,
            requirement = "enrollment-invitations.view", affectedOwnerTypes = {Company.class, User.class},
            operationType = UseCase.OperationType.READ)
    private static class ViewInvitation {}

    @UseCase(boundary = UseCase.Boundary.EDGE, authorization = UseCase.Authorization.RBAC,
            requirement = "enrollment-invitations.create", operationType = UseCase.OperationType.MANIPULATION)
    private static class CreateInvitation {}

    @UseCase(boundary = UseCase.Boundary.EDGE, authorization = UseCase.Authorization.RBAC,
            requirement = "enrollment-invitations.accept")
    private static class UnspecifiedOperation {}

    @UseCase(boundary = UseCase.Boundary.EDGE, authorization = UseCase.Authorization.SCOPES,
            requirement = "invitations.read && !suspended")
    private static class ScopeBased {}

    @UseCase(boundary = UseCase.Boundary.INTERNAL, authorization = UseCase.Authorization.RBAC,
            requirement = "enrollment-invitations.sync")
    private static class InternalRbac {}

    @UseCase(boundary = UseCase.Boundary.EDGE, authorization = UseCase.Authorization.RBAC, requirement = " ")
    private static class BlankActionId {}

    @UseCase(boundary = UseCase.Boundary.EDGE, authorization = UseCase.Authorization.RBAC,
            requirement = "enrollment-invitations.delete", affectedOwnerTypes = String.class)
    private static class InvalidOwner {}
}
