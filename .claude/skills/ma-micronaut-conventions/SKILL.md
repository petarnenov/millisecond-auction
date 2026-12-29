---
name: ma-micronaut-conventions
description: 'Production rules for millisecond-auction: a deterministic pure-Java auction engine, a Java 25 Micronaut API, an isolated bot runner for hostile strategy code, a gapless event log with WebSocket streaming, Flyway migrations, and the React/TypeScript arena. Preloaded into the writer and reviewer.'
user-invocable: false
globs: []
---

RULEBOOK: ma-micronaut@2026-12-29.1

# Production rules

Apply these rules to production code of the auction engine, the Micronaut API, the bot runner and the React app. The
product authority is `INTENT.md`; `AGENTS.md` and `INTENT.md` win over this book. The repository holds only a
building skeleton, so the rules describe the planned architecture and name paths by component; the directory of each
component, versions, commands and open facts are in `.claude/skills/ma.loop/references/stack.md`. A rule marked
"package default" comes from the delivery package, not from `INTENT.md`; the user may replace it.

## §K1. Architecture

- **§K1.1 (P1)** Keep the four components separate: the auction engine (pure rules), the Micronaut API (matches, tournaments, event log, streaming), the bot runner (executes strategies) and the React app (INTENT §7).
- **§K1.2 (P1)** The auction engine is a pure Java module. It has no dependency on Micronaut, persistence, HTTP, WebSocket, GraalJS or the runner, and performs no I/O.
- **§K1.3 (P1)** The bot runner is a separate process. The API never evaluates strategy code in its own process, not even to validate it.
- **§K1.4 (P1)** Package default: inside the API use ports and adapters. `domain` and `application` own the ports, `adapter.in` holds controllers and WebSocket endpoints, `adapter.out` holds PostgreSQL and the runner client. Controllers call use cases, never an outbound adapter.
- **§K1.5 (P1)** `domain` and port interfaces use no Micronaut HTTP, JDBC, Micronaut Data or vendor types. Dependency-injection annotations and `@Transactional` are allowed in `application`.
- **§K1.6 (P1)** No dependency cycles between modules or between top-level packages of a module.
- **§K1.7 (P2)** No automated architecture test exists yet, so the reviewer checks the imports of every added or moved type.
- **§K1.8 (P2)** Wiring lives in configuration packages and adapters; settings are typed `@ConfigurationProperties`.

## §K2. Contracts

- **§K2.1 (P1)** The contracts are the REST and WebSocket operations of INTENT §8, the event format, the strategy contract of INTENT §5 and the API-to-runner protocol. A change to one of them updates every consumer in the same change.
- **§K2.2 (P1)** Never edit a generated file by hand; change it through its generator.
- **§K2.3 (P1)** Removing or renaming a public field, event type or strategy input is a breaking change: stop for a user decision. Stored event logs and saved strategies must stay replayable.
- **§K2.4 (P1)** Every event carries the match ID, a gapless sequence number, the round number and a type.
- **§K2.5 (P1)** A strategy version is immutable: saving a change creates a new version, and a match records the versions it used.
- **§K2.6 (P1)** A change to the auction rules or to event content changes the engine version, because an identical log is promised only for the same engine version (INTENT §9.5).

## §K3. Data and persistence

- **§K3.1 (P1)** PostgreSQL is reached only by the API, through an outbound adapter behind a port. The planned access layer is Micronaut Data; do not add a second one for a single change.
- **§K3.2 (P1)** Bind every data value as a query parameter; take sort columns and identifiers from an allowlist, never from the caller.
- **§K3.3 (P1)** The schema changes only through forward-only Flyway migrations with the next free number. Never edit an applied migration.
- **§K3.4 (P1)** The event log is append-only and the single source of truth. Live view, replay, charts and scoring read from it; never store a second, independently computed result.
- **§K3.5 (P1)** The database enforces the uniqueness of match ID and sequence number.

## §K4. Hostile code and secrets

