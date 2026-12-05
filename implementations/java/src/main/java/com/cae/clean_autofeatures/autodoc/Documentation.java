package com.cae.clean_autofeatures.autodoc;

import com.cae.clean_ontology.BusinessEntity;
import com.cae.clean_ontology.OntologyRole;
import com.cae.clean_ontology.Port;
import com.cae.clean_ontology.UseCase;

import java.util.List;

/** A catalog entry for one top-level ontology role. */
public sealed interface Documentation {

    /** {@return the top-level ontology role documented by this entry} */
    OntologyRole role();

    /** {@return the Java type and members documented by this entry} */
    ComponentDocumentation component();

    /**
     * Documents a Java type and its declared members.
     * @param qualifiedName the canonical Java name, or the binary name if the type has no canonical name
     * @param fields the declared fields, including private and static fields
     * @param methods the declared methods, including private and static methods
     * @param note the developer note, or {@code null} when absent
     */
    record ComponentDocumentation(
        String qualifiedName,
        List<FieldDocumentation> fields,
        List<MethodDocumentation> methods,
        String note) {

        /** Creates documentation with immutable member lists. */
        public ComponentDocumentation {
            fields = List.copyOf(fields);
            methods = List.copyOf(methods);
        }
    }

    /**
     * Documents a declared field.
     * @param name the field name
     * @param type the Java type name, including generic arguments when present
     * @param modifiers the Java modifiers, or an empty string if there are none
     * @param note the developer note, or {@code null} when absent
     */
    record FieldDocumentation(
        String name,
        String type,
        String modifiers,
        String note) {}

    /**
     * Documents one declared method signature.
     * @param name the method name
     * @param returnType the Java return type name, including generic arguments when present
     * @param modifiers the Java modifiers, or an empty string if there are none
     * @param parameters the parameters in declaration order
     * @param varArgs whether the last parameter accepts a variable number of arguments
     * @param exceptionTypes the Java type names declared in the throws clause
     * @param note the developer note, or {@code null} when absent
     */
    record MethodDocumentation(
        String name,
        String returnType,
        String modifiers,
        List<ParameterDocumentation> parameters,
        boolean varArgs,
        List<String> exceptionTypes,
        String note) {

        /** Creates documentation with immutable parameter and exception lists. */
        public MethodDocumentation {
            parameters = List.copyOf(parameters);
            exceptionTypes = List.copyOf(exceptionTypes);
        }
    }

    /**
     * Documents a parameter of a method.
     * @param name the declared name when available, or a positional name such as {@code arg0}
     * @param type the Java type name, including generic arguments when present
     * @param namePresent whether the compiled class preserves the declared name
     * @param note the developer note, or {@code null} when absent
     */
    record ParameterDocumentation(
        String name,
        String type,
        boolean namePresent,
        String note) {}

    /**
     * Documents a business entity.
     * @param component the documented Java type and members
     * @param canonicalNames the entity's declared canonical names
     * @param businessRoles the roles it plays, including the implicit resource role
     */
    record BusinessEntityDocumentation(
        ComponentDocumentation component,
        List<String> canonicalNames,
        List<BusinessEntity.Role> businessRoles) implements Documentation {

        /** Creates documentation with immutable name and role lists. */
        public BusinessEntityDocumentation {
            canonicalNames = List.copyOf(canonicalNames);
            businessRoles = List.copyOf(businessRoles);
        }

        @Override
        public OntologyRole role() {
            return OntologyRole.BUSINESS_ENTITY;
        }
    }

    /**
     * Documents the authorization and impact declared by a use case.
     * @param component the documented Java type and members
     * @param boundary the audience for the use case
     * @param authorization the declared authorization strategy
     * @param requirement the scope expression or action identifier
     * @param operationType the declared kind of operation
     * @param affectedOwnerTypes the binary names of the affected owner types
     */
    record UseCaseDocumentation(
        ComponentDocumentation component,
        UseCase.Boundary boundary,
        UseCase.Authorization authorization,
        String requirement,
        UseCase.OperationType operationType,
        List<String> affectedOwnerTypes) implements Documentation {

        /** Creates documentation with an immutable list of affected owner types. */
        public UseCaseDocumentation {
            affectedOwnerTypes = List.copyOf(affectedOwnerTypes);
        }

        @Override
        public OntologyRole role() {
            return OntologyRole.USE_CASE;
        }
    }

    /**
     * Documents a dependency contract.
     * @param component the documented Java type and members
     * @param necessityType the kind of dependency the use case needs
     */
    record PortDocumentation(ComponentDocumentation component, Port.NecessityType necessityType) implements Documentation {

        @Override
        public OntologyRole role() {
            return OntologyRole.PORT;
        }
    }

    /**
     * Documents an inbound dependency.
     * @param component the documented Java type and members
     */
    record InboundDependencyDocumentation(ComponentDocumentation component) implements Documentation {

        @Override
        public OntologyRole role() {
            return OntologyRole.INBOUND_DEPENDENCY;
        }
    }

    /**
     * Documents an outbound dependency.
     * @param component the documented Java type and members
     */
    record OutboundDependencyDocumentation(ComponentDocumentation component) implements Documentation {

        @Override
        public OntologyRole role() {
            return OntologyRole.OUTBOUND_DEPENDENCY;
        }
    }
}
