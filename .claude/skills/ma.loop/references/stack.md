# millisecond-auction stack reference

Verified from repository files on 2026-12-29. The repository holds `INTENT.md`, this delivery package, the auction
engine, the bot runner with its protocol and a building skeleton of the rest: a Gradle build with four Java modules and
one npm project; the API has a PostgreSQL schema, the operations of strategies, practice matches, tournaments and the
leaderboard and the live event stream, and the frontend shows a live or finished match in a 3D arena, on a timeline and in
plain tables, has a strategy editor, submits a saved strategy to a tournament and shows tournaments and the leaderboard.
Docker Compose runs all of it locally. No CI workflow exists. Everything marked "planned" is a proposal of
`INTENT.md`, not a working fact. The first run that adds a component replaces the matching planned row or `TODO(target)`
with the verified fact and its source file.

## Repository and architecture

- millisecond-auction: a browser arena where bots bid against each other for CPU time. Lab project, one local player.
  Remote: `github.com/petarnenov/millisecond-auction`, default branch `main`.
- Components (INTENT §7). "Skeleton" means that the module builds but holds no product behavior; "built" means that the
  role is implemented. The Java base package is `io.github.petarnenov.millisecondauction`; the
  package column names the part below it.

| Component      | Directory     | Package      | Role                                                                                                  | Status   |
| -------------- | ------------- | ------------ | ----------------------------------------------------------------------------------------------------- | -------- |
| Auction engine | `engine/`     | `.engine`    | pure Java module without Micronaut: rounds, clearing price, fees, seeded ties, event log, standings   | built    |
| API            | `api/`        | `.api`       | Micronaut service: strategies, matches, tournaments, leaderboard, event log, WebSocket streaming      | runner adapter, house bots, house match command, strategy, match, tournament and leaderboard operations and live event stream built |
| Runner protocol | `runner-protocol/` | `.runnerprotocol` | strategy contract types and the messages between the API and the bot runner                  | built    |
| Bot runner     | `bot-runner/` | `.botrunner` | separate process that executes strategies; no network, no secrets, no database, CPU and memory limits | process and container with limits built |
| React app      | `frontend/`   | none         | editor, live arena, replay; one reducer turns events into scene state                                 | event reducer, event feed, plain 2D view, 3D arena, replay, strategy editor, tournament page and leaderboard page built |
| PostgreSQL     | `api/src/main/resources/db/migration/` | none | behind the API only                                                                      | schema of strategies, matches, events and tournaments built; the local run brings the server |

- Dependencies between modules: `api` depends on `engine` and `runner-protocol`, `bot-runner` on `runner-protocol`. No
  module depends on `bot-runner`; the API tests and the house match command start its installed distribution as a
  process. `runner-protocol` depends on nothing. `engine` depends on nothing: `:engine:verifyEnginePurity`, part of `check`, fails when its production classpath
  or annotation processors hold any dependency, or when those of its tests hold Micronaut, another module or a local file.
- There is no ADR directory. The design record is `INTENT.md`.

## Toolchain

| Area               | Choice                                                                       | Version and source |
| ------------------ | ---------------------------------------------------------------------------- | ------------------ |
| Java               | Gradle toolchain; the JDK on `PATH` has the same major version               | 25, `gradle/libs.versions.toml` |
| Java build tool    | Gradle wrapper, Kotlin DSL                                                   | 9.9.4, `gradle/wrapper/gradle-wrapper.properties` |
| Backend            | Micronaut with Netty, Micronaut Serialization, Logback                       | platform 5.2.11, Gradle plugin 5.1.0, `gradle/libs.versions.toml` |
| Database access    | Micronaut Data JDBC, Hikari, Flyway, PostgreSQL driver                       | 5.2.5, 7.2.1, 8.1.1 (Flyway 12.11.0) and 42.7.13, all from the platform |
| Metrics            | Micrometer, Micronaut management                                             | 6.1.2 and 5.2.30, from the platform |
| WebSocket          | `micronaut-websocket`                                                        | 5.2.30, from the platform |
| Java format        | Spotless with google-java-format; ktlint for the Gradle scripts              | 8.12.0, 2.0.0 and 1.8.0, `gradle/libs.versions.toml` |
| Java tests         | JUnit, Micronaut Test                                                        | 6.1.3 in `gradle/libs.versions.toml`; Micronaut Test from the platform |
| Database tests     | Testcontainers with `postgres:17.12-alpine3.25`                              | 2.0.5, from the platform; the image in `TestDatabase` |
| Strategy execution | GraalJS on the GraalVM polyglot API, community edition, bot runner only      | 25.0.5.1, `gradle/libs.versions.toml` |
| JS package manager | npm with `package-lock.json`                                                 | the npm of the Node.js in use |
| Node.js            | runs the frontend tools; npm refuses to install with another                        | `^22.22.2 \|\| ^24.15.0 \|\| >=26.0.0`, `frontend/package.json` |
| Frontend           | React, TypeScript, Vite                                                      | 19.3.1, 6.0.3 and 8.4.6, `frontend/package.json` |
| Code editor        | Monaco Editor                                                                | 0.58.0, `frontend/package.json` |
| 3D arena           | three, `@react-three/fiber`, custom shaders                                  | 0.188.0 and 9.8.2, `frontend/package.json` |
| Frontend checks    | Prettier, ESLint with typescript-eslint                                      | 3.10.3, 10.17.0 and 8.78.0, `frontend/package.json` |
| Frontend tests     | Vitest, jsdom, Testing Library for React                                     | 5.1.2, 31.3.0 and 16.3.3, `frontend/package.json` |
| Error tracking     | Arguslog: `java-sdk-micronaut` in the API, `@arguslog/sdk-react` in the frontend | 3.0.0, `gradle/libs.versions.toml`; 2.0.2, `frontend/package.json` |
| Local run          | Docker Compose, one command                                                  | `compose.yaml`; images below |
| Images             | `eclipse-temurin` for build and run, `node` for the frontend build, `nginx`, `postgres` | 25.0.5.1_2 (`jdk`, `jre-alpine`), 24.22.1-alpine, 1.30.9-alpine, 17.12-alpine3.25; `Dockerfile`, `frontend/Dockerfile`, `compose.yaml` |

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
| Performance check, match | `./gradlew :engine:performanceTest`            | none                                       |
| Performance check, live events | `./gradlew :api:performanceTest`, needs Docker | none                                 |
| Run the API             | `./gradlew :api:run`, with the three `DATABASE_*` variables set | none                        |
| Run the app             | none                                            | `npm run dev --prefix frontend`, needs the running API |
| Run everything in containers | `docker compose up --build --wait`, then <http://localhost:8088>; `docker compose down` stops it | the same command |
| House match             | `./gradlew -q :api:playHouseMatch --args="<seed> <credits>/<instructions>"` | none           |

