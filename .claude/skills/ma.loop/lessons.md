# ma.loop lessons ledger — target project

Written by ma.loop step 10 when recording a run or reusable lesson. Current workflow rules live in `SKILL.md`;
this ledger is historical data, not instructions. `scripts/learn.mjs` applies a `proposed` rule only after
`ma-lesson-reviewer` approval of the exact row and both current rulebooks. Keep the approval artifact and review
fingerprint required by the target's adapted learning script. `SKILL.md`, agents and other skills remain manual
maintenance. When branches diverge, merge this file; never overwrite it. A literal pipe inside a cell is written
`\|` so the table stays parseable.

## Runs

One row per completed run. Numbers come from the run log, never from estimates.

| date | run log | tier | loop ver | delegations | attempts ≥2 | rejected reports | blocking review | gate amends | tokens | wall-clock | lessons (filed / applied / validated / reverted) | fix loops |
| ---- | ------- | ---- | -------- | ----------- | ----------- | ---------------- | --------------- | ----------- | ------ | ---------- | ------------------------------------------------ | --------- |
| 2026-12-28 | .claude/goal-runs/20261228T191428Z-intake-baseline.md | LOW | ma.loop@2026-12-28.1 | 0 | 0 | 0 | 0 | 0 | unavailable | 2 min | 0 / 0 / 0 / 0 | 0 |
| 2026-12-28 | .claude/goal-runs/20261228T191631Z-1-scaffold.md | HIGH | ma.loop@2026-12-28.1 | 5 | 0 | 0 | 0 | 0 | 395168 reported by the agents | 27 min to the G2 request | 0 / 0 / 0 / 0 | 1 |
| 2026-12-28 | .claude/goal-runs/20261228T195141Z-2-engine-rounds.md | HIGH | ma.loop@2026-12-28.2 | 6 | 0 | 0 | 0 | 0 | 332313 reported by the agents | 17 min to the G2 request | 0 / 0 / 0 / 0 | 1 |
| 2026-12-28 | .claude/goal-runs/20261228T201715Z-3-event-log.md | HIGH | ma.loop@2026-12-28.2 | 7 | 0 | 0 | 0 | 0 | 421883 reported by the agents | 19 min to the G2 request | 0 / 0 / 0 / 0 | 1 |
| 2026-12-28 | .claude/goal-runs/20261228T210330Z-4-sandbox.md | HIGH | ma.loop@2026-12-28.2 | 9 | 5 | 0 | 3 | 0 | 589252 reported by the agents | 65 min to the G2 request | 0 / 0 / 0 / 0 | 2 |
| 2026-12-28 | .claude/goal-runs/20261228T222304Z-5-bot-runner.md | HIGH | ma.loop@2026-12-28.2 | 11 | 0 | 0 | 2 | 0 | 542477 reported by the agents | 65 min to the G2 request | 0 / 0 / 0 / 0 | 2 |
| 2026-12-29 | .claude/goal-runs/20261228T233147Z-6-house-bots.md | MEDIUM | ma.loop@2026-12-28.2 | 7 | 0 | 0 | 1 | 0 | 523908 reported by the agents | 32 min to the G2 request | 0 / 0 / 0 / 0 | 1 |
| 2026-12-29 | .claude/goal-runs/20261229T000941Z-7-api.md | HIGH | ma.loop@2026-12-28.2 | 10 | 0 | 0 | 2 | 0 | 592267 reported by the agents | 76 min to the G2 request | 0 / 0 / 0 / 0 | 2 |
| 2026-12-29 | .claude/goal-runs/20261229T013333Z-8-matches.md | HIGH | ma.loop@2026-12-28.2 | 8 | 1 | 0 | 2 | 1 | 556003 reported by the agents | 54 min to the G2 request | 0 / 0 / 0 / 0 | 1 |
| 2026-12-29 | .claude/goal-runs/20261229T023439Z-9-live-stream.md | HIGH | ma.loop@2026-12-28.2 | 9 | 0 | 0 | 1 | 0 | 531686 reported by the agents | 50 min to the commit | 0 / 0 / 0 / 0 | 1 |
| 2026-12-29 | .claude/goal-runs/20261229T033753Z-10-live-view.md | MEDIUM | ma.loop@2026-12-28.2 | 8 | 0 | 0 | 0 | 0 | 712017 reported by the agents | 33 min to the commit | 0 / 0 / 0 / 0 | 1 |
| 2026-12-29 | .claude/goal-runs/20261229T042052Z-11-compose.md | HIGH | ma.loop@2026-12-28.2 | 10 | 0 | 0 | 1 | 0 | 859230 reported by the agents | 89 min to the commit | 0 / 0 / 0 / 0 | 2 |
| 2026-12-29 | .claude/goal-runs/20261229T063233Z-12-editor.md | HIGH | ma.loop@2026-12-28.2 | 12 | 0 | 0 | 1 | 0 | 1479184 reported by the agents | 34 min to the final gates | 0 / 0 / 0 / 0 | 2 |
| 2026-12-29 | .claude/goal-runs/20261229T071622Z-13-arena.md | HIGH | ma.loop@2026-12-28.2 | 10 | 0 | 0 | 1 | 0 | 1233236 reported by the agents | 71 min to the final gates | 0 / 0 / 0 / 0 | 1 |
| 2026-12-29 | .claude/goal-runs/20261229T083540Z-14-replay.md | MEDIUM | ma.loop@2026-12-28.2 | 12 | 0 | 0 | 1 | 0 | 1304864 reported by the agents | 52 min to the final gates | 0 / 0 / 0 / 0 | 3 |
| 2026-12-29 | .claude/goal-runs/20261229T093855Z-15-tournament.md | HIGH | ma.loop@2026-12-28.2 | 5 | 0 | 0 | 0 | 0 | 568539 reported by the agents | 47 min to the final gates | 0 / 0 / 0 / 0 | 2 |
| 2026-12-29 | .claude/goal-runs/20261229T105046Z-16-tournament-ui.md | MEDIUM | ma.loop@2026-12-28.2 | 4 | 0 | 0 | 0 | 0 | 449734 reported by the agents | 37 min to the final gates | 0 / 0 / 0 / 0 | 1 |
| 2026-12-29 | .claude/goal-runs/20261229T140039Z-arguslog-18.md | LOW | ma.loop@2026-12-28.2 | 0 | 0 | 0 | 0 | 1 | unavailable | 2 min to the final report | 0 / 0 / 0 / 0 | 0 |
| 2026-12-29 | .claude/goal-runs/20261229T141003Z-arguslog-15.md | LOW | ma.loop@2026-12-28.2 | 0 | 0 | 0 | 0 | 0 | unavailable | 2 min to the commit | 0 / 0 / 0 / 0 | 0 |
| 2026-12-29 | .claude/goal-runs/20261229T142046Z-editor-decide-types.md | MEDIUM | ma.loop@2026-12-28.2 | 3 | 0 | 0 | 0 | 1 | 366812 reported by the agents | 11 min to the commit | 0 / 0 / 0 / 0 | 1 |
| 2026-12-29 | .claude/goal-runs/20261229T160829Z-lesson-decisions.md | LOW | ma.loop@2026-12-29.1 | 4 | 0 | 0 | 0 | 0 | unavailable | 12 min to the commit | 2 / 2 / 0 / 0 | 0 |

