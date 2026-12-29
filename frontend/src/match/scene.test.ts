import { describe, expect, test } from 'vitest';
import type { DecisionFailure, MatchEvent } from './matchEvent';
import { applyEvent, emptyScene, UnfitEventError, type Scene } from './scene';

const MATCH_ID = '00000000-0000-0000-0000-000000000001';

type WithoutHeader<E> = E extends unknown
  ? Omit<E, 'match' | 'sequence'>
  : never;

type Body = WithoutHeader<MatchEvent>;

const numbered = (bodies: readonly Body[]): MatchEvent[] =>
  bodies.map((body, index) => ({
    match: MATCH_ID,
    sequence: index + 1,
    ...body,
  }));

const fold = (log: readonly MatchEvent[], from: Scene = emptyScene()) =>
  log.reduce(applyEvent, from);

const sceneOf = (bodies: readonly Body[]) => fold(numbered(bodies));

const started = (bots = 2, rounds = 10, startingCredits = 100): Body => ({
  type: 'MATCH_STARTED',
  round: 0,
  engineVersion: 1,
  bots,
  cores: 4,
  rounds,
  virtualMillisPerSlice: 10,
  startingCredits,
  reservePrice: 1,
});

const arrived = (
  round: number,
  job: number,
  size = 2,
  deadline = 8,
  reward = 20,
): Body => ({ type: 'JOB_ARRIVED', round, job, size, deadline, reward });

const bid = (round: number, bot: number, job: number, price: number): Body => ({
  type: 'BID_SUBMITTED',
  round,
  bot,
  job,
  price,
});

const cleared = (round: number, price: number): Body => ({
  type: 'CLEARING_PRICE_SET',
  round,
  price,
});

const won = (
  round: number,
  bot: number,
  job: number,
  price: number,
  paid: number,
): Body => ({ type: 'BID_WON', round, bot, job, price, paid });

const lost = (
  round: number,
  bot: number,
  job: number,
  price: number,
): Body => ({
  type: 'BID_LOST',
  round,
  bot,
  job,
  price,
});

const completed = (
  round: number,
  bot: number,
  job: number,
  reward = 20,
): Body => ({ type: 'JOB_COMPLETED', round, bot, job, reward });

const missed = (round: number, bot: number, job: number): Body => ({
  type: 'DEADLINE_MISSED',
  round,
  bot,
  job,
});

const charged = (round: number, bot: number, fee: number): Body => ({
  type: 'THINKING_FEE_CHARGED',
  round,
  bot,
  fee,
});

const bankrupted = (round: number, bot: number): Body => ({
  type: 'BOT_BANKRUPT',
  round,
  bot,
});

const failed = (
  round: number,
  bot: number,
  reason: DecisionFailure = 'EXCEPTION',
): Body => ({ type: 'DECISION_FAILED', round, bot, reason });

const ended = (round: number, winners: readonly number[]): Body => ({
  type: 'MATCH_ENDED',
  round,
  winners,
});

/** Two bots, one job of two slices: bot 1 wins both and completes it, bot 2 loses. */
const SHORT_MATCH: readonly Body[] = [
  started(2, 2),
  arrived(1, 1),
  bid(1, 1, 1, 9),
  bid(1, 1, 1, 9),
  bid(1, 2, 1, 3),
  cleared(1, 3),
  won(1, 1, 1, 9, 3),
  won(1, 1, 1, 9, 3),
  lost(1, 2, 1, 3),
  completed(1, 1, 1),
  charged(1, 2, 5),
  cleared(2, 1),
  ended(2, [1]),
];

const SEATS = [1, 2, 3, 4, 5, 6, 7, 8];

/** One job per round, bid on by every bot, then missed by every bot: 26 events a round. */
function generatedMatch(count: number): Body[] {
  const rounds = Array.from({ length: count }, (_, index) => index + 1);
  return [
    started(SEATS.length, count, count),
    ...rounds.flatMap((round) => [
      arrived(round, round),
      ...SEATS.map((seat) => bid(round, seat, round, seat)),
      cleared(round, 7),
      won(round, 8, round, 8, 1),
      ...SEATS.slice(0, -1).map((seat) => lost(round, seat, round, seat)),
      ...SEATS.map((seat) => missed(round, seat, round)),
    ]),
  ];
}

