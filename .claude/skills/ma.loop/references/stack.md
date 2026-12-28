# millisecond-auction stack reference

Verified from repository files on 2026-12-28. The repository holds `INTENT.md`, this delivery package, the auction
engine, the strategy sandbox and a building skeleton of the rest: a Gradle build with three Java modules and one npm
project. No CI workflow, container file or database exists. Everything marked "planned" is a proposal of `INTENT.md`, not
a working fact. The first run that adds a component replaces the matching planned row or `TODO(target)` with the verified
fact and its source file.

## Repository and architecture

- millisecond-auction: a browser arena where bots bid against each other for CPU time. Lab project, one local player.
  Remote: `github.com/petarnenov/millisecond-auction`, default branch `main`.
- Components (INTENT §7). "Skeleton" means that the module builds but holds no product behavior; "built" means that the
  role is implemented. The Java base package is `io.github.petarnenov.millisecondauction`; the
  package column names the part below it.

| Component      | Directory     | Package      | Role                                                                                                  | Status   |
| -------------- | ------------- | ------------ | ----------------------------------------------------------------------------------------------------- | -------- |
| Auction engine | `engine/`     | `.engine`    | pure Java module without Micronaut: rounds, clearing price, fees, seeded ties, event log, standings   | built    |
| API            | `api/`        | `.api`       | Micronaut service: strategies, matches, tournaments, leaderboard, event log, WebSocket streaming      | skeleton |
| Bot runner     | `bot-runner/` | `.botrunner` | separate process that executes strategies; no network, no secrets, no database, CPU and memory limits | sandbox built, process planned |
| React app      | `frontend/`   | none         | editor, live arena, replay; one reducer turns events into scene state                                 | skeleton |
| PostgreSQL     | TODO(target)  | none         | behind the API only                                                                                   | planned  |

- Dependencies between modules: `api` depends on `engine`. `engine` depends on nothing: `:engine:verifyEnginePurity`, part
  of `check`, fails when its production classpath or annotation processors hold any dependency, or when those of its
  tests hold Micronaut, another module or a local file.
- There is no ADR directory. The design record is `INTENT.md`.

## Toolchain

| Area               | Choice                                                                       | Version and source |
| ------------------ | ---------------------------------------------------------------------------- | ------------------ |
| Java               | Gradle toolchain; the JDK on `PATH` has the same major version               | 25, `gradle/libs.versions.toml` |
| Java build tool    | Gradle wrapper, Kotlin DSL                                                   | 9.9.4, `gradle/wrapper/gradle-wrapper.properties` |
| Backend            | Micronaut with Netty, Micronaut Serialization, Logback                       | platform 5.2.11, Gradle plugin 5.1.0, `gradle/libs.versions.toml` |
| Backend, planned   | Micronaut Data, Flyway, WebSocket, Micrometer                                | TODO(target)       |
| Java format        | Spotless with google-java-format; ktlint for the Gradle scripts              | 8.12.0, 2.0.0 and 1.8.0, `gradle/libs.versions.toml` |
| Java tests         | JUnit, Micronaut Test                                                        | 6.1.3 in `gradle/libs.versions.toml`; Micronaut Test from the platform |
| Strategy execution | GraalJS on the GraalVM polyglot API, community edition, bot runner only      | 25.0.5.1, `gradle/libs.versions.toml` |
| JS package manager | npm with `package-lock.json`                                                 | the npm of the Node.js in use |
| Node.js            | runs the frontend tools; npm refuses to install with another                        | `^22.22.2 \|\| ^24.15.0 \|\| >=26.0.0`, `frontend/package.json` |
| Frontend           | React, TypeScript, Vite                                                      | 19.3.1, 6.0.3 and 8.4.6, `frontend/package.json` |
| Frontend, planned  | React Three Fiber, custom shaders, Monaco Editor                             | TODO(target)       |
| Frontend checks    | Prettier, ESLint with typescript-eslint                                      | 3.10.3, 10.17.0 and 8.78.0, `frontend/package.json` |
| Frontend tests     | Vitest, jsdom, Testing Library for React                                     | 5.1.2, 31.3.0 and 16.3.3, `frontend/package.json` |
| Error tracking     | Arguslog: `java-sdk-micronaut` in the API, `@arguslog/sdk-react` in the frontend | 3.0.0, `gradle/libs.versions.toml`; 2.0.2, `frontend/package.json` |
| Local run          | Docker Compose, one command (planned)                                        | TODO(target)       |