`./gradlew build` needs a running Docker since issue #7: the API tests start one PostgreSQL container per test JVM. Without
Docker they fail; they are not skipped.

`./gradlew build` includes the format check, lint, engine purity and tests, but not the two performance checks. The one of
the engine prints the time of a default match and fails above 2 seconds; the one of the API prints the latency of live
events and fails when its 95th percentile reaches 200 ms. `npm run verify` runs the format check, lint,
typecheck, tests and the production build.

| Purpose                 | Command                                                                       |
| ----------------------- | ----------------------------------------------------------------------------- |
| Loop tooling tests      | `node --test <file>` for `.claude/skills/ma.*/scripts/*.test.mjs`            |
| Pre-flight              | `sh .claude/skills/ma.loop/scripts/ma-node.sh preflight.mjs --module all --host <host>` |
| Render agent adapters   | `node .claude/skills/ma.loop/scripts/render-agents.mjs` (`--check` for drift) |

TODO(target): end-to-end command. A run that adds a build manifest also records its commands,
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

- The REST operations and the live event stream of INTENT §8 exist, see "Strategies and database", "Matches",
  "Tournaments and leaderboard" and "Live event stream".
- Strategy contract: INTENT §5, as Java types in `.runnerprotocol.strategy`.
- Runner protocol, version 2, written by `RequestCodec` and `ResponseCodec` in `.runnerprotocol.message`: one connection to
  a Unix domain socket carries one request and one response. Numbers are big-endian; a text is its length in UTF-16 units
  as an int, then the units; an optional amount is a boolean, then the long when present.
  - Request: version byte; limits (statements and allocated bytes as longs; call depth, source, `bids` and `memory` length
    as ints); source text; round (int), credits (long), cores (int); job count, then id, remaining and deadline (ints) and
    reward (long) per job; optional last clearing price; memory text.
  - Response: version byte; kind byte. Kind 1, decided: bid count, then job (int) and price (long) per bid; memory text;
    executed statements (long). Kind 2, failed: reason byte (1 `INVALID_OUTPUT`, 2 `EXCEPTION`, 3 `LIMIT_EXCEEDED`,
    4 `SYNTAX_ERROR`, 5 `MISSING_DECIDE`); executed statements (long). The engine sees 4 and 5 as `EXCEPTION`, so they never
    show in an event log.
  - Both readers check every length and count; a request holds at most 100,000 jobs. A request that is
    malformed or has a limit above `StrategyLimits.DEFAULT` gets no response: the runner closes the connection.
- Lease, the way the API holds a runner that it does not start itself: a second Unix domain socket of the runner. The runner
  accepts one lease connection, writes `READY` and a line feed into it (`RunnerHandshake.READY_LINE`) and halts with exit
  code 3 when that connection ends, for whatever reason. The API ends the connection to end the runner, and sees a runner that
  died by the same end. It retries a missing socket, a refused connection and an end before `READY` for the 10 seconds of
  the start timeout; any other line is a failure at once.
- `RunnerDecisionPort` in `.api.adapter.out.runner` is the decision port of one match and keeps the memory of its bots. A
  typed failure is a failed turn. An answer that stays unknown (crash, malformed response, failed start, or not all answers
  within the safety stop of 10 seconds per round) ends the runner process and throws `MatchVoidedException`. An amount above
  2^53 - 1 throws the same exception before the runner is asked.
- Strategy sandbox, `StrategySandbox` in `.botrunner.sandbox`: `decide` runs one call in a fresh script context without
  host access, clock or randomness and returns `Decided` or `Failed` with the number of executed statements. `Failed` has a
  reason only, never an error text: `INVALID_OUTPUT`, `EXCEPTION`, `LIMIT_EXCEEDED`, `SYNTAX_ERROR` (the parse before the run
  failed; a `SyntaxError` of running code is an `EXCEPTION`) or `MISSING_DECIDE`.