- **§K4.1 (P1)** Treat all strategy code and its output as hostile, house bots included. It gets no Java classes, network, files, environment variables, threads or processes (INTENT §9.1).
- **§K4.2 (P1)** The bot runner holds no secrets and has no database access. Never pass it a credential, a connection string or the API's environment.
- **§K4.3 (P1)** Instruction, memory and output limits apply to every execution. No configuration value, bot type or debug mode switches them off.
- **§K4.4 (P1)** Create the script context with every host permission denied and open nothing for convenience. Widening a sandbox permission is a user decision.
- **§K4.5 (P1)** State never leaks between bots, matches or rounds through the sandbox; the only carried value is the bot's own size-limited `memory`.
- **§K4.6 (P1)** A bot sees only its own state and public results, never another bot's credits, jobs or code. The same limit applies to what the API returns to a player; TODO(target): strategy privacy after a tournament (INTENT §14).
- **§K4.7 (P1)** Validate runner output as untrusted input: size, type, job ownership, price range and the total against the credits held.
- **§K4.8 (P1)** No secrets, tokens, passwords or internal URLs in code, tests, fixtures, configuration defaults or logs. Never log credentials or authorization headers.

## §K5. Match, event and API behavior

- **§K5.1 (P1)** Game outcomes never depend on wall-clock time, thread scheduling, submission order, map iteration order or locale. Fees and limits count executed statements.
- **§K5.2 (P1)** All randomness of a match comes from its seed through one explicitly passed generator. Ties are ordered by that seeded draw.
- **§K5.3 (P1)** Invalid output, an exception or an exceeded instruction limit means no bid this round plus the thinking fee; it never stops the match. The wall-clock timeout is only a safety stop, and it voids the match instead of scoring it.
- **§K5.4 (P1)** Credits, prices and fees use exact integer arithmetic, never floating point.
- **§K5.5 (P1)** Resolve a round only after every answer is collected, and append events in one deterministic order whatever the completion order of the bots.
- **§K5.6 (P1)** A WebSocket client resumes from a sequence number without a gap, duplicate or reordering, and the REST event read returns the same events in the same order.
- **§K5.7 (P2)** A slow or disconnected viewer never blocks a match: bound its buffer and let it resume from the log.
- **§K5.8 (P1)** Keep invalid, not found, conflicting, rate-limited and unavailable states distinct. Never turn a failure into an empty success and never expose raw exception text.
- **§K5.9 (P2)** Request and response bodies are records named `*Request` and `*Response`; never return a domain type or a database row.

## §K6. Runtime and deployment

- **§K6.1 (P1)** The planned local run is Docker Compose with one command (INTENT §7). A change to a port, native dependency or build input updates the image and the Compose file in the same change.
- **§K6.2 (P1)** A new environment variable has a safe default or fails at startup with a clear message, and is documented where the run instructions live.
- **§K6.3 (P1)** The runner container keeps its isolation: no network, no secrets, CPU and memory limits. Loosening any of them is a user decision.
- **§K6.4 (P2)** Health endpoints claim only what they check.

## §K7. Java and Micronaut implementation

- **§K7.1 (P1)** Use Java 25 and the Micronaut version of the build once it exists; declare versions in one place, not per module.
- **§K7.2 (P1)** Never relax a compiler, formatter or linter setting, or suppress a warning globally, to make a change pass.
- **§K7.3 (P1)** Use virtual threads for waiting and I/O. Run CPU-bound strategy execution on a bounded pool sized to the machine (INTENT §7).
- **§K7.4 (P2)** Use constructor injection; `@Inject` only to pick one of several constructors. No Lombok, no static mutable state.
- **§K7.5 (P2)** Keep `@Transactional` on the use case that owns the unit of work, never around a runner call or a whole match.
- **§K7.6 (P2)** Never block a Netty event loop thread; run blocking controller work on a virtual-thread or blocking executor.

## §K8. Repository hygiene

- **§K8.1 (P1)** Never commit `.env` files, keys, `.claude/settings.local*.json` or database dumps.
- **§K8.2 (P2)** Comments default to none; add one only for a non-obvious constraint, invariant or bug workaround, and never mention the task or the caller. Repository text is English.
- **§K8.3 (P2)** Do not check in build output, coverage output, reports or local runtime state.

## §K9. Dependencies