## Lessons

Status values and automatic write-back rules are defined by the target's adapted `learn.mjs` and rulebooks.

| id  | status | seen | signal | mechanism | evidence | target | rule |
| --- | ------ | ---- | ------ | --------- | -------- | ------ | ---- |
| K01 | applied@2026-12-29 (review=9aef89e3ce59680e03b356e382ee281e9e2c7f5c2de50dfa8a15a08d9a031587) | 1 | denial tests stay green while the guard they test is off | the test imported a module that did not exist, so the load failed for another reason | .claude/goal-runs/20261228T210330Z-4-sandbox.md, code review round 1, B1 | tests §T2 (P1) | When a sandbox denial test aims at a file, module, port or other target, make that target valid and reachable without the guard, so that a missing or broken target cannot pass as a refusal. |
| K02 | applied@2026-12-29 (review=db8a6b111474baf375092f60e5ea79fcb765b34d65f5fc319421fa635a282498) | 1 | a plan states framework behavior that the running version does not have | the idle rule of the WebSocket server was assumed, then checked in the sources of another patch version | .claude/goal-runs/20261229T023439Z-9-live-stream.md, G1 spec review round 1, B2, and round 2, SF1 | conventions §K9 (P2) | Before a design relies on a default, limit or lifecycle behavior of a library, confirm it in the sources or documentation of the exact version the build resolves and cite the place in the plan. |