- Limits of one call (`StrategyLimits.DEFAULT`): 100,000 statements, 256 MB allocated memory, call depth 1,000, source of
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
- The GraalJS version and the limits influence counts and results. A change to either can change an event log, so a test
  of the API ties both to the engine version: when it fails, `EngineVersion.CURRENT` has to be raised with the change.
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
- The log names no strategy version. The table `match_seats` keeps the version of every seat (INTENT §6, bot identity).

## Strategies and database

| Operation | Answer |
| --------- | ------ |
| `POST /api/strategies` `{name, code}` | 201 `{strategyId, versionId, versionNumber}`; every save adds a version |
| `POST /api/strategies/validate` `{code}` | 200 `{valid, rounds, problem: {code, round}}`, `problem` only when invalid; nothing is stored |
| `GET /api/strategies` | 200, the latest version of every strategy: `strategyId`, `name`, `origin` (`HOUSE` or `PLAYER`), `versionId`, `versionNumber`; never code |
| `GET /metrics` | meters of HTTP, JVM and connection pool |
| `GET /health` | 200 `{status: "UP"}` or 503 `{status: "DOWN"}` for the process and the database, without details; every other management endpoint is off |

- Errors have the body `{code, message}` with a fixed text: 400 `INVALID_REQUEST`, 404 `NOT_FOUND` or `STRATEGY_NOT_FOUND`,
  409 `HOUSE_STRATEGY` or `EVENTS_UNAVAILABLE`, 503 `VALIDATION_UNAVAILABLE` or `STORE_UNAVAILABLE`, 500 `INTERNAL_ERROR`,
  other statuses `REQUEST_REFUSED`. Causes go to the log.
- Tables `strategies` and `strategy_versions` (`V1__strategies.sql`). A trigger rejects UPDATE, DELETE and TRUNCATE on
  `strategy_versions`, for the owner of the table too, as long as nobody disables it.
- Save accepts code that is not valid, up to 65,536 characters. Neither operation accepts NUL or an unpaired surrogate.
- The API needs `DATABASE_URL` (JDBC), `DATABASE_USERNAME`, `DATABASE_PASSWORD` and exactly one of `BOT_RUNNER_LIB` (the
  `lib` directory of the installed runner, started as a child process; `:api:run` sets it) and `BOT_RUNNER_SOCKETS` (the
  directory with the sockets of the runner containers). None has a default in the API; a missing one, or both runner
  settings together, stops the start and is named. Flyway migrates at startup.
- The runner gets none of these: its environment is empty and its libraries hold no database driver. It still runs as the
  same operating system user as the API; in the containers it is a user with the same number, see "Local run".
- A store that cannot be reached is answered after up to 30 seconds, the default connection timeout of the pool.
- The API and the runner have to be installed together, because the protocol version has to match.
- Provisional choices of issue #7, pending a decision of the user:
  - The runner names a syntax error and a missing `decide` as reasons of their own.
  - `GET /api/strategies`, which INTENT §8 does not list, makes the house bots selectable.
  - House bots are stored as strategy versions at startup; a changed house bot gets a new version.
  - The name identifies a strategy, and the name of a house bot is refused. Names differ in upper and lower case.
  - A validation plays 5 rounds against Greedy: 4 cores, 1,000 credits, reserve price 1, a job every round, size 2-6, slack
    2-8, reward 5-20 per slice, seed 1, no thinking fee. It stops at the first failed round. A strategy that goes bankrupt
    is valid, with fewer rounds. One validation runs at a time.
  - A validation without a result, the safety stop included, is 503 and never a judgment of the strategy.
  - The new dependencies, and Docker as a condition of `./gradlew build`.

## Matches

| Operation | Answer |
| --------- | ------ |
| `POST /api/matches` `{strategyVersionIds, seed, thinkingFee: {credits, instructions}}` | 201 `{matchId}` as soon as the match is stored; it is played afterwards |
| `GET /api/matches/{id}` | 200 `{matchId, status, standings, codeHashes}`; `status` is `RUNNING`, `FINISHED` or `VOID`; `codeHashes` in every status: the SHA-256 of the UTF-8 code of each seat, 64 hex characters, the first seat first; `standings` only when `FINISHED`: `seat`, `strategyVersionId`, `credits`, `bankrupt` in the order of the engine |
| `GET /api/matches/{id}/events?from={sequence}` | 200 `application/x-ndjson`, the lines of the event log from that sequence on; `from` is 1 when absent, and the answer is empty beyond the end; 409 unless `FINISHED` |

- 2 to 8 version IDs, repeats allowed; the position is the seat. The seed lies within ±(2^53 - 1). `credits` is 0 to
  2^53 - 1 and `instructions` 1 to 2^53 - 1. Every field is required, and numbers have to be whole JSON numbers.
- Tables `matches`, `match_seats` and `match_events` (`V2__matches.sql`). A row of `matches` holds the engine version, the
  seed, the fee, the format and the economy, so a match can be played again. An event needs its predecessor through a foreign key,
  so a stored log has no gap. A trigger rejects UPDATE, DELETE and TRUNCATE on `match_events`.
