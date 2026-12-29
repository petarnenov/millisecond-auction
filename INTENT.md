# INTENT: Millisecond Auction

> Repository: `millisecond-auction`
> Status: intent drafted, open questions listed in section 14.
> Stack: React + TypeScript frontend, Java + Micronaut backend.

## 1. Purpose

Build a browser arena where **bots bid against each other for CPU time**. A player writes a bidding
strategy in the browser, sends it into a tournament, and watches the match as a cinematic 3D show.

Two things make it more than a game:

- **Thinking costs money.** A bot pays for the instructions its own strategy executes. A brilliant but
  slow strategy can go bankrupt against a simple and quick one.
- **Every effect tells the truth.** Each flash, shatter and shockwave is drawn from a real event in the
  match log. The show is the visualization, not decoration on top of it.

## 2. Why

This is a lab project. It should teach four hard things in one small, demonstrable product:

1. Running untrusted code safely inside a Java system.
2. Orchestrating concurrent work while keeping the result fully deterministic.
3. Streaming a fast event feed to a browser without losing or reordering events.
4. Rendering a dense real-time scene in React at a stable frame rate.

## 3. Players and experience

One player, no team required. The main path is:

1. Open the arena and see a live or replayed match straight away.
2. Open the editor, start from a sample strategy and change it.
3. Run a **practice match** against house bots and get a result within seconds.
4. Submit the version to a **tournament** and watch it climb or collapse.
5. Open any replay, stop at the losing moment, and inspect what every bot saw and bid.

## 4. Game rules

### Match

- A match has 2 to 8 bots, a fixed number of rounds and a **seed**.
- Every bot starts with the same number of **credits** and receives an equivalent stream of **jobs**.
- A job has a size in CPU slices, a deadline (round number) and a reward in credits.
- Default match: 8 bots, 4 cores, 500 rounds, one slice = 10 virtual milliseconds.

### Round

1. The engine publishes the state each bot is allowed to see.
2. Every bot returns sealed bids. One bid is a price for one slice, assigned to one of its jobs.
3. The highest bids win, one slice per core.
4. **All winners pay the same price: the highest losing bid**, or the reserve price if nothing lost.
5. Won slices advance the assigned jobs. A job finished by its deadline pays its reward; a late job pays
   nothing.
6. The engine charges each bot a **thinking fee** for the instructions it executed.

Example with 2 cores and bids of 9, 7, 4 and 2: the bids of 9 and 7 win, and each winner pays 4.

### Limits and ending

- A bot cannot bid more in total than the credits it holds.
- Equal bids are ordered by a seeded random draw, never by submission order.
- Invalid output, an exception or an exceeded instruction limit means **no bid this round**, plus the
  thinking fee. It never stops the match.
- A bot with no credits is bankrupt and leaves the arena.
- The bot with the most credits after the last round wins.

## 5. Strategy contract

A strategy is one JavaScript function. It receives plain data and returns plain data.

```js
export function decide({ round, credits, cores, jobs, lastClearingPrice, memory }) {
  const urgent = jobs
    .filter(job => job.deadline - round >= Math.ceil(job.remaining / cores))
    .sort((a, b) => a.deadline - b.deadline)[0];

  if (!urgent) return { bids: [], memory };

  const worthPerSlice = urgent.reward / urgent.remaining;
  const price = Math.floor(Math.min(credits, worthPerSlice * 0.8));
  return { bids: [{ jobId: urgent.id, price }], memory };
}
```

- `memory` is a small, size-limited value the bot carries to its next round.
- There is no clock, network, file system or unseeded randomness.
- A bot sees its own state and public results only. It never sees another bot's credits, jobs or code.

## 6. Visual direction

**Mood:** a trading floor inside a reactor. Dark space, precise light, high contrast. The CPU sits in the
centre as a glowing core, and the bots orbit it.

| Match event | What the player sees |
| --- | --- |
| Bid submitted | A comet of light leaves the bot; its brightness follows the price |
| Bid won | The comet docks into a core, which sends out a shockwave in the bot's colour |
| Bid lost | The comet shatters into particles just before the core |
| Clearing price changes | A ribbon of light around the arena rises or falls and becomes a terrain of past prices |
| Job completed | A burst of energy flows from the core back to the bot |
| Deadline missed | The job's ring cracks and turns to ash |
| Expensive thinking | The bot overheats: glow, heat distortion, sparks |
| Bankruptcy | The bot implodes and leaves a dark scar on its orbit |
| Very close auction | **Bullet time:** the scene slows down and the camera moves to the two rivals |
| Match won | The core takes the winner's colour and the whole arena ignites |

Further rules:

- **Bot identity:** each bot gets a generated 3D glyph derived from a hash of its code. A changed strategy
  visibly looks different.
- **Director camera:** the camera follows the most important event. The player can take control any time.
- **Replay timeline:** scrubbing backwards plays the effects in reverse; close auctions, bankruptcies and
  lead changes are marked.
- **Readable first:** effects never hide credits, prices or standings. An analyst view shows the same match
  as plain charts and tables.
- **Accessible:** `prefers-reduced-motion` removes camera moves, distortion and flashes. No flash repeats
  more than three times a second. Bots differ by shape as well as by colour.
- **Scales down:** particle count and post-processing drop automatically when the frame rate falls.

## 7. Architecture

