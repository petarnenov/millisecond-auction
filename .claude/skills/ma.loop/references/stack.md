# millisecond-auction stack reference

Verified from repository files on 2026-12-28. The repository holds `INTENT.md`, this delivery package, the auction rules
in the engine module and a building skeleton of the rest: a Gradle build with three Java modules and one npm project. No
CI workflow, container file or database exists. Everything marked "planned" is a proposal of `INTENT.md`, not a working
fact. The first run that adds a component replaces the matching planned row or `TODO(target)` with the verified fact and
its source file.

## Repository and architecture

- millisecond-auction: a browser arena where bots bid against each other for CPU time. Lab project, one local player.
  Remote: `github.com/petarnenov/millisecond-auction`, default branch `main`.
- Components (INTENT §7). "Skeleton" means that the module builds but holds no product behavior; "partial" means that the
  role is built except for the part marked planned. The Java base package is `io.github.petarnenov.millisecondauction`; the
  package column names the part below it.

| Component      | Directory     | Package      | Role                                                                                                  | Status   |
| -------------- | ------------- | ------------ | ----------------------------------------------------------------------------------------------------- | -------- |
| Auction engine | `engine/`     | `.engine`    | pure Java module without Micronaut: rounds, clearing price, fees, seeded ties; event creation planned | partial  |
| API            | `api/`        | `.api`       | Micronaut service: strategies, matches, tournaments, leaderboard, event log, WebSocket streaming      | skeleton |
| Bot runner     | `bot-runner/` | `.botrunner` | separate process that executes strategies; no network, no secrets, no database, CPU and memory limits | skeleton |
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
| Strategy execution | GraalJS, host access disabled, statement limit (planned)                     | TODO(target)       |
| JS package manager | npm with `package-lock.json`                                                 | the npm of the Node.js in use |
| Node.js            | runs the frontend tools; npm refuses to install with another                        | `^22.22.2 \|\| ^24.15.0 \|\| >=26.0.0`, `frontend/package.json` |
| Frontend           | React, TypeScript, Vite                                                      | 19.3.1, 6.0.3 and 8.4.6, `frontend/package.json` |
| Frontend, planned  | React Three Fiber, custom shaders, Monaco Editor                             | TODO(target)       |
| Frontend checks    | Prettier, ESLint with typescript-eslint                                      | 3.10.3, 10.17.0 and 8.78.0, `frontend/package.json` |
| Frontend tests     | Vitest, jsdom, Testing Library for React                                     | 5.1.2, 31.3.0 and 16.3.3, `frontend/package.json` |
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

`./gradlew build` includes the format check, lint, engine purity and tests. `npm run verify` runs the format check, lint,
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
- Strategy contract: INTENT §5. Event types and the runner protocol: TODO(target).

## Runtime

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