- The log, the standings and `FINISHED` are stored in one transaction. A match without a result is `VOID` and has neither
  log nor standings; the cause goes to the API log only.
- Matches are played one at a time in the order of their start, in a runner process of their own; validations use another.
  The queue has no limit and is not stored.
- Run one API process per database: a start marks every match that is still `RUNNING` as `VOID`. A stop voids the match that
  is being played; the waiting ones stay `RUNNING` until the next start.
- Provisional choices of issue #8, pending a decision of the user:
  - A start does not wait for the result, and the client polls the status.
  - The bots are chosen by strategy version ID, and the position in the list is the seat.
  - The thinking fee is a required part of the request, an addition to the issue; its level stays open (INTENT §14).
  - Matches use the economy of the house match.
  - The events are JSON Lines, as the engine writes them, and are readable only when the match is `FINISHED`.
  - Matches wait for each other, so a result within seconds needs that no other match is waiting.
  - Every match without a result is `VOID`, whatever the cause, and one API process per database is assumed.
  - The tie of the GraalJS version and the limits to the engine version is a test.
  - The standings are stored with the match and name the strategy version, not the strategy.

## Tournaments and leaderboard

| Operation | Answer |
| --------- | ------ |
| `POST /api/tournaments` `{strategyVersionIds, seed, thinkingFee: {credits, instructions}}` | 201 `{tournamentId}` as soon as the tournament and all its matches are stored; they are played afterwards |
| `GET /api/tournaments/{id}` | 200 `{tournamentId, status, strategyVersionIds, seed, thinkingFee, matches}`; `status` is `RUNNING` while one of its matches is, else `FINISHED`; each match has `matchId`, `status`, `seed`, `strategyVersionIds` in seat order and `winners`, version IDs that are empty unless the match is `FINISHED` with a solvent bot |
| `GET /api/leaderboard` | 200, the highest rating first: `strategyId`, `name`, `origin`, `versionId`, `versionNumber`, `rating`, `history` with `tournamentId` and `rating`, the oldest tournament first |

- 2 to 8 different version IDs; seed and fee have the ranges of a match. Every pair plays one match of two bots, in the
  order of the circle method (`RoundRobin`), and the earlier participant of the request has seat 1.
- The match seeds come from one `java.util.Random` made from the tournament seed, `nextLong() >>> 11` per match in schedule
  order. The answer of `GET /api/tournaments/{id}` holds the body that repeats the tournament; its logs are identical, apart
  from the match IDs, for the same engine version and economy.
- Tables `tournaments`, `tournament_participants` and `tournament_matches` (`V3__tournaments.sql`). The column `number` fixes
  the order in which tournaments are rated. No rating is stored.
- The leaderboard is calculated at every read, by one SQL statement and the class `Elo`: start 1500, factor 32, a win counts
  1, a draw 0.5. It takes the `FINISHED` matches of tournaments without a `RUNNING` match, by tournament number and position.
  Ratings are rounded for the answer only. Equal rounded ratings are ordered by name, then by version number.
- When the queue refuses a match because the API is stopping, the answer is 500 although the tournament is stored; the next
  start marks its waiting matches `VOID`.
- Measured in the local run on 2026-12-29: 10 matches took 7 seconds and 28 matches 11 seconds.
- Provisional choices of issue #15, pending a decision of the user:
  - The ratings are Elo with the values above; the rating method stays open (INTENT §14).
  - A rating belongs to a strategy version, and a tournament match is one duel per pair.
  - The leaderboard is always calculated again from the stored results, so there is no table for ratings.
  - 2 to 8 different versions take part, so at most 28 matches; two versions of one strategy may take part.
  - A void match is skipped and not repeated. A version without a scored match is not listed.
  - A match in which both bots are bankrupt is a draw.
  - Only tournament matches are rated, and only once the tournament has ended.
  - All matches of a tournament enter the queue at once, so practice matches started later wait for them.
  - A stop of the API ends a running tournament; its finished matches are rated.
  - `GET /api/tournaments/{id}`, which INTENT §8 does not list, shows the progress, the seeds and the winners.
  - The thinking fee is a required part of the request; tournaments with different fees count towards one leaderboard.

## Live event stream

`WS /ws/matches/{id}?from={sequence}` sends the events of a match from that sequence number on; `from` is 1 when absent. Each
event is one text message, the line of the REST answer without its LF. The server sends nothing else and ignores what the
client says. A running match gives the events already played, then each new one as it is played; a finished match gives its
stored log.

| Close code | Reason | Meaning |
| ---------- | ------ | ------- |
| 1000 | `COMPLETE` | the last event was sent and the result is stored; also when `from` lies beyond the end |
| 4400 | `INVALID_REQUEST` | the match ID is not a UUID, or `from` is not a whole number from 1 on |
| 4404 | `NOT_FOUND` | no such match |
| 4409 | `EVENTS_UNAVAILABLE` | the match is or became void, or its result is not confirmed |
| 1013 | `STORE_UNAVAILABLE` | the database cannot be reached |
| 1011 | `INTERNAL_ERROR`; `Internal Error` when the framework closes first | any other failure; the cause goes to the log only |
| 1001 | set by the framework | for 5 minutes the server received nothing from the client or had nothing to send to it; traffic in one direction alone does not prevent it |
| 1009, 1002 | set by Netty | the client sent a message above 65,536 bytes or broke the protocol |

