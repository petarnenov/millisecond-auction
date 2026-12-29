import type { Bid, MatchFormat, RoundRecord } from './scene';

export type Verdict =
  | { readonly kind: 'won'; readonly paid: number; readonly cores: number }
  | { readonly kind: 'wonFreeCore'; readonly paid: number }
  | { readonly kind: 'wonDraw'; readonly paid: number }
  | { readonly kind: 'belowReserve'; readonly reservePrice: number }
  | { readonly kind: 'lostDraw'; readonly lowestWinning: number }
  | { readonly kind: 'outbid'; readonly lowestWinning: number };

export interface JudgedBid {
  readonly bid: Bid;
  readonly verdict: Verdict;
}

export interface ClearingPrice {
  readonly price: number;
  readonly setBy: 'losingBid' | 'reservePrice' | 'noBid';
}

interface Auction {
  readonly format: MatchFormat;
  readonly winners: number;
  readonly lowestWinning: number;
  readonly highestLosing: number;
}

/** The settled bids of a round, the highest first and a winner before an equal loser. */
export function judgedBids(
  record: RoundRecord,
  format: MatchFormat,
): readonly JudgedBid[] {
  const auction = auctionOf(record, format);
  return record.bids
    .toSorted(byRank)
    .flatMap((bid) =>
      bid.outcome.kind === 'open'
        ? []
        : [{ bid, verdict: verdictOf(bid, auction) }],
    );
}

export function clearingOf(
  { bids, clearingPrice }: RoundRecord,
  { reservePrice }: MatchFormat,
): ClearingPrice | null {
  if (clearingPrice === null) return null;
  if (bids.length === 0) return { price: clearingPrice, setBy: 'noBid' };
  const losingBidSetIt = bids.some(
    ({ outcome, price }) =>
      outcome.kind === 'lost' &&
      price === clearingPrice &&
      price >= reservePrice,
  );
  return {
    price: clearingPrice,
    setBy: losingBidSetIt ? 'losingBid' : 'reservePrice',
  };
}

function auctionOf({ bids }: RoundRecord, format: MatchFormat): Auction {
  const pricesOf = (kind: 'won' | 'lost') =>
    bids.filter((bid) => bid.outcome.kind === kind).map((bid) => bid.price);
  const winning = pricesOf('won');
  return {
    format,
    winners: winning.length,
    lowestWinning: Math.min(...winning),
    highestLosing: Math.max(...pricesOf('lost')),
  };
}

function byRank(first: Bid, second: Bid): number {
  return (
    second.price - first.price ||
    Number(second.outcome.kind === 'won') -
      Number(first.outcome.kind === 'won') ||
    first.seat - second.seat ||
    first.job - second.job
  );
}

function verdictOf({ price, outcome }: Bid, auction: Auction): Verdict {
  const { format, winners, lowestWinning, highestLosing } = auction;
  if (outcome.kind === 'won') {
    const { paid } = outcome;
    if (price === highestLosing) return { kind: 'wonDraw', paid };
    if (winners < format.cores) return { kind: 'wonFreeCore', paid };
    return { kind: 'won', paid, cores: format.cores };
  }
  if (price < format.reservePrice) {
    return { kind: 'belowReserve', reservePrice: format.reservePrice };
  }
  return price === lowestWinning
    ? { kind: 'lostDraw', lowestWinning }
    : { kind: 'outbid', lowestWinning };
}
