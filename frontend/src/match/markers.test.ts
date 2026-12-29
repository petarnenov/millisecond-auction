import { describe, expect, test } from 'vitest';
import type { MatchEvent } from './matchEvent';
import { markersOf } from './markers';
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

const ended = (round: number, winners: readonly number[]): Body => ({
  type: 'MATCH_ENDED',
  round,
  winners,
});

const timelineOf = (bodies: readonly Body[]) =>
  numbered(bodies).reduce(appendEvent, emptyTimeline());

/** The markers of a log whose rounds are all closed. */
function markersIn(log: readonly Body[]) {
  const last = log.at(-1)?.round ?? 0;
  return markersOf(timelineOf([...log, ended(last, [])]).closed);
}

describe('close auction', () => {
  const auction = (...bids: readonly Body[]) =>
    markersIn([started(), arrived(1, 1), ...bids]);

  test('marks a draw between equal bids of different bots', () => {
    expect(
      auction(
        bid(1, 1, 1, 9),
        bid(1, 2, 1, 9),
        won(1, 1, 1, 9, 9),
        lost(1, 2, 1, 9),
      ),
    ).toEqual([{ kind: 'closeAuction', round: 1 }]);
  });

  test.each<[string, readonly Body[]]>([
    [
      'a draw between two bids of one bot',
      [bid(1, 1, 1, 9), bid(1, 1, 1, 9), won(1, 1, 1, 9, 9), lost(1, 1, 1, 9)],
    ],
    [
      'equal bids that both lost',
      [bid(1, 1, 1, 0), bid(1, 2, 1, 0), lost(1, 1, 1, 0), lost(1, 2, 1, 0)],
    ],
    [
      'a loser one credit below the winner',
      [bid(1, 1, 1, 9), bid(1, 2, 1, 8), won(1, 1, 1, 9, 8), lost(1, 2, 1, 8)],
    ],
  ])('does not mark %s', (_, bids) => {
    expect(auction(...bids)).toEqual([]);
  });
});

describe('lead change', () => {
  /** Bot 1 leads alone after round 1. */
  const BOT_1_LEADS = [started(), charged(1, 2, 10), charged(1, 3, 20)];
  const changeTo = (round: number, leader: number, previous: number) => ({
    kind: 'leadChange',
    round,
    leader,
    previous,
  });

  test('does not mark the first sole leader of a match', () => {
    expect(
      markersIn([started(), cleared(1, 1), charged(2, 2, 1), charged(2, 3, 1)]),
    ).toEqual([]);
  });

  test('marks another bot that leads alone, after rounds with a shared lead', () => {
    const markers = markersIn([
      ...BOT_1_LEADS,
      charged(2, 1, 10),
      cleared(3, 1),
      charged(4, 1, 5),
    ]);

    expect(markers).toEqual([changeTo(4, 2, 1)]);
  });

  test('does not mark the same bot that leads alone again after a shared lead', () => {
    const markers = markersIn([
      ...BOT_1_LEADS,
      charged(2, 1, 10),
      charged(3, 2, 1),
    ]);

    expect(markers).toEqual([]);
  });

  test('marks the lead that passes on with the bankruptcy of the leader', () => {
    expect(markersIn([...BOT_1_LEADS, bankrupted(2, 1)])).toEqual([
      changeTo(2, 2, 1),
      { kind: 'bankruptcy', round: 2, seat: 1 },
    ]);
  });

  test('stays the same for the earlier rounds while the match grows', () => {
    const log = [
      ...BOT_1_LEADS,
      charged(2, 1, 15),
      charged(3, 2, 30),
      cleared(4, 1),
    ];
    const { closed } = timelineOf(log);
    const expected = [changeTo(2, 2, 1), changeTo(3, 1, 2)];

    expect(markersOf(closed.slice(0, 3))).toEqual(expected.slice(0, 1));
    expect(markersOf(closed)).toEqual(expected);
    expect(markersOf(closed)).toEqual(expected);
  });
});

test('marks every bankruptcy of a round', () => {
  const markers = markersIn([started(), bankrupted(1, 2), bankrupted(1, 3)]);

  expect(markers).toEqual([
    { kind: 'bankruptcy', round: 1, seat: 2 },
    { kind: 'bankruptcy', round: 1, seat: 3 },
  ]);
});