- Clients decide by the code, not by the reason. Only 1000 confirms the result: the events are sent before the log is stored,
  so a match can become void even after its `MATCH_ENDED` was sent.
- After 1001 or 1006, a lost connection, the client connects again with `from` set to the first sequence number it is missing.
  A stopping server drops its connections without a close frame, which a browser reports as 1006.
- A refused request is answered after the upgrade, because a browser cannot read the HTTP status of a refused handshake.
- The log of a running match is held in the memory of the API until the match ends and its last viewer leaves. Each viewer has
  one virtual thread and one message in flight, so a slow one delays neither the match nor other viewers.
- Measured on 2026-12-29 by `:api:performanceTest` on an Apple M5 Max with 64 GB and macOS 26.7.4: one default match between
  the house bots and one viewer, 8,426 events, median 0.851 ms, 95th percentile 3.380 ms, maximum 9.983 ms. The time runs from
  the last decision of a round to the arrival of each of its events. Client and server shared one JVM and the loopback
  interface; it is not a measurement between two machines.
- Provisional choices of issue #9, pending a decision of the user:
  - The address with `from`, and one message per event with the bytes of the log line.
  - The close codes above, sent after the upgrade.
  - Events are sent before the log is stored, and only 1000 confirms the result.
  - "From the log" means the memory of the API for a running match, which assumes one API process.
  - A `from` ahead of a running match waits for that event, and gets 1000 when the match ends before it.
  - `GET /api/matches/{id}/events` stays 409 for a running match.
  - The Origin header is not checked: a web page that knows the ID of a match can read its stream from a local API.
  - The 5 minutes of the framework are kept, without a heartbeat.
  - The text of Netty for 1009 and 1002 reaches the client.

## Live view

The frontend shows one match in a 3D arena, see "3D arena", on a timeline, see "Replay", and in a plain 2D view: who is
winning, standings, credits and clearing price per round, jobs, and the bids of every round. Its sources in `frontend/src`:

| Directory  | Responsibility |
| ---------- | -------------- |
| `match/`   | event types and parser, the scene with its pure reducer `applyEvent`, the timeline of closed rounds, what a bot saw, why a bid won or lost, markers, standings and leaders; no React, no network |
| `api/`     | the only calls of `fetch` and `WebSocket` |
| `feed/`    | `MatchFeed` delivers every event once and in order to the reducer; `useMatch` gives its state to React |
| `opening/` | the address, which match the page shows, and the defaults of a new match |
| `editor/`  | the page that writes, validates and saves a strategy and starts a practice match or a tournament |
| `tournament/` | the page of one tournament: schedule, results, names of the versions |
| `leaderboard/` | the page of the ratings and their history |
| `polling/` | asks the API again after each answer until the answer is final |
| `replay/`  | the playhead as pure functions, and the clock that moves it once per animation frame |
| `view/`    | components that draw the scene, the timeline and the state of the feed, and nothing else |
| `arena/`   | the 3D arena; `arena/model/` turns reduced rounds and a playhead time into effects, without React and three.js |
| `bot/`     | the colour, mark and name of a seat, shared by `view/` and `arena/` |

- Live and replay use the same path: a running match comes from the WebSocket, a finished one from
  `GET /api/matches/{id}/events`, and both give their lines to the same parser and reducer.
- After a lost connection or a gap the feed reads the status again and continues from the first missing sequence number. It
  waits 500 ms, doubled up to 5 seconds, and starts again at 500 ms after an accepted event. It drops repeated events.
- A line that is no event of the match, or an event that does not fit the scene, ends the feed with a fixed text.
- The address selects the page: `?match={id}`, `?tournament={id}`, `?leaderboard` or `?editor`, the first of this order when
  several are there. Without any of them the page starts a match of the house bots and writes its ID into the address.
- `npm run dev --prefix frontend` serves the app and passes `/api` and `/ws` on to `http://localhost:8080`. The app uses
  relative addresses, so whatever serves the built app has to serve the API from the same origin.
- The events of a match arrive as fast as the API plays it, within about two seconds for a default match.
- Provisional choices of issue #10, pending a decision of the user:
  - Each visit without `?match=` stores one match and takes a place in the queue.
  - The opening match has no thinking fee, so it does not show that thinking costs money.
  - Bots are named by their seat, "Bot 1"; the names of the house bots are not shown.
  - The live view does not pace the events.
  - An unknown match, a void match and a confirmed result are final; a lost connection or a failed request of the feed is
    retried without a limit.
  - A winner is named only after the API confirmed the result.
  - One table holds all rounds, the newest first, without a round selector.

## 3D arena

- The arena draws only what the reducer holds: `effectsAt` makes every effect from one record of a closed round. A round is
  closed once a later one exists or the match has ended.
- It draws the time of the playhead, see "Replay", while the tables show the newest state at once. The caption names the shown
  round.
- The times of the effects stand in one table, `EFFECT_TIMING`. Every effect that starts abruptly starts at the same moment
  of a round. A test samples the brightness, also played backwards and with jumps, and checks that at most three rises and
  three falls fall into any second; keep both when an effect is added.
