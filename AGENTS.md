# millisecond-auction — instructions for coding agents

Read [INTENT.md](INTENT.md) first: it holds the purpose, the auction rules, the architecture and the open questions. This
file adds the worktree rule, how the `ma` delivery package works and the boundaries.

The engine module plays a match and returns its event log. The bot runner executes strategies in a separate process, and
the API holds the adapter that calls it, the house bots, a command that plays a match between them and the operations
that save, validate and list strategies, that play matches and store their event logs in PostgreSQL, that play
tournaments and calculate the leaderboard, and that stream the events of a match over WebSocket. The frontend shows a
live or finished match in a 3D arena and in plain tables, replays it on a timeline with a round inspector, has an
editor to write, validate and save a strategy and to start a practice match or a tournament, and shows tournaments and
the leaderboard. Docker Compose runs all of this with one command, see README.md. Everything else INTENT.md proposes is
planned until a build file or source proves it; write `TODO(target)` instead of inventing a version, command or path.

## Worktree

- Make every change of a delivery run in a separate git worktree on its own branch, not in the main checkout. Only an
  explicit request of the user for that task allows work in the main checkout.
- Create it next to the main checkout from the current remote `main`: `git fetch origin`, then
  `git worktree add --no-track -b <branch> ../millisecond-auction-<task> origin/main`.
- Give subagents the absolute worktree path and forbid edits outside it.
- After the branch is merged (`git merge-base --is-ancestor <branch> origin/main` succeeds after `git fetch`) and the
  worktree is clean, run `git worktree remove <path>` and `git branch -d <branch>`. Never force either command.

## Delivery package (ma)

- Invocation: `/ma.loop <goal or issue>` in Claude Code and Copilot CLI, `$ma.loop` in Codex. Also `ma.commit`,
  `ma.merge`, `ma.incremental.review`, `ma.sync`, `ma.jira.comment`, `ma.jira.estimate.hh` and `ma.jira.retro`.
- The Jira skills need an issue or board supplied by the user; no issue tracker is documented (`TODO(target)`).
- Canonical files: `.claude/skills/ma*`, `.claude/agents/ma-*.md` and `.claude/hooks/path-guard.py`.
- Generated or linked, never edited by hand: `.agents/skills/ma*` (links for Codex), `.codex/agents/`,
  `.codex/config.toml` and `.github/agents/`. After changing a canonical agent, run
  `node .claude/skills/ma.loop/scripts/render-agents.mjs`.
- Rulebooks: `.claude/skills/ma-micronaut-conventions/SKILL.md` for code and
  `.claude/skills/ma-micronaut-test-conventions/SKILL.md` for tests. They cover Java and TypeScript.
- Verified facts, commands and gates: `.claude/skills/ma.loop/references/stack.md`.
- Codex runs the hooks in `.codex/hooks.json` only after they are trusted through `/hooks`.

## Boundaries

- The non-negotiable rules of INTENT.md section 9 apply to every change. Its open questions (section 14) are decisions of
  the user.
- Commit, push, open a Pull Request, tag or release only when the user asks for it.
- Do not lower a coverage threshold or skip a gate or git hook to make a change pass.
- Do not add AI attribution to commits, Pull Requests or comments.
- Keep secrets, tokens and private user data out of code, tests, fixtures and logs.