TypeScript stays below 6.1.0 because typescript-eslint 8.78.0 supports no later version.
Node.js 18 or newer runs the delivery package scripts; Python 3 runs the Claude path guard.

## Commands

These commands are verified. Run them from the repository root.

| Purpose                 | Java                                            | Frontend                                   |
| ----------------------- | ----------------------------------------------- | ------------------------------------------ |
| Install                 | none, the wrapper downloads Gradle              | `npm ci --prefix frontend`                 |
| Build and test          | `./gradlew build`                               | `npm run verify --prefix frontend`         |
| Format                  | `./gradlew spotlessApply`                       | `npm run format --prefix frontend`         |
| Format check            | `./gradlew spotlessCheck`                       | `npm run format:check --prefix frontend`   |
| Lint                    | `./gradlew testClasses` (javac, warnings fail)  | `npm run lint --prefix frontend`           |
| Typecheck               | `./gradlew testClasses`                         | `npm run typecheck --prefix frontend`      |
| Unit tests              | `./gradlew test`                                | `npm run test --prefix frontend`           |
| Performance check       | `./gradlew :engine:performanceTest`             | none                                       |

`./gradlew build` includes the format check, lint, engine purity and tests, but not the performance check, which prints the
time of a default match and fails above 2 seconds. `npm run verify` runs the format check, lint,
typecheck, tests and the production build.

| Purpose                 | Command                                                                       |
| ----------------------- | ----------------------------------------------------------------------------- |
| Loop tooling tests      | `node --test <file>` for `.claude/skills/ma.*/scripts/*.test.mjs`            |
| Pre-flight              | `sh .claude/skills/ma.loop/scripts/ma-node.sh preflight.mjs --module all --host <host>` |
| Render agent adapters   | `node .claude/skills/ma.loop/scripts/render-agents.mjs` (`--check` for drift) |

TODO(target): integration, end-to-end and run commands. A run that adds a build manifest also records its commands,
versions and path here, registers it in the `PROJECTS` table of `scripts/preflight.mjs` (pre-flight reports `stale` until
then) and checks that `.claude/hooks/path-guard.py` accepts its commands.

Final gates of the delivery loop, from the repository root of the settled change, in this order; skip a line only when
the change touches none of its inputs and record that reason:

1. Loop tooling tests, when the change touches `.claude/`, `.codex/`, `.agents/` or `.github/`
2. Format, lint and typecheck: part of the commands of gates 3 and 4
3. Java build and tests: `./gradlew build`
4. Frontend tests and build: `npm run verify --prefix frontend`, after `npm ci --prefix frontend` in a fresh worktree
5. TODO(target): end-to-end check, when a criterion needs that path

A gate that does not exist yet is reported as `unavailable`, never as passed.

Tree fingerprint (identifies the tree a gate tested; run logs are excluded), from the repository root:
`{ git rev-parse HEAD; git diff HEAD --binary -- . ':!.claude/goal-runs'; git ls-files -z --others --exclude-standard -- . ':!.claude/goal-runs' | xargs -0 shasum; } | shasum | cut -c1-12`.
A gate result is reused while the fingerprint is unchanged.

## Tests and coverage

- INTENT §11 requires automated tests for auction rules, ties, budgets and deadlines; identical logs for repeated seeds;
  sandbox escape attempts, infinite loops, memory exhaustion and oversized output; reconnecting in the middle of a match;
  and the event-to-scene reducer.