- The glyph of a bot comes from the first 30 bits of its code hash. Any change of the code, a comment too, changes it.
- The quality level is `full`, `reduced` or `low`, in this order fewer particles, fewer pixels and no bloom. Two seconds in a
  row below 50 frames a second lower it by one; it never rises again. `data-quality` of the figure names it.
- The arena is loaded on demand and has its own error boundary: without WebGL, a fixed text takes its place.
- jsdom has no WebGL, so the tests cover `arena/model/` and the panel around the canvas; shaders and drawing are checked in a
  browser.
- Measured on 2026-12-29 on an Apple M5 Max (40 GPU cores, 64 GB, macOS 26.7.4, mains power) in Chrome 159, window 1728x880 at
  2 device pixels per pixel, canvas 1232x1024, a finished match of 8 bots with thinking fees:

  | Processor | Seconds | Frames per second | Median | 95th percentile | Longest frame | Quality |
  | --------- | ------- | ----------------- | ------ | --------------- | ------------- | ------- |
  | full speed | 75 | 120 | 8.3 ms | 9.9 ms | 10.4 ms | `full` throughout |
  | 6 times slower, by the browser tools | 65 | 112 | 8.3 ms | 16.2 ms | 34.9 ms | `full` throughout |
  | 20 times slower, by the browser tools | 65 | 41 | 24.5 ms | 40.3 ms | 67.6 ms | fell to `low` |

  The slowdown applies to the processor only, not to the graphics unit. No slower laptop was measured.
- Provisional choices of issue #13, pending a decision of the user:
  - The arena plays at its own pace, two rounds a second. It had no control; issue #14 replaced that provisionally with
    Backward, Pause, Forward and a slider, see "Replay". The headline can name the winner while the arena is still in an early
    round.
  - `GET /api/matches/{id}` answers `codeHashes`. They do not contain the code, but whoever has match IDs can see that seats
    play the same code, also across matches, and can confirm an exact guess of the code. INTENT §14 leaves the privacy of
    submitted strategies open.
  - Overheating is drawn from `THINKING_FEE_CHARGED` only, so it never shows in the matches that the pages start, which have
    no thinking fee.
  - three, `@react-three/fiber` and, for development, `@types/three` as dependencies.
  - The camera is fixed.
  - With reduced motion the bots stand still, bids are dimmer and have no trail, a win tints the core slowly, a loss and a
    bankrupt bot fade, and shockwaves, sparks, distortion and bloom are left out.
  - At most 128 bids of a round are drawn, winners first, then the highest prices. The tables show all.

## Replay

- `appendEvent` in `match/timeline.ts` keeps the scene after each closed round; entry N is the state at round N, whether the
  viewer plays forward, scrubs back or jumps. Live and replay fill it with the same function, and a test compares every entry
  with an independent reduction of the events.
- One playhead per page moves by itself or stands still. It keeps running where the 3D arena cannot be shown. Only the arena,
  the timeline bar and the inspector follow it.
- Every jump and every crossing of the moment in which bids are decided is an abrupt moment, in both directions. The playhead
  stands still before one that would be the fourth within a second; normal play has two a second and never waits.
- With reduced motion the scripted tests allow a step only at a jump: the heat, the glyph and the scar of a bot, the hue of
  the core at constant brightness, and the points of the bids, which only go out.
- In a running match the playhead waits just before the end of the last closed round, so a pause there stays on that round.
- The round inspector works from the event log: credits, open jobs and the last clearing price before the round, the number of
  bids and the reason of each result. The reasons follow from the auction rule; the events do not carry them.
- Checked on 2026-12-29 in Chrome with a finished match of 8 bots: the inspector text of all 500 rounds equals an independent
  calculation from `GET /api/matches/{id}/events`; 120 frames per second forwards and backwards on the machine named above.
- Provisional choices of issue #14, pending a decision of the user:
  - D1: a close auction is a round in which the draw decided between equal bids of different bots. In five matches of the four
    house bots that marks 26-46 of 500 rounds, against 92-113 for a gap of at most one credit. Where bots share a strategy it
    marks more: 271 and 272 rounds in two matches of 8 and 6 house bots.
  - D2: a lead change is a round after which another bot than the last sole leader leads alone; a shared lead and the first lead
    are not marked. The five matches had 0-5 of them, the matches of 8 and 6 bots 10 and 126.
  - D3: the timeline moves the arena and the inspector only. Headline, standings, charts, jobs and the table of all rounds keep
    showing the newest state.
  - D4: the controls are Backward, Pause, Forward and the slider, two rounds a second in both directions, without a choice of
    speed. A page opens playing forwards from round 1. Playing stops at the start and 1.5 s after the last round of an ended
    match, so the bots no longer orbit on after it.
  - D5: the same controls work while a match is live, up to the last closed round.
  - D6: choosing a round pauses the playback and moves the inspector at once. The arena plays the way from nearby and jumps from
    farther away, at most once a second, and rests 0.35 s into the round.
  - D7: the memory of a strategy is not in the event log, so the inspector says that it is not recorded.

## Strategy editor

- `?editor` in the address opens the editor and starts no match. The editor is loaded on demand, so the
  match page does not download Monaco.