```text
React app                      Micronaut API                    Bot runner (separate process)
  editor, arena, replay  <-->    matches, tournaments     <-->    executes strategies
                                 auction engine                   no network, no secrets
                                 event log, streaming             CPU and memory limits
                                      |
                                 PostgreSQL
```

- **Auction engine:** a pure Java module with no Micronaut dependency. Same inputs, same event log.
- **Bot runner:** a separate process, so a hostile strategy cannot reach the API or the database.
- **Event log:** the single source of truth. Live view, replay, charts and scoring all read from it.
- **Frontend:** one reducer turns events into scene state. Live and replay use the same code path.

Proposed technologies:

- **Backend:** Java 25, Micronaut, Micronaut Data, Flyway, WebSocket, Micrometer.
- **Strategy execution:** GraalJS with host access disabled and a statement limit.
- **Frontend:** React, TypeScript, Vite, React Three Fiber, custom shaders, Monaco Editor.
- **Local run:** Docker Compose, one command.

### Concurrency

Bots decide in parallel, and the engine resolves a round only after collecting every answer. Virtual threads
coordinate waiting and I/O. Strategy execution is CPU-bound, so it runs on a **bounded pool** sized to the
machine; virtual threads would not make it faster.

## 8. API outline

| Operation | Purpose |
| --- | --- |
| `POST /api/strategies` | Save a new immutable strategy version |
| `POST /api/strategies/validate` | Check the code and run it for a few rounds |
| `POST /api/matches` | Start a practice match with chosen bots and seed |
| `GET /api/matches/{id}` | Match status and standings |
| `GET /api/matches/{id}/events?from={sequence}` | Read the event log for replay |
| `WS /ws/matches/{id}` | Live events, resumable from a sequence number |
| `POST /api/tournaments` | Start a tournament |
| `GET /api/leaderboard` | Ratings and history |

Every event carries a match ID, a gapless sequence number, a round number and a type. After a reconnect the
client asks for the first sequence number it is missing.

## 9. Non-negotiable rules

1. **Strategy code is hostile by default.** It gets no Java classes, network, files, environment variables,
   threads or processes.
2. **The bot runner holds no secrets** and has no access to the database.
3. **Instruction, memory and output limits always apply**, including to house bots.
4. **Game outcomes never depend on wall-clock time.** Fees and limits count executed statements. A wall-clock
   timeout exists only as a safety stop, and it voids the match instead of scoring it.
5. **The same strategy versions, configuration, engine version and seed produce an identical event log.**
6. **No visual effect without a matching event.**
7. **Credits are game points.** No real money, prizes or trading.

## 10. Scope

**First version**

- Auction engine with the rules above and five house bots: Greedy, Sniper, Miser, Chaos and
  Broker.
- Strategy editor, validation and practice matches.
- Isolated bot runner.
- Live 3D arena with bid, win, loss, overheat and bankruptcy effects.
- Replay with a timeline and a round inspector.
- Round-robin tournament and leaderboard.

**Later**

- Bullet time, director camera and price terrain, if they do not fit in the first version.
- Other auction types, such as first-price, for comparison.
- Strategies in other languages through WebAssembly.
- Evolution mode, where strategies mutate and breed.

**Out of scope**

- Real money, public multi-tenant hosting, native mobile apps and multi-region deployment.

## 11. Quality requirements

- The engine resolves a default match in under 2 seconds on a developer laptop, excluding strategy execution.
- The arena holds 60 frames per second with 8 bots on a recent laptop, and stays usable at 30.
- Live events reach the browser within 200 ms at the 95th percentile on a local network.
- Automated tests cover:
  - auction rules, ties, budgets and deadlines;
  - identical logs for repeated seeds;
  - sandbox escape attempts, infinite loops, memory exhaustion and oversized output;
  - reconnecting in the middle of a match;
  - the event-to-scene reducer.

## 12. Success criteria

1. A new player changes a sample strategy and watches it compete within five minutes.
2. Running a match twice with the same inputs gives byte-identical event logs.
3. A strategy with an infinite loop loses its turn, and the match continues normally.
4. Every escape attempt in the security test suite fails.
5. A viewer who has not read the rules can tell who is winning after 30 seconds of watching.
6. From any replay, the player can explain why a chosen bid won or lost.
7. A quick, simple bot beats a better but wasteful one in at least one prepared scenario.

## 13. Milestones

| Step | Result that can be shown |
| --- | --- |
| 1. Engine | A seeded match between house bots, printed as an event log |
| 2. Sandbox | A strategy submitted as text plays safely; hostile samples fail |
| 3. Live feed | Matches run through the API and stream to a plain 2D view |
| 4. Arena | The 3D scene with the core effects |
| 5. Replay | Timeline, reverse playback and round inspector |
| 6. Tournament | Round-robin, leaderboard, and the final cinematic polish |

The 2D view comes before the 3D one on purpose: it proves the rules and the event feed before any effects
are built on them.

## 14. Open questions

- [ ] Is GraalJS statement counting stable enough to serve as the fee, or is WebAssembly instruction metering
      a better basis?
- [ ] Which isolation should the bot runner use beyond a separate process and container limits?
- [ ] What thinking fee makes speed matter without punishing every clever strategy?
- [ ] Do players need accounts, or is one local player enough for the first version?
- [ ] Are submitted strategies private, or published after a tournament ends?
- [ ] Which rating method should the leaderboard use?
