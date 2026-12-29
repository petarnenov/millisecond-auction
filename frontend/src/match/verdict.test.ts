import { describe, expect, test } from 'vitest';
import type { Bid, MatchFormat, RoundRecord } from './scene';
import { clearingOf, judgedBids } from './verdict';

const format = (cores: number, reservePrice = 1): MatchFormat => ({
  rounds: 10,
  startingCredits: 100,
  cores,
  reservePrice,
});

const won = (seat: number, price: number, paid: number): Bid => ({
  seat,
  job: 1,
  price,
  outcome: { kind: 'won', paid },
});

const lost = (seat: number, price: number): Bid => ({
  seat,
  job: 1,
  price,
  outcome: { kind: 'lost' },
});

const record = (
  clearingPrice: number | null,
  bids: readonly Bid[],
): RoundRecord => ({
  round: 1,
  clearingPrice,
  bids,
  failures: [],
  fees: [],
  bankruptcies: [],
  credits: [],
});

const verdicts = (bids: readonly Bid[], rules: MatchFormat) =>
  judgedBids(record(null, bids), rules).map(({ verdict }) => verdict);

describe('the verdict of a bid', () => {
  test('is won among the highest bids, or outbid by the lowest winning one', () => {
    const bids = [lost(3, 5), won(2, 8, 5), won(1, 9, 5)];

    expect(verdicts(bids, format(2))).toEqual([
      { kind: 'won', paid: 5, cores: 2 },
      { kind: 'won', paid: 5, cores: 2 },
      { kind: 'outbid', lowestWinning: 8 },
    ]);
  });

  test('is a draw for the winner and the loser of equal bids, the winner first', () => {
    const bids = [lost(1, 9), won(2, 9, 9)];

    expect(verdicts(bids, format(1))).toEqual([
      { kind: 'wonDraw', paid: 9 },
      { kind: 'lostDraw', lowestWinning: 9 },
    ]);
  });

  test('is a draw also between two equal bids of one bot', () => {
    const bids = [won(1, 9, 9), lost(1, 9)];

    expect(verdicts(bids, format(1)).map(({ kind }) => kind)).toEqual([
      'wonDraw',
      'lostDraw',
    ]);
  });

  test('is won with a free core when fewer bids won than there are cores, also at the reserve price', () => {
    expect(verdicts([won(1, 5, 5)], format(4, 5))).toEqual([
      { kind: 'wonFreeCore', paid: 5 },
    ]);
  });

  test('is below the reserve price for a bid under it, with or without a winner', () => {
    const below = { kind: 'belowReserve', reservePrice: 5 };

    expect(verdicts([lost(1, 4), lost(2, 3)], format(4, 5))).toEqual([
      below,
      below,
    ]);
    expect(verdicts([won(1, 9, 5), lost(2, 4)], format(1, 5))[1]).toEqual(
      below,
    );
  });

  test('is not given to a bid that is not settled yet', () => {
    const open: Bid = { seat: 1, job: 1, price: 9, outcome: { kind: 'open' } };

    expect(verdicts([open], format(1))).toEqual([]);
  });

  test('lists equal losing bids by seat, then by job', () => {
    const bids = [lost(2, 3), { ...lost(1, 3), job: 2 }, lost(1, 3)];

    const judged = judgedBids(record(9, bids), format(1, 5));

    expect(judged.map(({ bid }) => [bid.seat, bid.job])).toEqual([
      [1, 1],
      [1, 2],
      [2, 1],
    ]);
  });
});

describe('what set the clearing price', () => {
  test.each<[string, number, readonly Bid[], string]>([
    ['the highest losing bid', 8, [won(1, 9, 8), lost(2, 8)], 'losingBid'],
    [
      'a losing bid at the reserve price',
      5,
      [won(1, 9, 5), lost(2, 5)],
      'losingBid',
    ],
    ['the reserve price with no loser', 5, [won(1, 9, 5)], 'reservePrice'],
    [
      'the reserve price above the loser',
      5,
      [won(1, 9, 5), lost(2, 4)],
      'reservePrice',
    ],
    [
      'the reserve price when all bids are below it',
      5,
      [lost(1, 4)],
      'reservePrice',
    ],
    ['no bid', 5, [], 'noBid'],
  ])('is %s', (_, price, bids, setBy) => {
    expect(clearingOf(record(price, bids), format(1, 5))).toEqual({
      price,
      setBy,
    });
  });

  test('is unknown before the round has a price', () => {
    expect(clearingOf(record(null, []), format(1))).toBeNull();
  });
});