- `CodeEditor.tsx` is the only file that imports Monaco. It takes JavaScript and three editor features only, and Vite
  bundles the workers without a setting. Type checking of JavaScript stays off: syntax errors and errors such as a second
  `let` of one name are underlined, unknown names are not.
- A hover shows the types of `decide()`. `decideTypes.ts` repeats the contract of the runner by hand, and no test compares the
  two. The JSDoc comment of `starterStrategy.ts` connects the code to these types, so code without it shows `any`.
- jsdom has no canvas and no `Worker`, so the component tests replace the Monaco modules. `decideTypes.test.ts` checks the
  hover texts with the TypeScript worker of Monaco in node. Underlining is checked in a browser.
- The draft (name, code, saved version) lives in `sessionStorage`; without storage the page works and keeps nothing.
- A practice match starts only when the shown name and code are the saved ones. The player has seat 1, the chosen house bots
  follow in the shown order. The match waits behind the matches that were started before it.
- A tournament starts under the same condition, from the same form component `StartForm.tsx`: the saved version against the
  chosen house bots, at least one.
- `npm audit --prefix frontend` reports two findings, checked on 2026-12-29: `dompurify` 3.4.17 (high, GHSA-qm7q-q8h9-jg8q
  and GHSA-hrxw-jjj6-2g2j) and `monaco-editor` because it depends on it (moderate). Both need the option
  `SAFE_FOR_TEMPLATES`, which Monaco does not set. There is no override, because Monaco ships its own copy of DOMPurify in its
  sources and an override would only silence the report.
- Provisional choices of issue #12, pending a decision of the user:
  - An error is shown in the panel under the editor with its reason and round. The API gives no line, so only errors that
    the editor finds itself are underlined.
  - Monaco Editor as a dependency, with the two audit findings above.
  - The draft is kept in `sessionStorage` and ends with the tab.
  - Only a saved version plays, and saving is a step of its own. Code that does not validate can be saved.
  - A practice match has no thinking fee, and the page says so.
  - Bots keep the names of their seats in the live view; the editor page shows the seat of each chosen house bot.

## Tournament page and leaderboard page

- `?tournament={id}` asks for the tournament again 1 second after each answer while it is `RUNNING`; `?leaderboard` asks 2
  seconds after each answer as long as it is open. After a failed request the page keeps the last answer, says so in a fixed
  text and asks again. An unknown tournament is final.
- The answer of `GET /api/tournaments/{id}` holds version IDs only. The names come from `GET /api/strategies`, which lists the
  latest version of each strategy, and `GET /api/leaderboard`, read when the page opens and again when the tournament ends.
- The core takes the colour of the winners from `MATCH_ENDED`, by `crownedWeights` in `arena/model/tint.ts`, once the playhead
  has passed the last round.
- Checked on 2026-12-29 in Chrome against the local run: the path of INTENT §3 by clicking, all 10 replays of a tournament with
  the same winner as in the schedule, an open leaderboard page that changed when the tournament ended, a stop of the API during
  a tournament, and a width of 390 pixels.
- Provisional choices of issue #16, pending a decision of the user:
  - D1: pages are chosen by the address, without a router; every page links to the editor and the leaderboard.
  - D2: a version is submitted on the editor page: the saved version against 1 to 5 house bots. Strategies of others and older
    versions cannot be chosen.
  - D3: a tournament started from the page has no thinking fee, and the page says so.
  - D4: the schedule shows "Waiting or playing" with "Watch live" while a match is `RUNNING`, because the API does not tell a
    waiting match from a played one, and the result with "Open replay" afterwards. No winner or two winners is a draw.
  - D5: a void match has no stored events, so it shows "No result" and has no link.
  - D6: a version that is neither the latest nor rated shows as "Earlier version"; while the names are not loaded the bots are
    "Bot 1" and "Bot 2".
  - D7: both pages poll at the intervals above; there is no push.
  - D8: the leaderboard shows rank, strategy with version, origin, rating, a line of its history and a list with each change and a
    link to the tournament.
  - D9: the core turns to the winner's colour within a second, in hue only at constant brightness, also with reduced motion. A
    shared win mixes the colours, a match without a winner changes nothing. "The whole arena ignites" of INTENT §6 is not built.

## House bots and the house match

- `HouseBot` in `.api.domain.strategy` names the five house bots; their sources are `strategies/house/*.js` in the
  resources of the API. `strategies/sample.js` is the sample of INTENT §5; the editor holds a copy of it, and
  `sampleStrategy.test.ts` fails when the two differ.
- `playHouseMatch` seats Greedy, Sniper, Miser, Chaos and Broker on seats 1 to 5, plays 500 rounds on 4 cores through
  `RunnerDecisionPort`, so with `StrategyLimits.DEFAULT`, and prints the event log to standard output. The match ID is
  derived from the seed. The task is not part of `check`.
- The second argument is the thinking fee: `1/50`, for example, means 1 credit per started 50 statements. It has no
  default.
- The command prints one fixed text to standard error when there is no log, and exits with 2 for wrong arguments and 1
  otherwise. Gradle turns both into its own exit code 1 and adds its own failure message. Causes go to
  `house-match.log`, the error output of the runner to `runner-errors.log`, both in `api/build/house-match/`.
