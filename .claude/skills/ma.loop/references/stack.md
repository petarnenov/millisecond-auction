# millisecond-auction stack reference

Verified from repository files on 2026-12-28. The repository holds only `INTENT.md` and this delivery package: no
source, build manifest, lockfile, CI workflow, container file or tests exist. Everything marked "planned" is a proposal
of `INTENT.md`, not a working fact. The first run that adds a component replaces the matching planned row or
`TODO(target)` with the verified fact and its source file.

## Repository and architecture

- millisecond-auction: a browser arena where bots bid against each other for CPU time. Lab project, one local player.
  Remote: `github.com/petarnenov/millisecond-auction`, default branch `main`.
- Planned components (INTENT §7). Directory, module and package names are TODO(target):

| Component      | Role                                                                                                       | Status  |
| -------------- | ---------------------------------------------------------------------------------------------------------- | ------- |
| Auction engine | pure Java module without Micronaut: rounds, clearing price, fees, seeded ties, event creation              | planned |
| API            | Micronaut service: strategies, matches, tournaments, leaderboard, event log, WebSocket streaming           | planned |
| Bot runner     | separate process that executes strategies; no network, no secrets, no database, CPU and memory limits      | planned |
| React app      | editor, live arena, replay; one reducer turns events into scene state                                      | planned |
| PostgreSQL     | behind the API only                                                                                        | planned |

- There is no ADR directory. The design record is `INTENT.md`.

## Toolchain

| Area               | Planned choice (INTENT §7)                                                   | Version       |
| ------------------ | ---------------------------------------------------------------------------- | ------------- |
| Backend            | Java, Micronaut, Micronaut Data, Flyway, WebSocket, Micrometer               | Java 25; rest TODO(target) |
| Strategy execution | GraalJS, host access disabled, statement limit                               | TODO(target)  |
| Frontend           | React, TypeScript, Vite, React Three Fiber, custom shaders, Monaco Editor    | TODO(target)  |
| Local run          | Docker Compose, one command                                                  | TODO(target)  |
| Java build tool    | not stated                                                                   | TODO(target)  |
| JS package manager | not stated                                                                   | TODO(target)  |
| Test libraries     | not stated                                                                   | TODO(target)  |

Node.js 18 or newer runs the delivery package scripts; Python 3 runs the Claude path guard.

## Commands

Only these commands exist today. Run them from the repository root.

| Purpose                 | Command                                                                       |
| ----------------------- | ----------------------------------------------------------------------------- |
| Loop tooling tests      | `node --test <file>` for `.claude/skills/ma.*/scripts/*.test.mjs`            |
| Pre-flight              | `sh .claude/skills/ma.loop/scripts/ma-node.sh preflight.mjs --module all --host <host>` |
| Render agent adapters   | `node .claude/skills/ma.loop/scripts/render-agents.mjs` (`--check` for drift) |

TODO(target): install, format, lint, typecheck, build, unit, integration, end-to-end and run commands. The run that adds
the first build manifest also:

1. records its commands, versions and module paths here;
2. adds the module rows and toolchain check to `scripts/preflight.mjs` (it reports `stale` until the `PROJECTS` table
   is filled);
3. checks that `.claude/hooks/path-guard.py` accepts the new build and test commands.

Final gates of the delivery loop, from the repository root of the settled change, in this order; skip a line only when
the change touches none of its inputs and record that reason:

1. Loop tooling tests, when the change touches `.claude/`, `.codex/`, `.agents/` or `.github/`
2. TODO(target): format, lint and typecheck
3. TODO(target): Java build and tests
4. TODO(target): frontend tests and build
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
- The history has one commit and no stated message rule; the package falls back to Conventional Commits.
- Issue tracker: TODO(target). The remote is on GitHub, but no file names GitHub Issues, Jira or Confluence.

## Open product questions

INTENT §14 leaves these to the user; never settle one inside a run:

- statement counting in GraalJS or WebAssembly metering as the basis of the fee;
- isolation of the runner beyond a separate process and container limits;
- the level of the thinking fee;
- accounts or one local player;
- privacy of submitted strategies;
- the rating method of the leaderboard.

Do not invent commands, versions, environments, dates or readiness claims; record `TODO(target)` where a task needs one.