function deepFreeze<T>(value: T): T {
  if (typeof value !== 'object' || value === null) return value;
  const children: unknown[] =
    value instanceof Map ? [...value.values()] : Object.values(value);
  children.forEach(deepFreeze);
  return Object.freeze(value);
}

const credits = (scene: Scene) => scene.bots.map((bot) => bot.credits);
const outcomes = (scene: Scene) =>
  scene.rounds.at(-1)?.bids.map((each) => each.outcome);
const progressOf = (scene: Scene, job: number) => scene.jobs.get(job)?.progress;

test('a match start gives the format and solvent bots with equal credits', () => {
  const scene = sceneOf([started(3, 500, 1000)]);

  expect(scene).toEqual({
    ...emptyScene(),
    format: { rounds: 500, startingCredits: 1000, cores: 4, reservePrice: 1 },
    bots: [1, 2, 3].map((seat) => ({ seat, credits: 1000, bankrupt: false })),
  });
});

test('an arrived job is open for every bot', () => {
  const scene = sceneOf([started(), arrived(1, 7, 3, 9, 40)]);

  expect(scene.round).toBe(1);
  expect(scene.jobs.get(7)).toEqual({
    id: 7,
    size: 3,
    deadline: 9,
    reward: 40,
    progress: [
      { seat: 1, slicesWon: 0, state: 'open' },
      { seat: 2, slicesWon: 0, state: 'open' },
    ],
  });
});

test('a submitted bid stays open and moves no credits', () => {
  const scene = sceneOf([started(), arrived(1, 1), bid(1, 2, 1, 9)]);

  expect(scene.rounds.at(-1)?.bids).toEqual([
    { seat: 2, job: 1, price: 9, outcome: { kind: 'open' } },
  ]);
  expect(credits(scene)).toEqual([100, 100]);
});

test('a failed decision is recorded with its reason', () => {
  const scene = sceneOf([started(), failed(1, 2, 'LIMIT_EXCEEDED')]);

  expect(scene.rounds.at(-1)?.failures).toEqual([
    { seat: 2, reason: 'LIMIT_EXCEEDED' },
  ]);
});

test('the clearing price belongs to its round', () => {
  const scene = sceneOf([started(), cleared(1, 3), cleared(2, 5)]);

  expect(scene.rounds.map((each) => [each.round, each.clearingPrice])).toEqual([
    [1, 3],
    [2, 5],
  ]);
});

test('a won bid charges the price paid and adds a slice', () => {
  const scene = sceneOf([
    started(),
    arrived(1, 1),
    bid(1, 1, 1, 9),
    won(1, 1, 1, 9, 4),
  ]);

  expect(outcomes(scene)).toEqual([{ kind: 'won', paid: 4 }]);
  expect(progressOf(scene, 1)?.[0]).toEqual({
    seat: 1,
    slicesWon: 1,
    state: 'open',
  });
  expect(credits(scene)).toEqual([96, 100]);
});

test('a lost bid moves no credits and no slice', () => {
  const scene = sceneOf([
    started(),
    arrived(1, 1),
    bid(1, 1, 1, 9),
    lost(1, 1, 1, 9),
  ]);

  expect(outcomes(scene)).toEqual([{ kind: 'lost' }]);
  expect(progressOf(scene, 1)?.[0]?.slicesWon).toBe(0);
  expect(credits(scene)).toEqual([100, 100]);
});

test('equal bids take their outcomes first open bid first', () => {
  const scene = sceneOf([
    started(),
    arrived(1, 1),
    bid(1, 1, 1, 9),
    bid(1, 1, 1, 9),
    bid(1, 1, 1, 9),
    won(1, 1, 1, 9, 2),
    lost(1, 1, 1, 9),
  ]);

  expect(outcomes(scene)).toEqual([
    { kind: 'won', paid: 2 },
    { kind: 'lost' },
    { kind: 'open' },
  ]);
});

