<p align="center">CAE Concept</p>

---

<br>

### Clean Autofeatures

An application repeatedly needs to check requests, decide whether callers have access, record execution results, and report operational problems. Implementing these concerns separately in every workflow creates repeated work and inconsistent behavior.

**Autofeatures** are reusable components that apply these recurring behaviors using application declarations, execution information, and configured integrations. They can participate in [execution-context](https://github.com/clean-arch-enablers-project/clean-execution-context/blob/feature/hello-world/concept/README.md)-driven workflows, including [use cases](https://github.com/clean-arch-enablers-project/clean-use-cases/blob/feature/hello-world/concept/README.md): workflows performing [application capabilities](https://github.com/clean-arch-enablers-project/clean-use-cases/blob/feature/hello-world/concept/README.md). The composition of autofeature components supplies the selected checks and operational behavior around the workflow's business logic.

For example, a ***View Product*** capability may validate its input, check the caller's permissions, reuse a cached result, and publish execution information without implementing each concern inside its business logic.

<br>

#### Components and Composition

**Clean Autofeatures** provides the autofeature component implementations. For example, autolog creates log content from an [execution context](https://github.com/clean-arch-enablers-project/clean-execution-context/blob/feature/hello-world/concept/README.md), autometrics creates measurement objects from that context, and autonotify creates notifications from the recorded outcomes and its notification criteria. Output integrations can then write logs, store measurements, or deliver notifications.

[**Clean Setup**](https://github.com/clean-arch-enablers-project/clean-setup/blob/feature/hello-world/concept/README.md) is a separate concept responsible for application assembly. It selects and configures autofeature components provided by Clean Autofeatures and composes the **autofeatures registry**: the collection of configured autofeature components available to a workflow. Other workflow concepts, such as [**Clean Use Cases**](https://github.com/clean-arch-enablers-project/clean-use-cases/blob/feature/hello-world/concept/README.md), depend on [Clean Setup](https://github.com/clean-arch-enablers-project/clean-setup/blob/feature/hello-world/concept/README.md) to obtain the autofeatures registry and invoke its registered autofeature components at the appropriate lifecycle points.

Each autofeature component has a defined responsibility; [Clean Setup](https://github.com/clean-arch-enablers-project/clean-setup/blob/feature/hello-world/concept/README.md) determines which autofeature components participate in a particular workflow.

Autofeature registration and capability declarations supply different parts of that composition. Registration makes an operational component and its integrations available; declarations on an input model, use case, or port supply the requirements that component interprets. Registering autoauth does not by itself specify a capability's permissions, just as registering autocache does not define a cache key for every operation.

```mermaid
%%{init: {'theme': 'dark', 'themeVariables': {'lineColor': '#ffffff', 'edgeLabelBackground': '#000000', 'primaryTextColor': '#ffffff'}}}%%
flowchart TD
    features["<b>Clean Autofeatures</b><br/>Reusable autofeature implementations"] -->|Provides components for selection| setup["<b>Clean Setup</b><br/>Selects and configures autofeature components"]
    setup -->|Composes| registry["<b>Autofeatures registry</b><br/>Selected and configured components"]
    workflow["<b>Execution-context-driven workflow</b>"] -->|Uses| registry
    registry -->|Makes available| selected["<b>Registered autofeature components</b><br/>Invoked at their participation phases"]

    classDef default fill:#000000,stroke:#ffffff,color:#ffffff
```

<br>

#### Four Participation Phases

Autofeature components are organized by when they participate in workflow execution or software delivery:

| Kind | Autofeatures | Participation |
| --- | --- | --- |
| **Pre-run** | Autoverify, autoauth | Verify input and evaluate access before running the business operation. |
| **During-run** | Autoretry, autocache | Apply declared [retry policies](https://github.com/clean-arch-enablers-project/clean-trier/blob/feature/hello-world/concept/README.md) and reuse or store results at a [use-case](https://github.com/clean-arch-enablers-project/clean-use-cases/blob/feature/hello-world/concept/README.md) or [port](https://github.com/clean-arch-enablers-project/clean-use-cases/blob/feature/hello-world/concept/README.md) execution boundary. |
| **Post-run** | Autolog, autometrics, autonotify | Consume completed execution information to produce log content, measurements, and operational notifications. |
| **During-delivery** | Autodoc | Inspect application declarations and produce documentation as part of building and delivering the software. |

During-delivery refers to building and delivering the application. Pre-run, during-run, and post-run autofeatures participate in individual workflow executions.

An autofeature running within an existing unit can record its outcome as an execution annotation on that unit. An autofeature that runs a standalone workflow with its own execution context can record the operations of that workflow as steps.

These phases identify where the autofeature components belong in the workflow or software delivery lifecycle. [Clean Setup](https://github.com/clean-arch-enablers-project/clean-setup/blob/feature/hello-world/concept/README.md) determines which autofeature components are registered for each phase. After applicable validation and authorization, a cache hit at the execution boundary can supply the operation's result.

```mermaid
%%{init: {'theme': 'dark', 'themeVariables': {'lineColor': '#ffffff', 'edgeLabelBackground': '#000000', 'primaryTextColor': '#ffffff'}}}%%
flowchart TD
    lifecycle["<b>Autofeature participation</b>"] --> runtime["<b>Workflow execution</b>"]
    lifecycle --> delivery["<b>Software delivery</b>"]
    runtime --> before["<b>Pre-run</b><br/>Autoverify · autoauth"]
    runtime --> during["<b>During-run</b><br/>Autoretry · autocache"]
    runtime --> after["<b>Post-run</b><br/>Autolog · autometrics · autonotify"]
    delivery --> documentation["<b>During-delivery</b><br/>Autodoc"]

    classDef default fill:#000000,stroke:#ffffff,color:#ffffff
```

<br>

#### Declarations, Execution Information, and Integrations

Autofeature components use application declarations and execution information together with application-supplied integrations:

- **Declarations:** requirements and characteristics attached to application models and capabilities, such as input constraints, required permissions, or caching settings.
- **Execution information:** the current [actor](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md), [correlation identifier](https://github.com/clean-arch-enablers-project/clean-execution-context/blob/feature/hello-world/concept/README.md), timing, outcome, input, output, and recorded operations. The [execution context](https://github.com/clean-arch-enablers-project/clean-execution-context/blob/feature/hello-world/concept/README.md) carries this information.
- **Integrations:** application-supplied components that retrieve [roles](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md), write logs, receive metrics, or deliver notifications.

[Clean Ontology](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md) explains the meaning of [actors](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md), [actions](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md), [resources](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md), and [owners](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md). Autofeature components interpret input constraints, authorization requirements, and other declarations relevant to their responsibilities. Autofeature configuration identifies the integrations each component uses and how those integrations run.

<br>

#### Autoverify

**Autoverify** checks declared input requirements before the protected workflow executes. Autoverify covers required values, nonempty strings or collections, nonblank text, and validation of nested input objects or their collections.

The input constraints checked by autoverify express different requirements. A nonblank requirement rejects empty or whitespace-only text; a required-value constraint separately rejects an absent value. Applications combine required-value and nonblank declarations where both input requirements apply.

For example, ***Create Product*** can require a supplied name containing meaningful text. Additional application-defined validation handles rules that the standard input-validation declarations cannot express.

Nested validation must be declared for the nested input models or collection items that need checking. A constraint on a collection's presence or size does not itself validate every property of each item. These declarations let autoverify distinguish requirements on the containing field from requirements within its contents.

A validation failure prevents the workflow from proceeding. Autoverify annotates the workflow unit with the verification outcome. Invalid requests produce [mapped input failures](https://github.com/clean-arch-enablers-project/clean-mapped-exceptions/blob/feature/hello-world/concept/README.md); unsupported input-validation declarations or failures in validation machinery indicate implementation or validation-configuration problems.

A workflow can stop validation at the first failure or gather all detected failures before rejecting the input. Gathering failures lets the workflow report each affected field and its reason together.

<br>

#### Autoauth

**Autoauth** determines whether the current [actor](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md) may execute a protected capability. An **[actor](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md)** is the user or automated system requesting work. Authentication establishes that identity; authorization evaluates its permission to act. Autoauth consumes [actor](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md) information rather than performing sign-in itself.

A protected capability declares the authorization strategy that autoauth evaluates: scope-based requirements or role-based access control.

<br>

##### Scope-Based Authorization

A **scope** is a permission value carried by the [actor](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md). The [use case](https://github.com/clean-arch-enablers-project/clean-use-cases/blob/feature/hello-world/concept/README.md) declares a scope expression, which is evaluated against those values. Scope expressions support AND, OR, NOT, and parentheses.

For example, ***Update Product*** might require ***Product Editing*** or ***Catalog Administration***. Both edge capabilities intended for external [actors](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md) and internal capabilities implementing system mechanics can declare scope requirements.

An unsatisfied scope expression prevents the protected capability from executing. A protected invocation also needs [actor](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md) information; missing [actor](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md) data is an execution setup problem.

<br>

##### Role-Based Access Control

**Role-based access control (RBAC)** connects an [actor](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md)'s assigned [roles](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md) to the requested [action](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md) and the [owner](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md) of the target [resource](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md).

An edge [use case](https://github.com/clean-arch-enablers-project/clean-use-cases/blob/feature/hello-world/concept/README.md) declares an **[action identifier](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md)**. A **[policy](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md)** contains statements referring to [actions](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md); a **[role](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md)** associates a [policy](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md) with an [owner](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md). The configured [role](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md) retriever supplies the [actor](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md)'s [roles](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md) for the requested [action](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md), using either a default retriever or an action-specific one.

Authorization requires an allowing statement for the requested [action](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md) and a matching [resource owner](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md) on an allowing [role](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md). The request can supply [owner identifiers](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md) directly. Otherwise, it supplies a [resource identifier](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md) and an application-provided ownership retriever determines the [owner](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md).

For example, an assignment allowing ***Edit Document*** for ***Workspace A*** does not grant that [action](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md) on documents belonging to ***Workspace B***.

Both the permitted [action](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md) and the [resource ownership](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md) matter: the assigned [role](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md) must cover the [action](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md) for the [owner](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md) involved in the request.

<br>

#### Autoretry

**Autoretry** applies [retry policies](https://github.com/clean-arch-enablers-project/clean-trier/blob/feature/hello-world/concept/README.md) declared on [use cases](https://github.com/clean-arch-enablers-project/clean-use-cases/blob/feature/hello-world/concept/README.md) and [ports](https://github.com/clean-arch-enablers-project/clean-use-cases/blob/feature/hello-world/concept/README.md). A **[port](https://github.com/clean-arch-enablers-project/clean-use-cases/blob/feature/hello-world/concept/README.md)** is a contract for an operation a workflow needs from a dependency, such as retrieving a record or calling an external service. A retry executes the same operation again after an eligible failure.

Retry declarations specify which failures permit retry, the maximum number of additional attempts, and the delay between attempts. Delays can increase according to a configured [policy](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md), such as [exponential backoff](https://github.com/clean-arch-enablers-project/clean-trier/blob/feature/hello-world/concept/README.md). Three additional attempts allow up to four executions, including the initial attempt.

For example, a ***Retrieve Product Availability*** [port](https://github.com/clean-arch-enablers-project/clean-use-cases/blob/feature/hello-world/concept/README.md) can declare retries for temporary service failures. A workflow calling that [port](https://github.com/clean-arch-enablers-project/clean-use-cases/blob/feature/hello-world/concept/README.md) uses its normal contract; autoretry applies the declared retry behavior without requiring the workflow to construct a retry loop. A [use case](https://github.com/clean-arch-enablers-project/clean-use-cases/blob/feature/hello-world/concept/README.md) can likewise declare a [policy](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md) for retrying its own execution.

Autoretry translates declarations into policies for [Clean Trier](https://github.com/clean-arch-enablers-project/clean-trier/blob/feature/hello-world/concept/README.md). The workflow integration applies those policies around the chosen operation. Trier runs the attempts and handles retry exhaustion. The application specifies retry settings through declarations on its [use cases and ports](https://github.com/clean-arch-enablers-project/clean-use-cases/blob/feature/hello-world/concept/README.md).

Retry scope matters: retrying a [port](https://github.com/clean-arch-enablers-project/clean-use-cases/blob/feature/hello-world/concept/README.md) repeats that dependency operation, while retrying a [use case](https://github.com/clean-arch-enablers-project/clean-use-cases/blob/feature/hello-world/concept/README.md) can repeat the entire workflow, including earlier side effects. Operations must be safe to repeat under their declared [policies](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md). When both levels have retries, the [port](https://github.com/clean-arch-enablers-project/clean-use-cases/blob/feature/hello-world/concept/README.md) and [use-case](https://github.com/clean-arch-enablers-project/clean-use-cases/blob/feature/hello-world/concept/README.md) [retry policies](https://github.com/clean-arch-enablers-project/clean-trier/blob/feature/hello-world/concept/README.md) must account for their combined number of attempts.

[Retry exhaustion](https://github.com/clean-arch-enablers-project/clean-trier/blob/feature/hello-world/concept/README.md) means the [retry policy](https://github.com/clean-arch-enablers-project/clean-trier/blob/feature/hello-world/concept/README.md) permits no further attempts. [Clean Trier](https://github.com/clean-arch-enablers-project/clean-trier/blob/feature/hello-world/concept/README.md) provides the underlying exhaustion handling, while workflow configuration determines how that outcome is reported or handled. Retry declarations do not by themselves supply a [fallback](https://github.com/clean-arch-enablers-project/clean-trier/blob/feature/hello-world/concept/README.md) or guarantee recovery.

<br>

#### Autocache

**Autocache** reuses previously produced results so suitable requests can avoid repeating the workflow's business logic. A cache key identifies requests that may share a result.

Applicable input verification and authorization precede cache lookup. On a cache hit, the stored result is returned. On a miss, the workflow produces a result and stores it for reuse.

The application declares how the cache key is obtained, such as from a designated input property or a key-producing operation. Cache keys must distinguish all information relevant to safe result reuse, including ownership or caller-specific differences where applicable.

Autocache delegates cache lookup and result storage to a registered **cache-storage client**. That integration can keep results in local memory or use a remote cache service. For example, an application can register a ***Redis-backed cache client*** or another custom cache-storage client through [Clean Setup](https://github.com/clean-arch-enablers-project/clean-setup/blob/feature/hello-world/concept/README.md). The workflow continues to use declarative caching regardless of where the cached results are stored.

Cache configuration defines result lifetime, capacity, and removal behavior according to the selected cache-storage client's capabilities. Removal strategies can include **least recently used (LRU)** and **least frequently used (LFU)**. The selected cache configuration must suit the freshness requirements of the result and the work being skipped.

Autocache participates during execution at the boundary of a use case or port. It checks for a reusable result when the operation is invoked and stores a newly produced result after a successful execution on a cache miss. The lookup and write outcomes are recorded as annotations on the unit for that operation.

Cache maintenance can run as a standalone workflow. For example, a scheduled purge can record the removal of expired entries as a step in its own execution context.

<br>

#### Autolog

**Autolog** creates log content from a completed [execution context](https://github.com/clean-arch-enablers-project/clean-execution-context/blob/feature/hello-world/concept/README.md). It describes the workflow unit, [execution identifiers](https://github.com/clean-arch-enablers-project/clean-execution-context/blob/feature/hello-world/concept/README.md), duration, outcome, and recorded steps. A logger integration writes that content to the selected destination.

The application supplies the logger integration. Autolog configuration selects simple text or structured output, whether workflow and step input/output are included, and whether failure stack traces are recorded and how many lines are included.

Configuration controls which units include input and output. Sensitive-field declarations control how those values are masked during extraction. An integration that records separate method arguments applies the masking rules when capturing them if its recorded representation carries no sensitivity metadata.

<br>

#### Autometrics

**Autometrics** creates one measurement for a completed workflow and one for each of its [recorded steps](https://github.com/clean-arch-enablers-project/clean-execution-context/blob/feature/hello-world/concept/README.md). Each measurement identifies its unit and includes the available execution identifiers, start and end times, duration, outcome, exception when present, and direction. A step measurement identifies the inner flow as its parent unit.

Autometrics excludes execution input and output by default. Configuration enables field selection for the workflow or its steps. Field declarations opt individual values into the separate input and output maps. Metrics retain supported scalar values and omit sensitive fields, even when a field is also selected for measurement.

A **metric writer** receives these measurements and forwards them to the application's chosen monitoring system. Applications can register multiple writers.

For example, measurements for ***View Product*** can support reports about execution duration and failure rates. Autometrics distributes the individual records to its writers. Monitoring systems perform storage, aggregation, and visualization.

<br>

#### Autonotify

**Autonotify** examines completed workflows and steps for configured conditions that deserve attention. Conditions include execution time exceeding a threshold and selected exception types or [mapped failure categories](https://github.com/clean-arch-enablers-project/clean-mapped-exceptions/blob/feature/hello-world/concept/README.md). Handling additional unexpected exceptions can also be enabled.

A notification identifies the affected unit and carries the available [execution identifiers](https://github.com/clean-arch-enablers-project/clean-execution-context/blob/feature/hello-world/concept/README.md), applicable reasons, and exception when present. A recovered step failure can produce a notification even when the workflow succeeds.

Registered **notification writers** receive operational notifications and deliver them to the application's chosen destinations. Writers can be supplied directly or [initialized lazily](https://github.com/clean-arch-enablers-project/clean-initializers/blob/feature/hello-world/concept/README.md).

Notification criteria and writers define which operational conditions are reported and where they go. Business events such as ***Product Created*** communicate domain changes between workflows.

<br>

#### Autodoc

**Autodoc** inspects application declarations and structures to produce machine-readable documentation. Autodoc describes the application itself rather than one request's execution, which is the focus of pre-run, during-run, and post-run autofeatures.

Autodoc output covers [business entity representations](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md), [use cases](https://github.com/clean-arch-enablers-project/clean-use-cases/blob/feature/hello-world/concept/README.md), and additional subjects explicitly selected for inspection. It describes [canonical names](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md) and [ontological functions](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md), properties, behaviors, [input/output contracts](https://github.com/clean-arch-enablers-project/clean-use-cases/blob/feature/hello-world/concept/README.md) and constraints, capability boundaries, authorization declarations, caching settings, developer notes, and available source code.

Generated documentation is available as machine-readable artifacts that can accompany the delivered application. Documentation tools and other consumers can inspect those artifacts to discover models and capabilities without executing their business logic.

Autodoc separates documentation extraction from documentation consumption. A generator inspects the declared application subjects and produces records; a reader makes the delivered records available to documentation or integration tools. Explicit developer notes add explanations that names, fields, and signatures alone cannot convey.

For example, permission tooling can read documented [action identifiers](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md), [affected owner types](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md), and [operation classifications](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md) to register [actions](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md) and maintain standard access [policies](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md). That provisioning is performed by the consuming integration; generating documentation alone does not create [roles](https://github.com/clean-arch-enablers-project/clean-ontology/blob/feature/hello-world/concept/README.md) or grant permissions.

<br>

#### Lifecycle Integration

```mermaid
%%{init: {'theme': 'dark', 'themeVariables': {'lineColor': '#ffffff', 'edgeLabelBackground': '#000000', 'primaryTextColor': '#ffffff'}}}%%
flowchart LR
    context["<b>Completed execution context</b><br/>Workflow and step information"] --> log["<b>Autolog</b>"]
    context --> metrics["<b>Autometrics</b>"]
    context --> notify["<b>Autonotify</b><br/>Configured notification criteria"]
    log --> content["<b>Log content</b>"]
    metrics --> measurements["<b>Measurement objects</b>"]
    notify --> notifications["<b>Notifications</b><br/>When criteria match"]
    content --> logger["<b>Logger integration</b>"]
    measurements --> monitoring["<b>Metric writers</b>"]
    notifications --> recipients["<b>Notification writers</b>"]

    classDef default fill:#000000,stroke:#ffffff,color:#ffffff
```

Workflows invoke the autofeature components composed through [Clean Setup](https://github.com/clean-arch-enablers-project/clean-setup/blob/feature/hello-world/concept/README.md) according to their participation phases. Pre-run checks happen before protected work or cached-result reuse; during-run behavior applies at the configured execution boundary; post-run autofeature components consume the recorded outcome. During-delivery autofeature components participate in the software delivery process separately from runtime execution.

[Clean Setup](https://github.com/clean-arch-enablers-project/clean-setup/blob/feature/hello-world/concept/README.md) defines autofeature component ordering, synchronous or asynchronous execution, and autofeature failure handling. These choices determine whether an operational integration can delay workflow completion and how a failure in one autofeature component affects the remaining registered autofeatures.

For autoretry, the workflow composition also defines the retry boundary: which work is repeated, how attempts are recorded, and when post-run autofeature components consume the final outcome. A [port](https://github.com/clean-arch-enablers-project/clean-use-cases/blob/feature/hello-world/concept/README.md) retry repeats the dependency operation; a [use-case](https://github.com/clean-arch-enablers-project/clean-use-cases/blob/feature/hello-world/concept/README.md) retry can repeat a broader workflow.

<br>

#### Shared Behavior from Explicit Information

Autofeatures use declared requirements to verify inputs, authorize work, retry eligible operations, reuse results, and turn execution information into logs, measurements, and notifications. Autodoc makes application declarations available to readers and tooling beyond an individual execution.

Together, these autofeature components reduce repeated operational code while keeping business behavior, metadata, and external integrations explicit. Autofeature behavior follows the application declarations, recorded execution information, and autofeature configuration supplied through its setup.

<br>
<br>

---

<p align="center">clean software, made easy.</p>
