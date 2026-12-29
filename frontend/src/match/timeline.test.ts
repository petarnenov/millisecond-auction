import { describe, expect, test } from 'vitest';
import type { MatchEvent } from './matchEvent';
import { applyEvent, emptyScene } from './scene';
import {
  appendEvent,
  closedRoundCount,
  emptyTimeline,
  type Timeline,
} from './timeline';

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

const started = (bots = 3, cores = 2): Body => ({
  type: 'MATCH_STARTED',
  round: 0,
  engineVersion: 1,
  bots,
  cores,
  rounds: 10,
  virtualMillisPerSlice: 10,
  startingCredits: 100,
  reservePrice: 1,
});

const arrived = (round: number, job: number, size = 2, deadline = 8): Body => ({
  type: 'JOB_ARRIVED',
  round,
  job,
  size,
  deadline,
  reward: 20,
});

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

const completed = (round: number, bot: number, job: number): Body => ({
  type: 'JOB_COMPLETED',
  round,
  bot,
  job,
  reward: 20,
});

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

const failed = (round: number, bot: number): Body => ({
  type: 'DECISION_FAILED',
  round,
  bot,
  reason: 'LIMIT_EXCEEDED',
});

const ended = (round: number, winners: readonly number[]): Body => ({
  type: 'MATCH_ENDED',
  round,
  winners,
});

const timelineOf = (bodies: readonly Body[]) =>
  numbered(bodies).reduce(appendEvent, emptyTimeline());

/** Three bots over four rounds, with a draw, a missed job, a failure and a bankruptcy. */
const COMPLETE_MATCH: readonly Body[] = [
  started(),
  arrived(1, 1),
  bid(1, 1, 1, 9),
  bid(1, 2, 1, 9),
  bid(1, 3, 1, 9),
  cleared(1, 9),
  won(1, 1, 1, 9, 9),
  won(1, 2, 1, 9, 9),
  lost(1, 3, 1, 9),
  charged(1, 3, 5),
  arrived(2, 2, 1, 2),
  failed(2, 3),
  bid(2, 1, 1, 4),
  cleared(2, 1),
  won(2, 1, 1, 4, 1),
  completed(2, 1, 1),
  missed(2, 1, 2),
  missed(2, 2, 2),
  missed(2, 3, 2),
  cleared(3, 1),
  charged(3, 3, 95),
  bankrupted(3, 3),
  cleared(4, 1),
  ended(4, [1]),
];

const EVENTS = numbered(COMPLETE_MATCH);

/** Without the timeline: the plain reducer over the events up to a round, by their round field. */
const sceneAfterRound = (round: number) =>
  EVENTS.filter((event) => event.round <= round).reduce(
    applyEvent,
    emptyScene(),
  );

describe('the entries of a complete match', () => {
  const timeline = timelineOf(COMPLETE_MATCH);

  test('are the start of the match and the scene after each round', () => {
    expect(timeline.closed).toEqual([0, 1, 2, 3, 4].map(sceneAfterRound));
  });

  test('end with the winners', () => {
    expect(timeline.closed.at(-1)?.winners).toEqual([1]);
    expect(timeline.closed.at(-1)).toBe(timeline.newest);
  });

  test('do not change when later events arrive', () => {
    const seen: Timeline[] = [emptyTimeline()];
    for (const event of EVENTS) {
      seen.push(appendEvent(seen.at(-1) ?? emptyTimeline(), event));
    }

    for (const { closed } of seen) {
      expect(closed).toEqual(timeline.closed.slice(0, closed.length));
    }
  });

  test.each<[number, readonly [number, boolean]]>([
    [0, [100, false]],
    [1, [95, false]],
    [2, [95, false]],
    [3, [0, true]],
    [4, [0, true]],
  ])(
    'keep the standing of a bot after round %i',
    (round, [credits, bankrupt]) => {
      expect(timeline.closed[round]?.bots[2]).toEqual({
        seat: 3,
        credits,
        bankrupt,
      });
    },
  );
});

describe('the closed rounds', () => {
  test.each<[string, readonly Body[], number]>([
    ['none before the match starts', [], 0],
    ['none at the start of the match', [started()], 0],
    ['none while the first round is open', [started(), cleared(1, 1)], 0],
    [
      'the first with the first event of the second',
      [started(), cleared(1, 1), cleared(2, 1)],
      1,
    ],
    [
      'the last one with the end of the match',
      [started(), cleared(1, 1), cleared(2, 1), ended(2, [1])],
      2,
    ],
    [
      'a round that the end of the match itself opens',
      [started(), cleared(1, 1), ended(2, [1])],
      2,
    ],
    ['none in a match that ends without a round', [started(), ended(0, [])], 0],
  ])('are %s', (_, log, count) => {
    expect(closedRoundCount(timelineOf(log))).toBe(count);
  });

  test('keep the winners of a match that ends without a round', () => {
    const { closed } = timelineOf([started(), ended(0, [1])]);

    expect(closed.map((scene) => scene.winners)).toEqual([[1]]);
  });
});