test('an outcome goes to the bid of its bot, job and price', () => {
  const scene = sceneOf([
    started(),
    arrived(1, 1),
    arrived(1, 2),
    bid(1, 2, 1, 9),
    bid(1, 1, 2, 9),
    bid(1, 1, 1, 8),
    bid(1, 1, 1, 9),
    lost(1, 1, 1, 9),
  ]);

  expect(outcomes(scene)?.map((outcome) => outcome.kind)).toEqual([
    'open',
    'open',
    'open',
    'lost',
  ]);
});

test('a completed job closes the progress and pays the reward', () => {
  const scene = sceneOf([started(), arrived(1, 1), completed(1, 2, 1, 30)]);

  expect(progressOf(scene, 1)?.map((each) => each.state)).toEqual([
    'open',
    'completed',
  ]);
  expect(credits(scene)).toEqual([100, 130]);
});

test('a missed deadline closes the progress without credits', () => {
  const scene = sceneOf([started(), arrived(1, 1), missed(1, 1, 1)]);

  expect(progressOf(scene, 1)?.map((each) => each.state)).toEqual([
    'missed',
    'open',
  ]);
  expect(credits(scene)).toEqual([100, 100]);
});

test('a thinking fee is charged in the bot and in the round', () => {
  const scene = sceneOf([started(), charged(1, 2, 7)]);

  expect(credits(scene)).toEqual([100, 93]);
  expect(scene.rounds.at(-1)?.credits).toEqual([100, 93]);
});

describe('what the arena reads of a round', () => {
  const log: readonly Body[] = [
    started(3),
    charged(1, 2, 7),
    charged(1, 1, 3),
    bankrupted(1, 3),
    cleared(2, 1),
    charged(3, 1, 4),
    bankrupted(3, 2),
  ];

  test('keeps the fees and the bankruptcies of each round', () => {
    const rounds = sceneOf(log).rounds.map((record) => [
      record.fees,
      record.bankruptcies,
    ]);

    expect(rounds).toEqual([
      [
        [
          { seat: 2, amount: 7 },
          { seat: 1, amount: 3 },
        ],
        [3],
      ],
      [[], []],
      [[{ seat: 1, amount: 4 }], [2]],
    ]);
  });

  test('has neither without their events', () => {
    const [round] = sceneOf([started(), cleared(1, 1)]).rounds;

    expect(round).toMatchObject({ fees: [], bankruptcies: [] });
  });

  test('is the same live, line by line, and in a replay', () => {
    const events = numbered(log);

    const live = events.reduce(
      (scene, event) => applyEvent(scene, event),
      emptyScene(),
    );

    expect(live).toEqual(sceneOf(log));
  });
});

test('a new round starts with the credits held', () => {
  const scene = sceneOf([started(), charged(1, 1, 7), cleared(2, 1)]);

  expect(scene.rounds.map((each) => each.credits)).toEqual([
    [93, 100],
    [93, 100],
  ]);
});

describe('bankruptcy', () => {
  const before: readonly Body[] = [
    started(),
    arrived(1, 1),
    completed(1, 1, 1),
    arrived(1, 2),
    bankrupted(1, 1),
  ];

  test('marks the bot and gives up only its open jobs', () => {
    const scene = sceneOf(before);

    expect(scene.bots.map((bot) => bot.bankrupt)).toEqual([true, false]);
    expect(progressOf(scene, 1)?.map((each) => each.state)).toEqual([
      'completed',
      'open',
    ]);
    expect(progressOf(scene, 2)?.map((each) => each.state)).toEqual([
      'abandoned',
      'open',
    ]);
  });

  test('gives the bot no entry for a later job', () => {
    const scene = sceneOf([...before, arrived(2, 3)]);

    expect(progressOf(scene, 3)?.map((each) => each.seat)).toEqual([2]);
  });
});

test('the end of the match names the winners', () => {
  expect(sceneOf([started(), ended(1, [2])]).winners).toEqual([2]);
});

test('nothing is known before an event says it', () => {
  const scene = sceneOf(SHORT_MATCH.slice(0, 5));

  expect(scene.winners).toBeNull();
  expect(scene.rounds.at(-1)?.clearingPrice).toBeNull();
  expect(credits(scene)).toEqual([100, 100]);
});