- **§K9.1 (P1)** Add a dependency only for a criterion that needs it, justify it in the change description, update the lockfile or version catalog, and check license and advisories.
- **§K9.2 (P1)** A new runtime dependency of the auction engine or the bot runner is a user decision: the engine stays pure and the runner's attack surface stays small.
- **§K9.3 (P2)** Vendor libraries stay inside the adapter that needs them (§K1.5); GraalJS stays inside the runner.
- **§K9.4** (P2) Before a design relies on a default, limit or lifecycle behavior of a library, confirm it in the sources or documentation of the exact version the build resolves and cite the place in the plan (K02).

## §K10. Observability

- **§K10.1 (P1)** Logs and metrics carry no credentials and no full strategy source.
- **§K10.2 (P2)** Log through SLF4J with parameters; log a failure once, at the boundary that handles it. Metric labels have bounded cardinality: no match, bot or strategy ID as a Micrometer tag.
- **§K10.3 (P2)** Measure engine time separately from strategy execution, because the target of INTENT §11 excludes strategy execution.

## §K11. Scope and compatibility

- **§K11.1 (P2)** Implement only the accepted criteria, only in the components they name. No opportunistic refactors or undocumented architecture changes. Design compliance of the code the change writes (§K13) is part of the criteria, not a refactor.
- **§K11.2 (P2)** A widened condition or newly reachable branch must be identified and reviewed as new behavior.
- **§K11.3 (P2)** Do not leave commented-out code, temporary bypasses or demo-only behavior presented as finished.
- **§K11.4 (P1)** Do not claim product, performance, determinism or sandbox qualification from compilation, health checks or fakes alone.
- **§K11.5 (P1)** Do not build what INTENT §10 lists as "Later" or "Out of scope" unless the goal names it. Credits are game points: no real money, prizes or trading.

## §K12. Documentation

- **§K12.1 (P2)** Update the document that owns the fact. `INTENT.md` records purpose, rules and open questions; the user decides on changes to it.
- **§K12.2 (P2)** When a change settles an open question of INTENT §14, report it so the user can record the decision; never settle one silently.

## §K13. Design: Clean Code, SOLID and OOP

Applies to every Java type a change adds or edits, production and test code alike. Placing and shaping new code to satisfy these rules is part of every task's scope; it is never an "opportunistic refactor" under §K11.1.

- **§K13.1 (P1)** The base package of a service holds only its application class. Inside each layer (§K1.4), group types by the feature or capability they serve (for example `match`, `tournament` or `strategy`) together with that feature's configuration, exceptions and value types. No dumping-ground packages (`util`, `common`, `helper`, `exception`, `model`, `impl`).
- **§K13.2 (P1)** Keep packages small, cohesive and acyclic. Never add a type to a package that already holds more than 15 top-level types or mixes unrelated features. Types are package-private by default; only a feature's API is `public`.
- **§K13.3 (P1)** Single Responsibility: one reason to change per class. Split a class that combines input parsing/validation, policy and I/O. Warning signs: `And`/`Manager`/`Helper`/`Util` in the name, more than about 200 lines, more than about 7 collaborators, methods that use disjoint sets of fields.
- **§K13.4 (P1)** Open/Closed: add a provider, use case or policy by adding a type that implements an existing port and registering it through configuration (§K1.8), not by extending a `switch`/`if-else` chain or copying a sibling class. When a third near-identical class would appear, extract the shared abstraction in the same change.
- **§K13.5 (P2)** Liskov Substitution: implementations honor the port's contract. No `UnsupportedOperationException` stubs, no strengthened preconditions, no caller `instanceof` checks to pick behavior.
- **§K13.6 (P2)** Interface Segregation: ports are narrow and shaped by the use case that calls them; no interface that forces empty or throwing implementations.
- **§K13.7 (P1)** Dependency Inversion: application and domain types depend on ports they own, never on framework or vendor types (§K1.5); outbound adapters implement those ports. Collaborators are injected through constructors; no `new` of infrastructure inside application or domain code, no static singletons or service locators.
- **§K13.8 (P2)** Encapsulation and Tell, Don't Ask: fields `private final` unless mutation is the point; expose behavior rather than getters for callers to compute with; no train-wreck access (`a.b().c().d()`); never leak mutable collections.
- **§K13.9 (P2)** Model domain concepts as types: records, value objects and enums for identifiers, limits, outcomes and similar values instead of raw `String`/`int`/`Map`. Validate in the constructor so invalid instances cannot exist; prefer immutability.
- **§K13.10 (P2)** Composition over inheritance and polymorphism over type switches. Use an abstract base class only for a genuine is-a relation with a shared invariant, never for code reuse alone.
- **§K13.11 (P2)** Clean functions: small, one level of abstraction, at most three parameters (introduce a parameter object beyond that), no boolean flag or output parameters, command/query separation and no hidden side effects. Names reveal intent and use one term per concept; comments carry only rationale, constraints or external contracts.
- **§K13.12 (P2)** Errors: typed exceptions belong to the feature package whose meaning they carry; return `Optional` or a typed result instead of `null` for absence; keep error handling separate from the happy path.
- **§K13.13 (P1)** Existing violations: when a task touches a package or class that already breaks §K13.1–§K13.4, the new and changed code still complies. Moving existing untouched types is a structural change the user decides: the G1 package lists it as a design-debt decision with the affected types; it is never done silently and never left unmentioned.