- Coverage tools and thresholds: TODO(target). Until then report coverage as `unavailable` and give a
  changed-branch-to-test map.
- Performance targets (INTENT §11): a default match resolves in under 2 seconds without strategy execution; the arena
  holds 60 frames per second with 8 bots and stays usable at 30; live events arrive within 200 ms at the 95th percentile
  on a local network.

## Architecture and security invariants

From INTENT §9 unless noted:

- Strategy code is hostile: no Java classes, network, files, environment variables, threads or processes.
- The bot runner holds no secrets and has no database access.
- Instruction, memory and output limits always apply, house bots included.
- Outcomes never depend on wall-clock time; the wall-clock timeout is a safety stop that voids the match.
- The same strategy versions, configuration, engine version and seed give a byte-identical event log.
- No visual effect without a matching event.
- Credits are game points: no real money, prizes or trading.
- The event log is the single source of truth, with gapless sequence numbers per match (INTENT §7, §8).
- Strategy versions are immutable (INTENT §8); a bot sees only its own state and public results (INTENT §5).

## Contracts

- Planned REST and WebSocket operations: the table of INTENT §8.
- Strategy contract: INTENT §5, as Java types in `.botrunner.strategy`. Runner protocol: TODO(target).
- Strategy sandbox, `StrategySandbox` in `.botrunner.sandbox`: `decide` runs one call in a fresh script context without
  host access, clock or randomness and returns `Decided` or `Failed` with the number of executed statements. `Failed` has a
  reason only, never an error text: `INVALID_OUTPUT`, `EXCEPTION` or `LIMIT_EXCEEDED`.
- Limits of one call (`SandboxLimits.DEFAULT`): 100,000 statements, 256 MB allocated memory, call depth 1,000, source of
  65,536 characters, `bids` of 16,384 and `memory` of 4,096 characters as JSON text. Inside the language a string over
  65,536 characters or a typed array over 1,000,000 elements is a RangeError that the strategy can catch.
- Two provisional deviations from INTENT, accepted for issue #4:
  - INTENT §9.5: the memory limit counts allocated bytes, garbage included. A call very close to 256 MB can pass in one run
    and stop in another, and an exhausted shared heap can fail a concurrent call that is not at fault.
  - INTENT §9.4: a call stopped by the memory limit or an exhausted stack is charged all 100,000 statements, not the
    statements it executed.
- An exhausted stack stops the call when its error passes through a strategy statement or function. A built-in that is itself
  a promise reaction, as in `promise.then(JSON.stringify)`, only rejects the promise; the call continues at its real count.
- The statement limit does not bound the time inside one built-in, and heavy work inside built-ins costs few statements.
  `Array.prototype.indexOf` on an array-like of length 2^53 - 1 cannot be cancelled inside the process.
- The GraalJS version and the limits influence counts and results. A change to either can change an event log, so the
  component that runs matches has to tie them to the engine version.
- Event log, written by `EventLogSerializer` of the engine: JSON Lines in UTF-8, one event per line, each line ends with
  LF, no spaces, fixed key order, integers in decimal. JavaScript reads integers exactly only up to 2^53 - 1.
- Every event starts with `match` (UUID), `sequence` (from 1, gapless), `round` and `type`. The match ID is an input of the
  engine: logs are byte-identical for the same match ID, and otherwise equal matches differ only in `match`.
- Event types, with their fields after `type`. `bot` is a seat number and `job` a job number:

| Type                   | Fields                                                                                               | Appears |
| ---------------------- | ---------------------------------------------------------------------------------------------------- | ------- |
| `MATCH_STARTED`        | `engineVersion`, `bots`, `cores`, `rounds`, `virtualMillisPerSlice`, `startingCredits`, `reservePrice` | first event, round 0 |
| `JOB_ARRIVED`          | `job`, `size`, `deadline`, `reward`                                                                  | once per job, for all bots |
| `BID_SUBMITTED`        | `bot`, `job`, `price`                                                                                | per accepted bid |
| `DECISION_FAILED`      | `bot`, `reason`: `INVALID_OUTPUT`, `EXCEPTION` or `LIMIT_EXCEEDED`                                   | instead of the bids of a bot |
| `CLEARING_PRICE_SET`   | `price`                                                                                              | every round |
| `BID_WON`              | `bot`, `job`, `price`, `paid`                                                                        | per won slice, in rank order |
| `BID_LOST`             | `bot`, `job`, `price`                                                                                | per lost bid, in rank order |
| `JOB_COMPLETED`        | `bot`, `job`, `reward`                                                                               | per finished job |
| `DEADLINE_MISSED`      | `bot`, `job`                                                                                         | per missed job |
| `THINKING_FEE_CHARGED` | `bot`, `fee`: the credits really taken                                                               | when the fee is above 0 |
| `BOT_BANKRUPT`         | `bot`                                                                                                | when a bot leaves the arena |
| `MATCH_ENDED`          | `winners`: seat numbers, may be empty                                                                | last event, last round |

- Inside a round the events follow the order of this table; the four types from `JOB_COMPLETED` to `BOT_BANKRUPT` are
  grouped per bot. Bots follow in seat order and the jobs of a bot in arrival order.
- A change to the auction rules or to event content raises `EngineVersion.CURRENT`.
- The log names no strategy version. The match record of issue #8 has to keep the version of every seat (INTENT §6, bot
  identity).

## Measured stability of statement counting

Input for the open question of INTENT §14, which stays open. Measured by `StatementCountTest` on one development machine
with GraalJS 25.0.5.1: 4 test runs, each with 3 cold, 20 warm and 8 concurrent calls per strategy.

| Strategies | Counted statements | Charged statements |
| ---------- | ------------------ | ------------------ |
| Sample of INTENT §5, busy sample, uncaught error | 7, 3,915 and 34, always equal | the same |
| Endless loops | 100,000, always equal | the same |
| Endless recursion | 1,000, always equal | the same |
| Exhausted stack inside a built-in | 99,002 and 99,003, always equal | 100,000 |
| Exhausted stack in a built-in that is a promise reaction | 99,004, always equal | the same |
| One huge allocation, BigInt growth | 1 and 49, always equal | 100,000 |
| Loops stopped by the memory limit | varies: 1,337-1,341, 61,334-62,920 and 86,607-88,016 | 100,000 |

The charged count was identical in every run. The counted statements varied only where the memory limit stopped a loop.

## Runtime

- The sandbox needs at least 512 MB of heap for one call and about 256 MB more for each further concurrent call.
- Error tracking is optional. The API reads `ARGUSLOG_DSN` and `GIT_SHA` (release) from its environment; the frontend
  build reads `VITE_ARGUSLOG_DSN` and `VITE_APP_RELEASE`, locally from the ignored `frontend/.env.local`. Without a DSN
  it is off. The engine and the bot runner never get it.
- Planned: Docker Compose with one command for the local run. Images, ports, environment variables and health
  endpoints: TODO(target).
- Public multi-tenant hosting and multi-region deployment are out of scope (INTENT §10).

## Branches, commits and tracker

- `main` is the only branch. Branch protection and Pull Request rules: TODO(target).
- No file states a message rule; the package falls back to Conventional Commits.
- Issue tracker: GitHub Issues of `petarnenov/millisecond-auction`. No Jira project or Confluence space is documented.

## Open product questions

INTENT §14 leaves these to the user; never settle one inside a run:

- statement counting in GraalJS or WebAssembly metering as the basis of the fee;
- isolation of the runner beyond a separate process and container limits;
- the level of the thinking fee;
- accounts or one local player;
- privacy of submitted strategies;
- the rating method of the leaderboard.

Do not invent commands, versions, environments, dates or readiness claims; record `TODO(target)` where a task needs one.
