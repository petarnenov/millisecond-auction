import type { RoundRecord, Scene } from './scene';
import { leaders } from './standings';

export type Marker = { readonly round: number } & (
  | { readonly kind: 'closeAuction' }
  | {
      readonly kind: 'leadChange';
      readonly leader: number;
      readonly previous: number;
    }
  | { readonly kind: 'bankruptcy'; readonly seat: number }
);

interface Tally {
  readonly markers: readonly Marker[];
  /** The last bot that led alone, up to and including this round. */
  readonly soleLeader: number | null;
}

const tallies = new WeakMap<Scene, Tally>();

/** The markers of the closed rounds; those of a round are worked out once. */
export function markersOf(closed: readonly Scene[]): readonly Marker[] {
  let soleLeader: number | null = null;
  return closed.slice(1).flatMap((scene) => {
    const tally = tallies.get(scene) ?? tallyOf(scene, soleLeader);
    tallies.set(scene, tally);
    soleLeader = tally.soleLeader;
    return tally.markers;
  });
}

function tallyOf(scene: Scene, previous: number | null): Tally {
  const record = scene.rounds.at(-1);
  if (!record) return { markers: [], soleLeader: previous };
  const { round } = record;
  const [first, ...others] = leaders(scene.bots);
  const soleLeader = first && others.length === 0 ? first.seat : previous;
  const markers: Marker[] = [];
  if (wasDrawBetweenBots(record)) {
    markers.push({ kind: 'closeAuction', round });
  }
  if (previous !== null && soleLeader !== null && soleLeader !== previous) {
    const leader = soleLeader;
    markers.push({ kind: 'leadChange', round, leader, previous });
  }
  for (const seat of record.bankruptcies) {
    markers.push({ kind: 'bankruptcy', round, seat });
  }
  return { markers, soleLeader };
}

function wasDrawBetweenBots({ bids }: RoundRecord): boolean {
  const winners = bids.filter((bid) => bid.outcome.kind === 'won');
  return bids.some(
    (loser) =>
      loser.outcome.kind === 'lost' &&
      winners.some(
        (winner) => winner.price === loser.price && winner.seat !== loser.seat,
      ),
  );
}