## Industry baseline (§K14–§K17)

_External rules, not derived from this project. Sources: Google Java Style Guide ("Google x.y"), OpenJDK Java Style Guidelines v6, AOSP Java code style, Alibaba P3C ("Huangshan" 2022), SEI CERT Oracle Coding Standard for Java (rule IDs) and Effective Java 3rd ed. (EJ item n); the research and source verification is in `.claude/skills/ma.loop/references/java-industry-baseline-sources.md`. Apply them to the lines a change writes (§K11.1, §K13.13); existing code is not a finding. When a rule in §K1–§K13 or an established in-repo pattern covers the same point, that rule or pattern wins. Points already covered elsewhere are not repeated: bound query parameters (§K3.2), no hard-coded secrets (§K4.8, §K8.1), what must never be logged (§K4.8, §K10.1), `private final` fields and no leaked mutable collections (§K13.8), `Optional` instead of `null` (§K13.12), polymorphism over type switches (§K13.4, §K13.10). No baseline rule is P1._

## §K14. Exceptions and resources

- **§K14.1 (P2)** Never `return`, `break`, `continue` or `throw` out of a `finally` block; it silently discards the pending exception or result (CERT ERR04-J; Alibaba Exception 2).
- **§K14.2 (P2)** Open every `AutoCloseable` the code owns (connections, statements, streams, readers, HTTP clients) in try-with-resources, so it is released when an exception is thrown (CERT FIO04-J; EJ 9).
- **§K14.3 (P3)** Below the top-level boundary (HTTP controller, WebSocket endpoint, scheduled job), catch the specific exceptions a call throws, not generic `Exception`/`Throwable`; a deliberate catch-all carries a comment saying why it is safe (AOSP "Don't catch generic exception").
- **§K14.4 (P3)** Do not use exceptions for ordinary control flow; test the condition instead (EJ 69).
- **§K14.5 (P3)** Never override `Object.finalize`; release resources with `close()` (Google 6.4; AOSP).

## §K15. Concurrency

Applies to executors and threads the code creates itself; Micronaut, Netty and client libraries keep managing their own pools.

- **§K15.1 (P2)** Create a platform-thread pool with `ThreadPoolExecutor` or `ScheduledThreadPoolExecutor` and an explicit thread count (plus a bounded queue for `ThreadPoolExecutor`), not `Executors.newFixedThreadPool`/`newCachedThreadPool`/`newSingleThreadExecutor`, whose unbounded queues or thread counts can exhaust memory; `Executors.newVirtualThreadPerTaskExecutor()` is allowed (Alibaba Concurrency 4).
- **§K15.2 (P2)** Name every platform thread and pool the code creates, for example `Thread.ofPlatform().name("strategy-", 0).factory()`; unnamed threads make thread dumps unreadable (Alibaba Concurrency 2).
- **§K15.3 (P2)** Call `ThreadLocal.remove()` in a `finally` block when the work finishes; pooled threads otherwise leak values into the next task (Alibaba Concurrency 1).
- **§K15.4 (P2)** Format and parse dates with `java.time` and `DateTimeFormatter`; never hold a `SimpleDateFormat`/`DateFormat` in a `static` or shared field, because it is not thread-safe (Alibaba Concurrency 5).
- **§K15.5 (P2)** Start a thread with `start()`, never by calling `Thread.run()`, which runs the work on the caller's thread (CERT THI00-J).

