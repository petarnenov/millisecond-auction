import { describe, expect, test } from 'vitest';
import type { MatchEvent } from './matchEvent';
import { botRoundsOf, type BotRound } from './roundView';
import { emptyScene } from './scene';
import { appendEvent, emptyTimeline } from './timeline';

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

const started = (bots = 2, cores = 2): Body => ({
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

/** The bots of a round of a match whose log ends with that round. */
function roundOf(round: number, log: readonly Body[]): readonly BotRound[] {
  const { closed } = timelineOf([...log, ended(round, [])]);
  const [before, after] = [closed[round - 1], closed[round]];
  if (!before || !after) throw new Error('the round is not closed');
  return botRoundsOf(before, after);
}

function inputOf(bots: readonly BotRound[], seat: number) {
  const bot = bots[seat - 1];
  if (bot?.kind !== 'asked') throw new Error('the bot was not asked');
  return bot.input;
}

const job = (id: number, slicesLeft: number, deadline = 8) => ({
  id,
  slicesLeft,
  deadline,
  reward: 20,
});

test('gives the credits held before the round and those left after it', () => {
  const [bot] = roundOf(2, [
    started(),
    arrived(1, 1),
    charged(1, 1, 10),
    bid(2, 1, 1, 7),
    won(2, 1, 1, 7, 3),
    charged(2, 1, 2),
  ]);

  expect(bot).toMatchObject({ input: { credits: 90 }, creditsAfter: 85 });
});

test('gives the clearing price of the round before, none in the first', () => {
  const log = [started(), cleared(1, 6), cleared(2, 2)];

  expect(inputOf(roundOf(1, log.slice(0, 2)), 1).lastClearingPrice).toBeNull();
  expect(inputOf(roundOf(2, log), 1).lastClearingPrice).toBe(6);
});

test('counts the slices a bot still lacks, by its own wins only', () => {
  const bots = roundOf(2, [
    started(),
    arrived(1, 1, 3),
    bid(1, 1, 1, 5),
    won(1, 1, 1, 5, 1),
    cleared(2, 1),
  ]);

  expect(inputOf(bots, 1).jobs).toEqual([job(1, 2)]);
  expect(inputOf(bots, 2).jobs).toEqual([job(1, 3)]);
});

test('lists the carried jobs and the arriving one in the order of arrival, as before the decision', () => {
  const bots = roundOf(2, [
    started(),
    arrived(1, 5),
    arrived(2, 3),
    bid(2, 1, 3, 5),
    won(2, 1, 3, 5, 1),
  ]);

  expect(inputOf(bots, 1).jobs).toEqual([job(5, 2), job(3, 2)]);
});

test('lists a job in the round of its deadline, also when it is missed there', () => {
  const bots = roundOf(2, [
    started(),
    arrived(1, 1, 2, 2),
    missed(2, 1, 1),
    missed(2, 2, 1),
  ]);

  expect(inputOf(bots, 1).jobs).toEqual([job(1, 2, 2)]);
});

test.each<[string, Body]>([
  ['completed', completed(1, 1, 1)],
  ['missed', missed(1, 1, 1)],
])('drops a job that the bot has %s, for that bot only', (_, closing) => {
  const bots = roundOf(2, [started(), arrived(1, 1), closing, cleared(2, 1)]);

  expect(inputOf(bots, 1).jobs).toEqual([]);
  expect(inputOf(bots, 2).jobs).toEqual([job(1, 2)]);
});

test('tells the number of bids, no bid and a failed decision apart', () => {
  const bots = roundOf(1, [
    started(3),
    arrived(1, 1),
    bid(1, 1, 1, 5),
    bid(1, 1, 1, 4),
    failed(1, 3),
  ]);

  expect(bots.map((bot) => bot.kind === 'asked' && bot.answer)).toEqual([
    { kind: 'bids', count: 2 },
    { kind: 'noBid' },
    { kind: 'failed', reason: 'LIMIT_EXCEEDED' },
  ]);
});

describe('a bankrupt bot', () => {
  const log = [started(), charged(1, 2, 100), bankrupted(1, 2), cleared(2, 1)];

  test('was still asked in the round of its bankruptcy', () => {
    expect(roundOf(1, log.slice(0, 3))[1]).toMatchObject({
      kind: 'asked',
      creditsAfter: 0,
    });
  });

  test('has no view afterwards', () => {
    expect(roundOf(2, log)[1]).toEqual({
      kind: 'bankrupt',
      seat: 2,
      creditsAfter: 0,
    });
  });
});

test('gives no bot for a scene without a round', () => {
  expect(botRoundsOf(emptyScene(), emptyScene())).toEqual([]);
});