test('applying an event leaves the given scene untouched', () => {
  const log = numbered([
    ...SHORT_MATCH.slice(0, 10),
    arrived(1, 2),
    failed(1, 2),
    missed(1, 2, 2),
    bankrupted(1, 2),
    ...SHORT_MATCH.slice(10),
  ]);

  const frozen = log.reduce(
    (scene, event) => deepFreeze(applyEvent(deepFreeze(scene), event)),
    emptyScene(),
  );

  expect(frozen).toEqual(fold(log));
});

test('events applied one by one give the scene of a replay', () => {
  const log = numbered(SHORT_MATCH);
  let live = emptyScene();

  log.forEach((event, index) => {
    live = applyEvent(live, event);
    expect(live).toEqual(fold(log.slice(0, index + 1)));
  });
});

test('finished rounds and closed jobs keep their objects through a long match', () => {
  const log = numbered(generatedMatch(323));
  let scene = emptyScene();
  let replaced = 0;

  for (const event of log) {
    const next = applyEvent(scene, event);
    replaced += scene.rounds.filter(
      (record, index) =>
        record.round < event.round && next.rounds[index] !== record,
    ).length;
    for (const [id, job] of scene.jobs) {
      const closed = job.progress.every((each) => each.state !== 'open');
      if (closed && next.jobs.get(id) !== job) replaced += 1;
    }
    scene = next;
  }

  expect(log).toHaveLength(8399);
  expect(scene.rounds).toHaveLength(323);
  expect(replaced).toBe(0);
});

test('a bankruptcy keeps the jobs that are not open for the bot', () => {
  const scene = sceneOf([started(), arrived(1, 1), missed(1, 1, 1)]);

  const after = fold(numbered([bankrupted(1, 1)]), scene);

  expect(after.jobs.get(1)).toBe(scene.jobs.get(1));
});

const OPEN: readonly Body[] = [started(), arrived(1, 1), bid(1, 1, 1, 9)];

test.each<[string, readonly Body[]]>([
  ['an event before the start', [cleared(1, 3)]],
  ['a second start', [started(), started()]],
  ['a start with no bot', [started(0)]],
  ['a start with nine bots', [started(9)]],
  ['an earlier round', [started(), cleared(2, 1), cleared(1, 1)]],
  ['an event after the end', [started(), ended(1, []), cleared(1, 1)]],
  ['a price outside any round', [started(), cleared(0, 1)]],
  ['a job that arrives twice', [...OPEN, arrived(1, 1)]],
  ['a bid of an unknown seat', [...OPEN, bid(1, 3, 1, 9)]],
  ['a bid of seat zero', [...OPEN, bid(1, 0, 1, 9)]],
  ['a bid on an unknown job', [...OPEN, bid(1, 1, 2, 9)]],
  ['a failure of an unknown seat', [...OPEN, failed(1, 3)]],
  ['a fee of an unknown seat', [...OPEN, charged(1, 3, 1)]],
  ['a bankruptcy of an unknown seat', [...OPEN, bankrupted(1, 3)]],
  ['an unknown winner', [...OPEN, ended(1, [3])]],
  ['a win without a bid', [...OPEN, won(1, 2, 1, 9, 1)]],
  ['a win at another price', [...OPEN, won(1, 1, 1, 8, 1)]],
  ['a loss on another job', [...OPEN, lost(1, 1, 2, 9)]],
  ['a loss in a later round', [...OPEN, lost(2, 1, 1, 9)]],
  [
    'a second outcome for one bid',
    [...OPEN, lost(1, 1, 1, 9), lost(1, 1, 1, 9)],
  ],
  ['a win on a closed job', [...OPEN, missed(1, 1, 1), won(1, 1, 1, 9, 1)]],
  ['a completion of an unknown job', [...OPEN, completed(1, 1, 2)]],
  [
    'a miss after the completion',
    [...OPEN, completed(1, 1, 1), missed(1, 1, 1)],
  ],
])('refuses %s', (_, bodies) => {
  expect(() => sceneOf(bodies)).toThrow(UnfitEventError);
});