## §K16. Security (SEI CERT)

- **§K16.1 (P2)** Before logging externally supplied text (headers, request fields, strategy output), strip CR/LF or log it as a quoted parameter so it cannot forge log lines; what must never be logged stays with §K4.8 and §K10.1 (CERT IDS03-J).
- **§K16.2 (P2)** Never deserialize data from outside the service (HTTP bodies, runner answers, store payloads) with Java serialization (`ObjectInputStream`); parse it into a typed object with schema-checked JSON or the contract's format (CERT SER12-J).
- **§K16.3 (P3)** A new value class or record copies mutable constructor inputs (collections, arrays, `Date`), for example with `List.copyOf`; returning them unmodified is §K13.8 (CERT OBJ06-J; EJ 50).

## §K17. API design and idioms

- **§K17.1 (P2)** Never add or remove collection elements inside a for-each over that collection; use `removeIf` or `Iterator.remove()`, otherwise it throws `ConcurrentModificationException` or skips elements (Alibaba Collection 5).
- **§K17.2 (P2)** Every `switch` is exhaustive: over an enum or sealed type, prefer a `switch` expression without `default` so the compiler reports a missing case; any other `switch` has a `default`, even an empty one (Google 4.8.4.3; Alibaba Flow Control 1).
- **§K17.3 (P2)** A class that overrides `equals` also overrides `hashCode` over the same fields; prefer a record when the type is a plain value (EJ 11).
- **§K17.4 (P3)** Annotate with `@Override` wherever it is legal (Google 6.1; OpenJDK).
- **§K17.5 (P3)** `long` literals use an uppercase `L` (`3000000000L`) (Google 4.8.8).
- **§K17.6 (P3)** New names treat acronyms as words: `CpuSlice`, `botId`, `HttpClient`, not `CPUSlice` or `botID`; existing names are not renamed (Google 5.3).
- **§K17.7 (P3)** No raw generic types (`List` instead of `List<T>`) in new code (EJ 26).
- **§K17.8 (P3)** Give a collection an initial capacity when its size is known (`new ArrayList<>(ids.size())`) (Alibaba Collection 6).

## §K18. React and TypeScript arena

- **§K18.1 (P1)** One pure reducer turns events into scene state. Live view and replay use the same reducer and the same code path.
- **§K18.2 (P1)** No visual effect without a matching event: an effect is derived from reduced event state, never from a timer, a guess or a local prediction.
- **§K18.3 (P1)** Apply events in sequence order. On a gap or a reconnect ask for the first missing sequence number; never skip or invent an event.
- **§K18.4 (P2)** REST and WebSocket access lives in one API layer; components do not call `fetch` or open sockets themselves.
- **§K18.5 (P2)** Keep per-frame work out of React state: animate in the React Three Fiber frame loop through refs, and reuse geometries, materials and vectors instead of allocating each frame.
- **§K18.6 (P2)** Dispose GPU resources, sockets, workers and listeners on unmount.
- **§K18.7 (P1)** Honor `prefers-reduced-motion` (no camera moves, distortion or flashes), never repeat a flash more than three times a second, and tell bots apart by shape as well as color.
- **§K18.8 (P2)** Effects never hide credits, prices or standings; the same match stays readable as plain charts and tables.
- **§K18.9 (P2)** Particle count and post-processing drop when the frame rate falls; the target is 60 frames per second with 8 bots and usable at 30.
- **§K18.10 (P2)** TypeScript is strict. No `any`, `@ts-` or linter suppression in production code without a commented reason.
- **§K18.11 (P1)** The browser never executes a submitted strategy as part of a scored match, and renders strategy names, code and output as text, never as HTML.
