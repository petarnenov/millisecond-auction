---
name: ma-micronaut-test-conventions
description: 'Test rules for millisecond-auction: auction rules and determinism of the pure engine, sandbox escape and limit tests for the bot runner, Micronaut API, PostgreSQL and WebSocket reconnect tests, and the event-to-scene reducer and React app. Preloaded into the test writer and with production rules into writer/reviewer.'
user-invocable: false
globs: []
---

RULEBOOK: ma-micronaut-tests@2026-12-29.1

# Test rules

These rules cover tests of the auction engine, the Micronaut API, the bot runner and the React app. Production rules are
in `ma-micronaut-conventions` (§K1–§K18). The required test subjects come from INTENT §11 and §12. Test libraries,
directories and commands are in `.claude/skills/ma.loop/references/stack.md`; what is still TODO(target) there, such as
the coverage tool, is recorded by the run that creates it.

## §T1. Test layers and locations

- **§T1.1 (P2)** Java tests live under `src/test/java` in the package of the type under test and are named `*Test`. TypeScript tests are named `*.test.ts` or `*.test.tsx`. The path guard relies on these names.
- **§T1.2 (P1)** Choose the cheapest layer that proves the behavior: engine rules as plain unit tests without a framework, use cases with fake ports, HTTP and WebSocket behavior through a Micronaut test server, SQL and migrations against a real PostgreSQL.
- **§T1.3 (P1)** Sandbox behavior is proved against the real script engine with the production limits, and process isolation against the real runner process. A mocked sandbox proves nothing about escape.
- **§T1.4 (P2)** The event-to-scene reducer is tested as a pure function without rendering. React components are queried by role or label before a test id.
- **§T1.5 (P1)** Do not disable or skip a test to pass a gate.
- **§T1.6 (P2)** Tests follow §K13: intention-revealing names, shared setup through named builders or fixtures instead of copied blocks, no test-only branches in production code.

## §T2. Required behavior and security cases

- **§T2.1 (P1)** Auction tests cover the uniform clearing price (highest losing bid), the reserve price when nothing lost, ties by seeded draw, the total bid against the credits held, deadlines met and missed, the thinking fee and bankruptcy.
- **§T2.2 (P1)** Determinism tests run the same strategy versions, configuration, engine version and seed at least twice and compare the event logs byte for byte, also with bots that answer in a different order.
- **§T2.3 (P1)** Sandbox tests assert the negative outcome for Java class access, network, files, environment variables, threads and processes, and for an infinite loop, memory exhaustion and oversized output. After each one the match continues and the bot has no bid and pays the fee.
- **§T2.4 (P1)** A test proves that the wall-clock safety stop voids the match instead of scoring it.
- **§T2.5 (P1)** Reconnect tests drop the connection in the middle of a match and assert a gapless, duplicate-free, ordered sequence that equals the REST event log.
- **§T2.6 (P1)** Visibility tests assert that a bot's input holds no other bot's credits, jobs or code.
- **§T2.7 (P1)** Reducer tests assert that live delivery and replay of the same events give the same scene state, and that an effect appears only with its event.
- **§T2.8 (P2)** Verify failure status mapping separately for invalid input, not found, conflict and unavailable, and that no raw error text reaches a client.
- **§T2.9 (P2)** One behavior per test and explicit expected values. Use parameterized tests for input matrices and near-misses for multi-condition rules.
- **§T2.10 (P2)** When a check counts or reads evidence (logs, rows, events), fail it if the read itself fails; never let a masked error or an empty read pass as a zero count.
- **§T2.11 (P3)** Tests without meaningful assertions and tests depending on external infrastructure do not count toward coverage.
- **§T2.12** (P1) When a sandbox denial test aims at a file, module, port or other target, make that target valid and reachable without the guard, so that a missing or broken target cannot pass as a refusal (K01).

## §T3. Determinism and isolation

- **§T3.1 (P1)** Unit tests use no network services, real credentials, real user data or shared external stores; use in-process fakes behind ports.
- **§T3.2 (P1)** Every test that uses randomness states its seed. A failing random case is pinned as a fixed-seed regression test.
- **§T3.3 (P2)** Inject `Clock`, randomness and configuration when behavior depends on them.
- **§T3.4 (P2)** Bind to a free port, wait with bounded deadlines instead of fixed sleeps, and release processes, ports and DOM state after each test.
- **§T3.5 (P2)** Avoid shared mutable test state; restore process-wide properties, timers and patched globals after each test.
- **§T3.6 (P2)** Performance targets of INTENT §11 are measured in a named, separate check with recorded hardware, not as a timing assertion in a unit test.

## §T4. Fixtures and secrets

- **§T4.1 (P1)** No real credentials, private keys, personal data or internal URLs in fixtures.
- **§T4.2 (P1)** Hostile sample strategies are inert text fixtures: they run only inside the sandbox under test, never in the test process or in the browser.
- **§T4.3 (P2)** A changed golden event log is a behavior change: name the rule that changed and the new engine version (§K2.6); never regenerate it only to make a test pass.
- **§T4.4 (P2)** Before deleting or renaming a fixture, search all tests and configuration for references.
- **§T4.5 (P2)** Keep test-only configuration in test resources; never put test credentials or permissive sandbox settings into production configuration.

## §T5. Coverage

- **§T5.1 (P1)** No coverage tool or threshold is configured yet (TODO(target)). Once one exists, never lower it or widen an exclusion list to pass.
- **§T5.2 (P1)** Until a tool measures it, report coverage as `unavailable` and give a map from every changed branch and criterion to the test that covers it. An uncovered changed branch is a finding.
- **§T5.3 (P2)** Never describe an estimate or a hand count as measured coverage.
- **§T5.4 (P2)** Shaders, camera work and visual effects need named visual evidence when a criterion depends on them; the state that drives them is covered through the reducer.
- **§T5.5 (P2)** Configuration, image and workflow changes need named validation evidence; do not label them coverage.

## §T6. Regression discipline

- **§T6.1 (P2)** For a reported bug, write a regression test that fails on the base revision for the stated reason and passes on the fix, using a detached worktree when needed.
- **§T6.2 (P2)** Pin existing behavior that a changed method or branch must preserve, unless an existing test already proves it.
- **§T6.3 (P1)** Every sandbox escape or determinism break that is found becomes a permanent regression test.
- **§T6.4 (P3)** Add a comment only when the test name cannot preserve the reason for a regression guard; it follows §K8.2.

## §T7. Production testability

- **§T7.1 (P2)** Keep decisions in the engine, use cases and the reducer; reach every external system through a port so tests can substitute a fake.
- **§T7.2 (P1)** The engine takes the seed, configuration and bot answers as input and reads no clock, environment or global state.
- **§T7.3 (P2)** The React app reaches the network only through its API layer, so tests replace that boundary.
- **§T7.4 (P3)** Production code must not detect test execution or weaken a limit when tests run.

## §T8. Commands and evidence

- **§T8.1 (P1)** Use only commands listed in `.claude/skills/ma.loop/references/stack.md` or present in the build files; do not invent a task or script name.
- **§T8.2 (P2)** The final gates and their order are in stack.md; the loop runs them once on the settled change. Do not claim a gate passed unless it ran against the settled tree.
- **§T8.3 (P2)** Do not run a build in a project another agent is building; record each command, its result and the tested revision.