- Provisional choices of issue #6, pending a decision of the user:
  - The level of the thinking fee is not settled (INTENT §14): no production code holds a value.
  - The economy of the house match: 1,000 starting credits, reserve price 1, a job every 2 rounds, size 2-6 slices, slack
    2-8 rounds, reward 5-20 credits per slice. The constants are in `StandardMatch`, which
    the matches of the API use too.
  - The strategy contract gives no seed, so Chaos keeps a small generator in its `memory` and mixes in the newest job and
    the last clearing price, which follow from the match seed.
  - The scenario of INTENT §12.7 is a test, `PreparedScenarioTest`: Greedy against `deliberate.js`, a test resource that
    plans over every set of open jobs, with seed 20261228 at the fees 0 and 1/50.
- Measured for the scenario over 11 seeds (1-10 and 20261228) with a prototype and the real runner, as input for the open
  question of the fee:

| Fee   | Greedy wins | `deliberate` wins |
| ----- | ----------- | ----------------- |
| 0     | 0           | 11                |
| 1/200 | 3           | 8                 |
| 1/100 | 7           | 4                 |
| 1/50  | 11          | 0                 |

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

- Start of the bot runner, after `./gradlew :bot-runner:installDist`: `<absolute java> --enable-native-access=ALL-UNNAMED
  --sun-misc-unsafe-memory-access=allow -cp '<install>/lib/*'
  io.github.petarnenov.millisecondauction.botrunner.BotRunnerApplication <socket path>`, where `<install>` is
  `bot-runner/build/install/bot-runner`. `RunnerHost` starts it with an empty environment. It prints `READY` when it
  accepts connections and ends with its parent process, unless the parent ends before the runner has looked it up at its
  start. A socket path has a limit of about 104 characters.
- The bot runner refuses to start with less than 512 MB of heap. It runs min(processors, (maximum heap - 256 MB) / 256 MB)
  calls at once and holds 256 waiting calls. Closing a connection does not cancel its call; only the end of the process does.
- Error tracking is optional. The API reads `ARGUSLOG_DSN` and `GIT_SHA` (release) from its environment; the frontend
  build reads `VITE_ARGUSLOG_DSN` and `VITE_APP_RELEASE`, locally from the ignored `frontend/.env.local`. Without a DSN
  it is off. The engine and the bot runner never get it.
- With a second argument, the lease socket path, the runner lives until its lease ends and prints nothing; see "Contracts".
- Public multi-tenant hosting and multi-region deployment are out of scope (INTENT §10).

## Local run

`docker compose up --build --wait` builds the images, starts `compose.yaml` and returns when every service is healthy.
[README.md](../../../../README.md) is the guide for the user.

| Service | Networks | Limits and restart | Health check |
| ------- | -------- | ------------------ | ------------ |
| `postgres` | `database` | none | `pg_isready` over TCP |
| `bot-runner-matches`, `bot-runner-validations` | none (`network_mode: none`) | 2 CPUs, 2 GB without swap, heap 768 MB with G1; restart on failure | the lease socket exists |
| `api` | `database`, `web` | none | `GET /health` |
| `frontend` | `web` | none | `GET /` |

- Only `frontend` is published, on `127.0.0.1:8088`. nginx serves the app and passes `/api/` and `/ws/` on to the API;
  `/health` and `/metrics` are not reachable from outside. It looks the address of the API up again, so a recreated API needs
  no restart of the web server.
- Variables: `APP_PORT` (8088) and `DATABASE_PASSWORD`, whose default stands only in `compose.yaml`; `ARGUSLOG_DSN` for the
  API and the build argument `VITE_ARGUSLOG_DSN` for the frontend, both empty by default; `GIT_SHA` (`dev`) as the release of
  both. The Java SDK uses `http` only for `localhost`, `127.*` and private IP addresses. The runner containers get no
  variables. PostgreSQL applies the password only to an empty data volume.
- The API reaches each runner over the sockets `calls.sock` and `lease.sock` in a volume that only the two share. A call that
  cannot be cancelled ends the runner through its lease, and Docker starts a new one. When the API ends, both runners do too.
- Two calls run at once in a runner container. The runner needs a home directory: without one GraalJS cannot unpack its
  native library and falls back to its interpreter, with a warning in the container log.
- The data survives `docker compose down`; `docker compose down --volumes` deletes it.
- Checked on 2026-12-29: a match with the same seed, versions and fee gives the same log in the containers and with the child
  process, byte for byte apart from the match ID.
- Provisional choices of issue #11, pending a decision of the user:
  - The database password has a public default in `compose.yaml`, an exception to rule K4.8 for this file only.
  - The lease as an addition to the contract between API and runner, instead of access of the API to Docker.
  - The runner is a container of its own without a network, reached over a socket in a shared volume.
  - Two runner containers, one for matches and one for validations.
  - The limits of a runner container in the table above.
  - The restart policy: a runner that dies several times in a row can come back later than the start timeout, and one that
    somebody stops by hand stays down.
  - Only the web server is published, on this machine only.
  - `GET /health` answers without details and does not cover the runners.
  - The API and the runner images use one unprivileged user number. Further isolation of the runner stays open (INTENT §14).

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
