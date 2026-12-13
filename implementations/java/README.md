<p align="center">CAE Implementation</p>

---

<br>

### Clean Autofeatures for Java

Use Clean Autofeatures on Java 25 to validate workflow inputs, apply declared retries and caching, and report completed work through logs, metrics, and notifications. The [concept guide](../../concept/README.md#four-participation-phases) describes when each autofeature participates.

Maven brings in Clean Execution Context, Clean Initializers, Clean Trier, and Clean Ontology automatically with this artifact. It also brings in Clean Mapped Exceptions and Gson, which handles Autodoc JSON.

<br>

#### Add to your Java application

Add this dependency to the `<dependencies>` section of your application's `pom.xml`.

```xml
<dependency>
    <groupId>com.clean-arch-enablers</groupId>
    <artifactId>clean-autofeatures</artifactId>
    <version>1.0.0-RC7</version>
</dependency>
```

<br>

#### Integrate with a workflow

A workflow integration owns the execution context and calls the autofeatures selected for each [participation phase](../../concept/README.md#four-participation-phases). A template method or a framework adapter can serve as that integration. Application code declares constraints and policies and supplies integrations such as writers or cache backends.

| Phase | Java components and responsibilities |
| --- | --- |
| Before execution | Run Autoverify (`PRE_EXEC`) against the started context, then call `AutoauthEngine.run(context, useCaseType)` with the class declaring the use case. Perform both checks before running business logic or looking up cached results. |
| During execution | Resolve cache keys from the current flow or step with Autocache. Convert declared retry policies and register them with Trier around the operation. |
| After execution | Complete the flow and its steps, then pass the context to Autolog, Autometrics, or Autonotify as configured. These engines report `POST_EXEC`. |
| During delivery | Run `AutodocEngine.scanByRole()` against the selected build outputs to catalog their ontology declarations. |

Use `ExecutionContextBasedAutofeature.getPhase()` to determine when to call `run(ExecutionContext)` on a context-based engine. The shared `SINGLETON` engines use the corresponding shared configurations. To isolate settings or writers, construct a configuration and pass it to the engine.

The inner flow records one local workflow execution. Start it on the context, for example with `startInnerFlowAsLocal(...)`, before calling the pre-execution engines. Complete it before calling the post-execution engines. A missing inner flow raises `InternalMappedException` in Autoverify, Autolog, Autometrics, and Autonotify, and in Autoauth when it checks a protected use case.

The three post-execution engines capture their output before handing it to their writers. Use `setAsync(false)` for delivery on the calling thread or `setExecutor(executor)` with asynchronous delivery for an application-owned executor. The default executors use bounded queues and run the task on the caller when the pool and queue are full.

<br>

#### Autoverify

`AutoverifyEngine` checks [declared input constraints](../../concept/README.md#autoverify) on the started inner flow's recorded input. It annotates the flow with `autoverify: passed`, `autoverify: rejected`, or `autoverify: failed` when verification runs. An inner flow without a recorded input skips verification.

| Java API | Purpose |
| --- | --- |
| `@NotNull` | Require a field value. Combine it with other constraints to require a value that also satisfies those constraints. |
| `@NotEmpty` | Require supplied text or a collection to have at least one character or item. |
| `@NotBlank` | Require supplied text to contain a non-whitespace character. |
| `@Valid` | Verify declared constraints on a nested input object or on each non-null item in a collection. |
| `AutoverifyConfiguration.SINGLETON`, `new AutoverifyConfiguration()` | Use the shared settings or create separate settings with the four built-in verifiers. |
| `setVerificationMode(VerificationMode)`, `getVerificationMode()` | Use the default `EAGER` mode to throw the first failure, or choose `FULL` to report all detected problems together. |
| `registerVerifier(Class<A>, FieldVerifier<A>)` | Associate a runtime field annotation with a verification strategy. Registering it again replaces the strategy in place. |
| `FieldVerifier<A>.verify(...)`, `verifyDeclaration(...)` | Validate an annotated value and optionally check its declaration before the value is read. |
| `AutoverifyEngine.SINGLETON`, `new AutoverifyEngine(AutoverifyConfiguration)` | Use shared or separate settings. Call `run(context)` to verify the inner flow synchronously. |
| `new InputVerifier(List<Registration<?>>)`, `new InputVerifier(List<Registration<?>>, VerificationMode)` | Verify a model directly with explicitly supplied annotation and verifier pairs. Call `verify(input)`. |

The caller records any verification failure on the flow and decides how to surface it. A value that violates a constraint produces an `InputMappedException`. An invalid declaration or failure in the verifier produces an `InternalMappedException`. In full mode, the aggregate includes each failing field's path and reason. The original failures are available through `getSuppressed()`.

```java
import com.cae.clean_autofeatures.autoverify.AutoverifyConfiguration;
import com.cae.clean_autofeatures.autoverify.AutoverifyEngine;
import com.cae.clean_autofeatures.autoverify.VerificationMode;
import com.cae.clean_autofeatures.autoverify.annotations.NotBlank;
import com.cae.clean_autofeatures.autoverify.annotations.NotEmpty;
import com.cae.clean_autofeatures.autoverify.annotations.NotNull;
import com.cae.clean_autofeatures.autoverify.annotations.Valid;
import com.cae.clean_execution_context.ExecutionContext;
import com.cae.clean_mapped_exceptions.MappedException;
import java.util.List;

record Variant(@NotNull @NotBlank String sku) {}
record CreateProduct(
        @NotNull @NotBlank String name,
        @NotNull @NotEmpty @Valid List<Variant> variants) {}

void main() {
    var verifier = new AutoverifyEngine(new AutoverifyConfiguration()
            .setVerificationMode(VerificationMode.FULL));
    var context = ExecutionContext.of("request-42");
    var input = new CreateProduct("Notebook", List.of(new Variant("NB-1")));
    var flow = context.startInnerFlowAsInbound("create-product", input);

    try {
        verifier.run(context);
        flow.complete("product-1");
    } catch (MappedException failure) {
        flow.complete(failure);
        throw failure;
    }
}
```

For a workflow with separate method parameters, record them in an input class or record with the relevant field constraints.

##### Register a custom constraint

A custom verifier can inspect the annotation and field value and report a mapped input failure for the supplied field path.

```java
import com.cae.clean_autofeatures.autoverify.AutoverifyConfiguration;
import com.cae.clean_autofeatures.autoverify.AutoverifyEngine;
import com.cae.clean_execution_context.ExecutionContext;
import com.cae.clean_mapped_exceptions.specifics.InputMappedException;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.RECORD_COMPONENT})
@interface StartsWith {
    String value();
}

record CreateProduct(@StartsWith("NB-") String sku) {}

void main() {
    var verifier = new AutoverifyEngine(new AutoverifyConfiguration()
            .registerVerifier(StartsWith.class, (constraint, value, path, verifyNested) -> {
                if (!(value instanceof String sku) || !sku.startsWith(constraint.value())) {
                    throw new InputMappedException("Field '" + path + "' must start with " + constraint.value());
                }
            }));
    var context = ExecutionContext.of("request-43");
    var flow = context.startInnerFlowAsInbound("create-product", new CreateProduct("NB-2"));
    verifier.run(context);
    flow.complete("product-2");
}
```

<br>

#### Autoauth

`AutoauthEngine` checks a class-level `@UseCase` declaration before the workflow runs. It checks scopes for internal use cases and [role-based access control](../../concept/README.md#role-based-access-control) for edge use cases.

A class without `@UseCase` skips Autoauth. Clean Ontology `1.0.0-RC3` requires every `@UseCase` to select `SCOPES` or `RBAC` and has no explicit open mode. A blank `requirement` is invalid for either strategy.

The workflow integration starts the inner flow with the authenticated actor and any input. It calls `run(context, useCaseType)` after input verification and before cache lookup or business execution. The engine appends `autoauth: allowed`, `autoauth: denied`, or `autoauth: failed` when it evaluates a declaration. The integration completes the flow.

| Java API | Purpose |
| --- | --- |
| `AutoauthEngine.SINGLETON` | Use the shared engine with `AutoauthConfiguration.SINGLETON` and `OwnershipRetrievers.SINGLETON`. |
| `AutoauthConfiguration.setRoleRetriever(RoleRetriever)` | Supply the application role lookup for RBAC checks. |
| `new AutoauthConfiguration(OwnershipRetrievers)` | Create a configuration with an application-supplied ownership registry. |
| `new AutoauthEngine(AutoauthConfiguration)` | Create an engine using the supplied configuration. |
| `run(ExecutionContext, Class<?>)` | Enforce the authorization declared by the use case. |
| `ActionConverter.convert(Class<?>)` | Return the action for a valid edge RBAC declaration as an `Optional<Action>`. |
| `OwnershipRetrievers.register(Class<?>, OwnershipRetriever)`, `setDefaultRetriever(OwnershipRetriever)` | Register ownership lookups by resource type and provide a fallback. |
| `OwnershipRetrievers.findFor(Class<?>)` | Return the retriever registered for the resource type, or the default if no type or match is available. Return `Optional.empty()` when neither exists. |
| `OwnershipRetriever.findOwnersFor(String)` | Resolve one resource ID to its owner IDs. Return an empty list when ownership cannot be found. |
| `@ResourceOwnerId` | Mark input fields that supply owner IDs directly. |
| `@ResourceId(resourceType = ...)` | Mark a resource ID whose owners are resolved through a retriever. The type may be omitted to use the default. |
| `RoleRetriever.findForbiddingRole(...)`, `findAllowingRole(...)` | Look up explicit decisions in the actor's assigned roles for an action and owner. |

Insufficient permission produces `NotAuthorizedMappedException`. Missing authorization context, missing identifiers, malformed declarations, or missing retrievers produce `InternalMappedException`. An ownership lookup that returns no owners produces `NotFoundMappedException`.

##### Check scopes

The expression supports `!`, `&&`, `||`, and parentheses one level deep. Negation binds first, then AND, then OR. Scope names match case-sensitively. The engine caches the compiled expression by use-case class and evaluates it against the current actor's scopes.

```java
import com.cae.clean_autofeatures.autoauth.AutoauthEngine;
import com.cae.clean_execution_context.Actor;
import com.cae.clean_execution_context.ExecutionContext;
import com.cae.clean_ontology.UseCase;
import java.util.List;

@UseCase(boundary = UseCase.Boundary.INTERNAL, authorization = UseCase.Authorization.SCOPES,
        requirement = "(documents.read || workspace.admin) && !suspended",
        operationType = UseCase.OperationType.READ)
class ViewDocument {
    String execute(String title) {
        return title;
    }
}

void main() {
    Actor authenticatedActor = new Actor() {
        public String getId() {
            return "reader-42";
        }

        public List<String> getScopes() {
            return List.of("documents.read");
        }
    };
    var context = ExecutionContext.of("request-42", authenticatedActor);
    String title = "Architecture notes";
    var flow = context.startInnerFlowAsLocal("view-document", title);
    try {
        AutoauthEngine.SINGLETON.run(context, ViewDocument.class);
        flow.complete(new ViewDocument().execute(title));
    } catch (RuntimeException failure) {
        flow.complete(failure);
        throw failure;
    }
}
```

##### Check roles and ownership

To use the shared engine for RBAC, supply the role lookup with `AutoauthConfiguration.SINGLETON.setRoleRetriever(...)` and register any ownership lookups on `OwnershipRetrievers.SINGLETON`.

Autoauth uses direct owner IDs when the input supplies them. Otherwise, it resolves one resource ID through the retriever registered for the resource type, or through the default. Identifier fields accept a string, UUID, integer, or long. Direct owner fields can also contain a collection of those values.

A matching role that explicitly forbids the action denies the request. Once every candidate owner has been checked for a denial, one matching allowing role is enough. The role retriever uses the action ID and its affected owner types to look up the actor's assigned roles.

```java
import com.cae.clean_autofeatures.autoauth.AutoauthConfiguration;
import com.cae.clean_autofeatures.autoauth.AutoauthEngine;
import com.cae.clean_autofeatures.autoauth.annotations.ResourceId;
import com.cae.clean_autofeatures.autoauth.retrievers.OwnershipRetriever;
import com.cae.clean_autofeatures.autoauth.retrievers.OwnershipRetrievers;
import com.cae.clean_autofeatures.autoauth.retrievers.RoleRetriever;
import com.cae.clean_execution_context.ExecutionContext;
import com.cae.clean_ontology.BusinessEntity;
import com.cae.clean_ontology.UseCase;

@BusinessEntity
record EnrollmentInvitation(String id) {
}

@BusinessEntity(roles = {BusinessEntity.Role.ACTOR, BusinessEntity.Role.OWNER})
record User(String id) {
}

record AcceptInvitationInput(@ResourceId(resourceType = EnrollmentInvitation.class) String invitationId) {
}

@UseCase(boundary = UseCase.Boundary.EDGE, authorization = UseCase.Authorization.RBAC,
        requirement = "enrollment-invitations.accept", affectedOwnerTypes = User.class,
        operationType = UseCase.OperationType.MANIPULATION)
class AcceptEnrollmentInvitation {
    private final EnrollmentUpdates enrollments;

    AcceptEnrollmentInvitation(EnrollmentUpdates enrollments) {
        this.enrollments = enrollments;
    }

    void execute(AcceptInvitationInput input) {
        this.enrollments.acceptInvitation(input.invitationId());
    }
}

interface EnrollmentUpdates {
    void acceptInvitation(String invitationId);
}

class EnrollmentAuthorization {
    private final AutoauthEngine autoauth;

    EnrollmentAuthorization(RoleRetriever assignedRoles, OwnershipRetriever invitationOwners) {
        var ownership = new OwnershipRetrievers().register(EnrollmentInvitation.class, invitationOwners);
        var configuration = new AutoauthConfiguration(ownership).setRoleRetriever(assignedRoles);
        this.autoauth = new AutoauthEngine(configuration);
    }

    void authorizeAcceptance(ExecutionContext context) {
        this.autoauth.run(context, AcceptEnrollmentInvitation.class);
    }
}
```

An invitation can belong to both a company and a user. The acceptance action declares `User` as its affected owner type, so the role retriever looks for an assigned role in the invited user's ownership boundary.

##### Build and look up a role

An `Action` identifies one operation, such as accepting an invitation. A `Statement` gives one decision for its list of actions. `setAllows(true)` grants those actions and `setAllows(false)` explicitly denies them. A `Policy` groups statements. A `Role` attaches a policy to an owner ID, and the application assigns that role to an actor.

Create the acceptance action with `ActionConverter.convert(AcceptEnrollmentInvitation.class).orElseThrow()`. The helper below builds a role for the invited user. In your `RoleRetriever`, use `actor.getId()` and `action.getAffectedOwnerTypes()` to load the actor's assigned roles for the relevant owner types. Call `findDecision(..., false)` from `findForbiddingRole` and `findDecision(..., true)` from `findAllowingRole`.

```java
import com.cae.clean_autofeatures.autoauth.models.Action;
import com.cae.clean_autofeatures.autoauth.models.Policy;
import com.cae.clean_autofeatures.autoauth.models.Role;
import com.cae.clean_autofeatures.autoauth.models.Statement;
import java.util.List;
import java.util.Optional;

class InvitationRoles {
    static Role createAcceptanceRole(Action acceptance, String invitedUserId) {
        var statement = new Statement();
        statement.setAllows(true);
        statement.setActions(List.of(acceptance));

        var policy = new Policy();
        policy.setStatements(List.of(statement));

        var role = new Role();
        role.setOwnerId(invitedUserId);
        role.setPolicy(policy);
        return role;
    }

    static Optional<Role> findDecision(
        List<Role> assignedRoles,
        Action requestedAction,
        String ownerId,
        boolean allows) {
        return assignedRoles.stream()
                .filter(role -> ownerId.equals(role.getOwnerId()))
                .filter(role -> role.getPolicy().getStatements().stream()
                        .filter(statement -> statement.isAllows() == allows)
                        .flatMap(statement -> statement.getActions().stream())
                        .anyMatch(action -> requestedAction.getId().equals(action.getId())))
                .findFirst();
    }
}
```

<br>

#### Autoretry

`@Autoretry` expresses [retry policies](../../concept/README.md#autoretry) on a type or method. The execution integration obtains the applicable declaration, converts its policies, and registers them with a Trier builder around the operation. Trier matches exception types, applies exponential backoff, and handles exhaustion. The retry limit counts additional attempts after the initial call.

| Java API | Purpose |
| --- | --- |
| `@Autoretry`, `@Autoretry.Policy` | Declare eligible exceptions, maximum additional attempts, and the delay before the first retry. |
| `RetryPolicyConverter.convert(Autoretry)` | Build an immutable map from exception types to Trier policies. The last declaration for a repeated exception type wins. |
| `AutoretryConfiguration.SINGLETON.addRetrySubscriber(RetrySubscriber)` | Register an observer for permitted retries across Trier invocations. Trier calls it synchronously before the retry delay. |
| `removeRetrySubscriber(RetrySubscriber)` | Remove the registered observer from Trier. |

The application declares the retry settings on `InventoryPort`. The adapter code reads them and runs the call through Trier with an explicit unexpected failure handler.

```java
import com.cae.clean_autofeatures.autoretry.AutoretryConfiguration;
import com.cae.clean_autofeatures.autoretry.RetryPolicyConverter;
import com.cae.clean_autofeatures.autoretry.annotations.Autoretry;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;
import com.cae.clean_trier.Trier;
import com.cae.clean_trier.retry.RetrySubscriber;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

interface InventoryPort {
    @Autoretry(@Autoretry.Policy(exceptionType = IllegalStateException.class,
            maxRetries = 2, baseTime = 50, timeUnit = TimeUnit.MILLISECONDS))
    int available(String sku);
}

void main() throws NoSuchMethodException {
    var calls = new AtomicInteger();
    InventoryPort port = sku -> {
        if (calls.incrementAndGet() == 1) {
            throw new IllegalStateException("Inventory temporarily unavailable");
        }
        return 12;
    };
    var operation = InventoryPort.class.getMethod("available", String.class);
    Supplier<Integer> action = () -> port.available("NB-1");
    var builder = Trier.of(action);
    RetryPolicyConverter.convert(operation.getAnnotation(Autoretry.class)).forEach(builder::retryOn);

    RetrySubscriber subscriber = retry -> System.out.println("Retry " + retry.totalOfRetriesAtThisPoint());
    var configuration = AutoretryConfiguration.SINGLETON.addRetrySubscriber(subscriber);
    try {
        int available = builder
                .onUnexpectedExceptions(cause -> new InternalMappedException("Inventory lookup failed", cause))
                .execute();
        System.out.println(available);
    } finally {
        configuration.removeRetrySubscriber(subscriber);
    }
}
```

<br>

#### Autocache

`@Autocache` declares [result caching](../../concept/README.md#autocache) for a use-case or port operation during execution. Once applicable verification and authorization have passed, the integration looks up the key in the cache for that operation. On a miss it executes the operation and can store the result. The engine annotates the current unit with the lookup and write outcomes.

| Java API | Purpose |
| --- | --- |
| `@Autocache` | Declare the result lifetime, capacity, eviction strategy, and cleanup intervals. |
| `@AutocacheKey` | Mark a string parameter, a string field or record component, or a zero-argument method returning a string. An execution integration can supply an annotated argument as the unit input. |
| `AutocacheKeyExtractor.extract(Object)` | Use a string input as the key or extract the annotated key from the input's concrete type. An annotated field takes precedence over a method. A missing, null, or invalid key produces an `InternalMappedException`. |
| `AutocacheEngine.SINGLETON.get(Unit, Cache<V>)` | Look up the current flow or step's key. Return an empty result on a cache miss. |
| `AutocacheEngine.SINGLETON.put(Unit, Cache<V>, V)` | Store the result under the same key and annotate the write outcome. The cache skips storage for a null result. |
| `AutocacheEngine.SINGLETON.createLocalCache(Autocache)`, `new LocalAutocache<V>(Autocache)` | Create an empty in-memory cache from the declaration. Keep it for repeated calls to the operation. |
| `Cache<V>.get(...)`, `put(...)`, `close()` | Supply a storage backend. It can use the unit supplied with the key. Close the cache to release resources when its owner shuts down. |
| `AutocacheEvictionTypes.LRU`, `LFU` | Evict by recency or by the number of successful reads. LFU breaks ties by recency. |

The local cache checks expiry on reads and enforces capacity on writes. Its scheduled TTL purge creates a standalone execution context and records a step with the number of removed entries. The local cache uses the TTL cleanup interval. A custom backend can use the separate eviction cleanup settings for periodic capacity enforcement.

```java
import com.cae.clean_autofeatures.autocache.AutocacheEngine;
import com.cae.clean_autofeatures.autocache.AutocacheEvictionTypes;
import com.cae.clean_autofeatures.autocache.Cache;
import com.cae.clean_autofeatures.autocache.annotations.Autocache;
import com.cae.clean_autofeatures.autocache.annotations.AutocacheKey;
import com.cae.clean_execution_context.ExecutionContext;
import java.util.concurrent.TimeUnit;

record InventoryQuery(@AutocacheKey String sku) {}

interface InventoryPort {
    @Autocache(ttl = 30, ttlTimeUnit = TimeUnit.SECONDS,
            size = 100, evictionType = AutocacheEvictionTypes.LRU)
    int available(InventoryQuery query);
}

int lookup(InventoryPort port, InventoryQuery input, Cache<Integer> cache, String correlationId) {
    var context = ExecutionContext.of(correlationId);
    var flow = context.startInnerFlowAsLocal("lookup-inventory", input);
    var engine = AutocacheEngine.SINGLETON;
    try {
        int available = engine.get(flow, cache).orElseGet(() -> {
            int fresh = port.available(input);
            engine.put(flow, cache, fresh);
            return fresh;
        });
        flow.complete(available);
        return available;
    } catch (RuntimeException failure) {
        flow.complete(failure);
        throw failure;
    }
}

void main() throws NoSuchMethodException {
    InventoryPort port = query -> 12;
    var operation = InventoryPort.class.getMethod("available", InventoryQuery.class);
    var declaration = operation.getAnnotation(Autocache.class);
    try (var cache = AutocacheEngine.SINGLETON.<Integer>createLocalCache(declaration)) {
        var query = new InventoryQuery("NB-1");
        System.out.println(lookup(port, query, cache, "request-44"));
        System.out.println(lookup(port, query, cache, "request-45"));
    }
}
```

<br>

#### Autolog

`AutologEngine` turns a completed context into [log content](../../concept/README.md#autolog). Both formats include the outer flow, inner flow, and correlation IDs and use `unknown` for missing IDs. Structured output uses `unitId` for the inner flow ID. The flow's outcome controls the delivery level, with successful flows written at info level and failed flows at error level. A failure includes its exception type and optionally stack frames.

Autolog includes annotations from the flow and its steps in recording order. Plain text shows the flow's `Annotations: [...]` section alongside `Inner steps`. Each annotated step includes a sentence such as `It recorded 'autocache: hit'.` JSON gives the flow and each step their own `annotations` arrays.

| Java API | Purpose |
| --- | --- |
| `AutologConfiguration.SINGLETON`, `new AutologConfiguration()` | Use shared or separate log settings. |
| `addLogWriter(LogWriter)`, `getLogWriters()` | Append a destination or inspect the writer snapshot. Autolog requires at least one writer. |
| `setStructured(boolean)`, `isStructured()` | Choose structured JSON or the default plain-text sentences. |
| `setInnerFlowIOIncluded(boolean)`, `setStepIOIncluded(boolean)` | Control which units expose input and output. Flow I/O is enabled by default and step I/O is disabled. |
| `setStackTraceIncluded(boolean)`, `setStackTraceLines(int)` | Include and limit stack frames per failure. Frames are disabled by default. The default limit is five. |
| `setAsync(boolean)`, `setExecutor(Executor)` | Deliver on the calling thread or use an executor. The default is asynchronous with `DefaultAutologExecutor.SINGLETON`. |
| `AutologEngine.SINGLETON`, `new AutologEngine(AutologConfiguration)` | Use shared or separate settings. Call `run(context)` after completing all recorded units. |

Read back the I/O settings with `isInnerFlowIOIncluded()` and `isStepIOIncluded()`. Use `isStackTraceIncluded()` and `getStackTraceLines()` for stack frames, and `isAsync()` and `getExecutor()` for delivery.

Autolog reads annotated fields and record components and applies [sensitive masking](#mask-sensitive-input). When direct field access is denied, it tries a public getter or record accessor and omits any field it still cannot read.

```java
import com.cae.clean_autofeatures.autolog.AutologConfiguration;
import com.cae.clean_autofeatures.autolog.AutologEngine;
import com.cae.clean_autofeatures.autolog.LogWriter;
import com.cae.clean_autofeatures.observability.Sensitive;
import com.cae.clean_execution_context.ExecutionContext;

record PlaceOrder(String orderId,
        @Sensitive(unmaskedAmount = 4, unmaskFromLeft = false) String paymentReference) {}

void main() {
    var logger = System.getLogger("orders");
    var configuration = new AutologConfiguration()
            .addLogWriter(new LogWriter() {
                public void writeInfo(String message) {
                    logger.log(System.Logger.Level.INFO, message);
                }

                public void writeWarning(String message) {
                    logger.log(System.Logger.Level.WARNING, message);
                }

                public void writeError(String message) {
                    logger.log(System.Logger.Level.ERROR, message);
                }
            })
            .setAsync(false)
            .setStructured(true)
            .setInnerFlowIOIncluded(true)
            .setStepIOIncluded(false)
            .setStackTraceIncluded(true)
            .setStackTraceLines(3);

    var context = ExecutionContext.of("checkout", "request-46", null);
    var flow = context.startInnerFlowAsInbound("place-order", new PlaceOrder("order-7", "payment-2308"));
    flow.addOutboundStepOf("reserve-stock").complete("reserved");
    flow.complete("confirmed");
    new AutologEngine(configuration).run(context);
}
```

The JSON includes `"paymentReference":"********2308"`. Use `setStructured(false)` for plain text.

##### Mask sensitive input

| Java API | Purpose |
| --- | --- |
| `@Sensitive` | Mark a field, record component, or method parameter as sensitive. Fields and record components are masked in logs and omitted from metric I/O. |
| `unmaskedAmount()`, `unmaskFromLeft()`, `defaultMaskedAmount()` | Choose how many characters remain visible and from which end. A positive fixed mask length overrides partial exposure. |
| `SensitiveMasker.mask(Object, Sensitive)` | Mask a value using an annotation you already obtained. |
| `SensitiveMasker.maskIfSensitive(Object, Parameter)` | Mask an annotated method argument or return the original value for an unannotated parameter. |

An adapter capturing multiple method arguments can build a log-safe map for the context while passing the original arguments to the operation. Map entries carry no parameter annotations, so apply the masking while building the map.

```java
import com.cae.clean_autofeatures.observability.Sensitive;
import com.cae.clean_autofeatures.observability.SensitiveMasker;
import com.cae.clean_execution_context.ExecutionContext;
import java.util.Map;

String placeOrder(@Sensitive String paymentReference, int quantity) {
    return "confirmed";
}

void main() throws NoSuchMethodException {
    var parameters = getClass().getDeclaredMethod("placeOrder", String.class, int.class).getParameters();
    String paymentReference = "payment-2308";
    int quantity = 2;
    var recordedInput = Map.of(
            "paymentReference", SensitiveMasker.maskIfSensitive(paymentReference, parameters[0]),
            "quantity", SensitiveMasker.maskIfSensitive(quantity, parameters[1]));

    var context = ExecutionContext.of("request-47");
    var flow = context.startInnerFlowAsLocal("place-order", recordedInput);
    flow.complete(placeOrder(paymentReference, quantity));
}
```

<br>

#### Autometrics

`AutometricsEngine` implements [Autometrics](../../concept/README.md#autometrics) by sending one `Metric` for the completed inner flow and one for each step in recorded order. Metrics carry correlation and outer flow IDs. A step's `parentUnitId` holds the inner flow ID. Each unit contributes its own timing, direction, and outcome.

| Java API | Purpose |
| --- | --- |
| `AutometricsConfiguration.SINGLETON`, `new AutometricsConfiguration()` | Use shared or separate metric settings. |
| `addMetricWriter(MetricWriter)`, `getMetricWriters()` | Append a receiver or inspect the writer snapshot. An empty writer list disables delivery. |
| `setInnerFlowIOIncluded(boolean)`, `setStepIOIncluded(boolean)` | Enable I/O selection for flows or steps. Both are disabled by default. |
| `@MetricField` | Select a field or record component with a string, boolean, or supported numeric value. Sensitive, null, unreadable, and unsupported values are omitted. |
| `setAsync(boolean)`, `setExecutor(Executor)` | Choose synchronous delivery or use an executor. The default is asynchronous with `DefaultAutometricsExecutor.SINGLETON`. |
| `AutometricsEngine.SINGLETON`, `new AutometricsEngine(AutometricsConfiguration)` | Use shared or separate settings. Call `run(context)` after completing all recorded units. |

Use `isInnerFlowIOIncluded()`, `isStepIOIncluded()`, `isAsync()`, and `getExecutor()` to inspect the active configuration.

When direct access is denied, Autometrics tries a public getter or record accessor. To select fields from a method with multiple parameters, record those arguments in a class or record with `@MetricField` on the fields you want to measure. A plain map provides no field annotations for selection.

```java
import com.cae.clean_autofeatures.autometrics.AutometricsConfiguration;
import com.cae.clean_autofeatures.autometrics.AutometricsEngine;
import com.cae.clean_autofeatures.autometrics.annotations.MetricField;
import com.cae.clean_autofeatures.observability.Sensitive;
import com.cae.clean_execution_context.ExecutionContext;

record PlaceOrder(@MetricField int quantity, @MetricField @Sensitive String paymentReference) {}
record StockReservation(@MetricField boolean reserved) {}

void main() {
    var metrics = new AutometricsEngine(new AutometricsConfiguration()
            .addMetricWriter(metric -> System.out.printf("%s parent=%s input=%s output=%s%n",
                    metric.unitId(), metric.parentUnitId(), metric.inputFields(), metric.outputFields()))
            .setInnerFlowIOIncluded(true)
            .setStepIOIncluded(true)
            .setAsync(false));

    var context = ExecutionContext.of("checkout", "request-48", null);
    var flow = context.startInnerFlowAsInbound("place-order", new PlaceOrder(2, "payment-2308"));
    flow.addOutboundStepOf("reserve-stock").complete(new StockReservation(true));
    flow.complete();
    metrics.run(context);
}
```

The flow metric includes `quantity`. The step metric includes `reserved`. The payment reference is omitted.

<br>

#### Autonotify

`AutonotifyEngine` implements [Autonotify](../../concept/README.md#autonotify) for completed execution contexts. It sends one `Notification` per unit that meets the configured criteria, with all matching reasons, execution IDs, duration, and recorded failure when present. A recovered step failure can trigger a notification even when the flow succeeds.

| Java API | Purpose |
| --- | --- |
| `AutonotifyConfiguration.SINGLETON`, `new AutonotifyConfiguration()` | Use shared or separate notification settings. |
| `setLatencyThresholdMillis(long)`, `getLatencyThresholdMillis()`, `clearLatencyThreshold()` | Configure or remove a threshold. A unit matches when its elapsed time exceeds it. |
| `addExceptionType(Class<? extends Exception>)`, `getExceptionTypes()` | Select or inspect triggering exception categories. A category includes its subclasses. |
| `setNotifyUnexpectedExceptions(boolean)`, `isNotifyUnexpectedExceptions()` | Enable alerts for recorded exceptions outside the configured categories. |
| `addNotificationWriter(NotificationWriter)`, `getNotificationWriters()` | Append a destination or inspect the writer snapshot. |
| `addLazyNotificationWriter(Supplier<? extends NotificationWriter>)` | Initialize a writer on its first matching delivery and reuse it. |
| `setAsync(boolean)`, `isAsync()`, `setExecutor(Executor)`, `getExecutor()` | Configure or inspect delivery. The default is asynchronous with `DefaultAutonotifyExecutor.SINGLETON`. |
| `AutonotifyEngine.SINGLETON`, `new AutonotifyEngine(AutonotifyConfiguration)` | Use shared or separate settings. Call `run(context)` after completing all recorded units. |

```java
import com.cae.clean_autofeatures.autonotify.AutonotifyConfiguration;
import com.cae.clean_autofeatures.autonotify.AutonotifyEngine;
import com.cae.clean_execution_context.ExecutionContext;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;

void main() {
    var notifications = new AutonotifyEngine(new AutonotifyConfiguration()
            .addExceptionType(InternalMappedException.class)
            .addLazyNotificationWriter(() -> System.out::println)
            .setAsync(false));

    var context = ExecutionContext.of("checkout", "request-49", null);
    var flow = context.startInnerFlowAsInbound("place-order");
    flow.addOutboundStepOf("reserve-stock")
            .complete(new InternalMappedException("Inventory service unavailable"));
    flow.addLocalStepOf("use-cached-stock").complete();
    flow.complete("confirmed");
    notifications.run(context);
}
```

The writer receives one notification for `reserve-stock`.

<br>

#### Autodoc

`AutodocEngine.SINGLETON.scanByRole(outputs, classLoader, catalogDirectory)` builds [ontology catalogs](../../concept/README.md#autodoc) from selected class directories and JARs. Supply the application outputs, a loader that can resolve their types and dependencies, and a dedicated destination directory. The scanner inspects classes without initializing them, writes each entry as it is generated, and returns the completed file paths keyed by `OntologyRole`.

The destination contains `business-entities.jsonl`, `use-cases.jsonl`, `ports.jsonl`, `inbound-dependencies.jsonl`, and `outbound-dependencies.jsonl`. Roles without entries have empty files. For a Maven build, a destination such as `${project.build.outputDirectory}/META-INF/cae/autodoc` lets the package step include all five files in the application JAR.

With `clean-autofeatures` on the application's runtime classpath, add this plugin to the application's `<build><plugins>`. Maven passes that module's compiled classes directory to the library's generator during `process-classes`. The generator writes the five files into the directory that Maven packages.

```xml
<plugin>
    <groupId>org.codehaus.mojo</groupId>
    <artifactId>exec-maven-plugin</artifactId>
    <version>3.0.0</version>
    <executions>
        <execution>
            <id>generate-autodoc</id>
            <phase>process-classes</phase>
            <goals><goal>java</goal></goals>
            <configuration>
                <mainClass>com.cae.clean_autofeatures.autodoc.AutodocGenerator</mainClass>
                <arguments>
                    <argument>${project.build.outputDirectory}</argument>
                </arguments>
            </configuration>
        </execution>
    </executions>
</plugin>
```

At runtime, call `AutodocEngine.SINGLETON.openBundledCatalog(role)` to open the packaged file for that role using the current thread's context class loader. Use `openBundledCatalog(role, applicationLoader)` when you need to select the loader explicitly. Each call opens a fresh reader without scanning classes. A missing resource raises an `InternalMappedException` with its classpath path, while a packaged empty file yields no entries. Use `AutodocCatalog.openStream(input)` when the caller already has a UTF-8 JSONL input stream. The reader owns that stream and closes it at end of input or on explicit close.

Open a returned path with `AutodocCatalog.open(path)` and call `next()` to load one entry at a time in binary class name order. Each entry contains the binary class name and its role-specific documentation. `next()` returns an empty optional at the end. Use try-with-resources to release the file handle if you stop early. On Windows, close readers before regenerating catalogs in the same directory. A type with conflicting top-level annotations causes an `InternalMappedException` during the scan.

Every entry exposes `component()` with the fully qualified Java name and declared fields. Use case and port entries list every public method available on the type, including inherited methods from application classes and interfaces. Other entries list the methods declared by their type. Fields include their types and modifiers. Methods include their return types, modifiers, ordered parameters, and declared exceptions. The scanner skips synthetic members, such as compiler-generated bridge methods.

Field and method modifiers are listed separately, for example `["private", "final"]`. Members without any modifiers have an empty list.

Compile the inspected application with `-parameters` to preserve declared method parameter names. When the class file lacks a parameter name, Autodoc uses a positional name such as `arg0` and sets `namePresent()` to `false`.

For a method's input models, read `parameters().get(index).models()`. For its output models, read `returnModels()`. These lists describe structured Java types in the signature, including array elements and generic arguments. Each model lists its instance fields and the fully qualified names of any built-in [Autoverify constraints](../../concept/README.md#autoverify) declared on them. Autodoc follows fields marked with `@Valid` to include nested validation models.

Read `cache()` on the component or method to see its declared [Autocache settings](../../concept/README.md#autocache), including the lifetime, capacity, eviction strategy, and cleanup intervals. When a parameter of a public use case or port method declares `@AutocacheKey`, its documentation contains `cacheKey: true`.

Add `@AutodocNote` to a cataloged type or to one of its fields, methods, or parameters to explain details a reader cannot infer from the signature. Read that text with `note()` on the corresponding documentation record. Elements without the annotation return `null`.

```java
import com.cae.clean_autofeatures.autodoc.annotations.AutodocNote;
import com.cae.clean_ontology.BusinessEntity;

@BusinessEntity(canonicalNames = "Workspace")
@AutodocNote("An archived workspace retains its identifier.")
final class Workspace {
    @AutodocNote("Stable across workspace renames.")
    private final String id;

    Workspace(String id) {
        this.id = id;
    }
}
```

| Documentation type | What it describes |
| --- | --- |
| `BusinessEntityDocumentation` | Canonical names and business roles such as Resource, Actor, and Owner. |
| `UseCaseDocumentation` | Boundary, authorization, operation type, and affected owner types. |
| `PortDocumentation` | The port's dependency necessity. |
| `InboundDependencyDocumentation`, `OutboundDependencyDocumentation` | The component's declared direction at the application boundary. |

Each line in a UTF-8 catalog is a complete entry with its own `binaryClassName` and `role`. To load a file into an immutable map, use `AutodocCatalog.read(path)`, which also accepts JSON files from the previous writer. `AutodocCatalog.write(path, catalog)` can save an existing map as JSON Lines. `AutodocEngine.scan(outputs, classLoader, catalogFile)` produces a single combined file and returns its reader.

```java
import com.cae.clean_autofeatures.autodoc.AutodocCatalog;
import com.cae.clean_autofeatures.autodoc.AutodocEngine;
import com.cae.clean_autofeatures.autodoc.Documentation.UseCaseDocumentation;
import com.cae.clean_ontology.OntologyRole;
import java.nio.file.Path;
import java.util.List;

class ApplicationCatalog {
    static void scanAndPrintUseCases(
        Path classesDirectory,
        ClassLoader applicationLoader,
        Path catalogDirectory) {
        var catalogs = AutodocEngine.SINGLETON.scanByRole(List.of(classesDirectory), applicationLoader, catalogDirectory);
        printSavedUseCases(catalogs.get(OntologyRole.USE_CASE));
    }

    static void printSavedUseCases(Path catalogFile) {
        try (var reader = AutodocCatalog.open(catalogFile)) {
            printUseCases(reader);
        }
    }

    static void printBundledUseCases() {
        try (var reader = AutodocEngine.SINGLETON.openBundledCatalog(OntologyRole.USE_CASE)) {
            printUseCases(reader);
        }
    }

    private static void printUseCases(AutodocCatalog.Reader reader) {
        for (var next = reader.next(); next.isPresent(); next = reader.next()) {
            if (next.orElseThrow().documentation() instanceof UseCaseDocumentation useCase) {
                var component = useCase.component();
                System.out.println(component.qualifiedName() + " requires " + useCase.requirement());
                for (var method : component.methods()) {
                    System.out.println("  " + method.name() + " " + method.parameters());
                }
            }
        }
    }
}
```

<br>
<br>

---

<p align="center">clean software, made easy.</p>
