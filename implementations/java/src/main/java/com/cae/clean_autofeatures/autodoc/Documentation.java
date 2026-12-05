package com.cae.clean_autofeatures.autodoc;

import com.cae.clean_autofeatures.autocache.AutocacheEvictionTypes;
import com.cae.clean_ontology.BusinessEntity;
import com.cae.clean_ontology.OntologyRole;
import com.cae.clean_ontology.Port;
import com.cae.clean_ontology.UseCase;

import java.util.List;
import java.util.concurrent.TimeUnit;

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
     * @param methods the public methods of a use case or port, or the declared methods of another role
     * @param note the developer note, or {@code null} when absent
     * @param cache the cache settings declared on the type, or {@code null} when absent
     */
    record ComponentDocumentation(
        String qualifiedName,
        List<FieldDocumentation> fields,
        List<MethodDocumentation> methods,
        String note,
        CacheDocumentation cache) {

        /** Creates documentation with immutable member lists. */
        public ComponentDocumentation {
            fields = List.copyOf(fields);
            methods = List.copyOf(methods);
        }

        /**
         * Creates component documentation without a cache declaration.
         * @param qualifiedName the qualified Java name
         * @param fields the declared fields
         * @param methods the declared methods
         * @param note the developer note, or {@code null} when absent
         */
        public ComponentDocumentation(
            String qualifiedName,
            List<FieldDocumentation> fields,
            List<MethodDocumentation> methods,
            String note) {
            this(qualifiedName, fields, methods, note, null);
        }
    }

    /**
     * Documents a declared field.
     * @param name the field name
     * @param type the Java type name, including generic arguments when present
     * @param modifiers the Java modifier names, or an empty list if there are none
     * @param note the developer note, or {@code null} when absent
     * @param constraints the fully qualified names of built-in Autoverify annotations declared on the field
     */
    record FieldDocumentation(
        String name,
        String type,
        List<String> modifiers,
        String note,
        List<String> constraints) {

        /** Creates documentation with immutable modifier and constraint lists. */
        public FieldDocumentation {
            modifiers = List.copyOf(modifiers);
            constraints = List.copyOf(constraints);
        }

        /**
         * Creates field documentation without constraint metadata.
         * @param name the field name
         * @param type the Java type name
         * @param modifiers the Java modifiers
         * @param note the developer note, or {@code null} when absent
         */
        public FieldDocumentation(
            String name,
            String type,
            List<String> modifiers,
            String note) {
            this(name, type, modifiers, note, List.of());
        }
    }

    /**
     * Documents one Java method signature.
     * @param name the method name
     * @param returnType the Java return type name, including generic arguments when present
     * @param modifiers the Java modifier names, or an empty list if there are none
     * @param parameters the parameters in declaration order
     * @param varArgs whether the last parameter accepts a variable number of arguments
     * @param exceptionTypes the Java type names declared in the throws clause
     * @param note the developer note, or {@code null} when absent
     * @param returnModels the structured types referenced by the return type and their nested validation models
     * @param cache the cache settings declared on the method, or {@code null} when absent
     */
    record MethodDocumentation(
        String name,
        String returnType,
        List<String> modifiers,
        List<ParameterDocumentation> parameters,
        boolean varArgs,
        List<String> exceptionTypes,
        String note,
        List<ModelDocumentation> returnModels,
        CacheDocumentation cache) {

        /** Creates documentation with immutable modifier, parameter, exception, and model lists. */
        public MethodDocumentation {
            modifiers = List.copyOf(modifiers);
            parameters = List.copyOf(parameters);
            exceptionTypes = List.copyOf(exceptionTypes);
            returnModels = List.copyOf(returnModels);
        }

        /**
         * Creates method documentation without result model or cache metadata.
         * @param name the method name
         * @param returnType the Java return type name
         * @param modifiers the Java modifiers
         * @param parameters the parameters in declaration order
         * @param varArgs whether the last parameter is variable-arity
         * @param exceptionTypes the types declared in the throws clause
         * @param note the developer note, or {@code null} when absent
         */
        public MethodDocumentation(
            String name,
            String returnType,
            List<String> modifiers,
            List<ParameterDocumentation> parameters,
            boolean varArgs,
            List<String> exceptionTypes,
            String note) {
            this(name, returnType, modifiers, parameters, varArgs, exceptionTypes, note, List.of(), null);
        }
    }

    /**
     * Documents a parameter of a method.
     * @param name the declared name when available, or a positional name such as {@code arg0}
     * @param type the Java type name, including generic arguments when present
     * @param namePresent whether the compiled class preserves the declared name
     * @param note the developer note, or {@code null} when absent
     * @param models the structured types referenced by the parameter type and their nested validation models
     * @param cacheKey {@code true} for a parameter marked with {@code @AutocacheKey} on a public use case or
     * port method, or {@code null} when the marker is absent
     */
    record ParameterDocumentation(
        String name,
        String type,
        boolean namePresent,
        String note,
        List<ModelDocumentation> models,
        Boolean cacheKey) {

        /** Creates documentation with an immutable model list. */
        public ParameterDocumentation {
            models = List.copyOf(models);
        }

        /**
         * Creates parameter documentation without model or cache-key metadata.
         * @param name the parameter name
         * @param type the Java type name
         * @param namePresent whether the compiled class preserves the declared name
         * @param note the developer note, or {@code null} when absent
         */
        public ParameterDocumentation(
            String name,
            String type,
            boolean namePresent,
            String note) {
            this(name, type, namePresent, note, List.of(), null);
        }
    }

    /**
     * Documents a structured input or output type used in a method signature.
     * @param qualifiedName the binary Java name identifying the model in the signature
     * @param fields the instance fields declared by the model and its application superclasses
     */
    record ModelDocumentation(String qualifiedName, List<FieldDocumentation> fields) {

        /** Creates documentation with an immutable field list. */
        public ModelDocumentation {
            fields = List.copyOf(fields);
        }
    }

    /**
     * Documents declared {@code @Autocache} settings, including annotation defaults.
     * @param ttl the lifetime of a cached result
     * @param ttlTimeUnit the unit of the cached result lifetime
     * @param ttlBasedCleanupFrequency the interval between expiration checks
     * @param ttlBasedCleanupFrequencyTimeUnit the unit of the expiration check interval
     * @param size the configured cache capacity in entries
     * @param evictionType the strategy for choosing entries to evict
     * @param evictionBasedCleanupFrequency the capacity check interval for backends that check periodically
     * @param evictionBasedCleanupFrequencyTimeUnit the unit of the capacity check interval
     */
    record CacheDocumentation(
        int ttl,
        TimeUnit ttlTimeUnit,
        int ttlBasedCleanupFrequency,
        TimeUnit ttlBasedCleanupFrequencyTimeUnit,
        int size,
        AutocacheEvictionTypes evictionType,
        int evictionBasedCleanupFrequency,
        TimeUnit evictionBasedCleanupFrequencyTimeUnit) {}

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
