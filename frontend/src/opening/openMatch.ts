import { listHouseVersionIds, startMatch } from '../api/matchApi';

export type Opening =
  | { readonly kind: 'opened'; readonly matchId: string }
  | { readonly kind: 'failed' };

const MATCH_PARAMETER = 'match';

// Provisional: INTENT section 14 leaves the level of the thinking fee open, so none is charged.
const NO_THINKING_FEE = { credits: 0, instructions: 1 };

/** The match of the address, or else a new match of the house bots, written into the address. */
export async function openMatch(): Promise<Opening> {
  const address = new URL(window.location.href);
  const requested = address.searchParams.get(MATCH_PARAMETER);
  if (requested) return { kind: 'opened', matchId: requested };

  const matchId = await startHouseMatch();
  if (matchId === undefined) return { kind: 'failed' };

  address.searchParams.set(MATCH_PARAMETER, matchId);
  window.history.replaceState(null, '', address);
  return { kind: 'opened', matchId };
}

async function startHouseMatch(): Promise<string | undefined> {
  const house = await listHouseVersionIds();
  if (house.kind !== 'ok') return undefined;

  const started = await startMatch({
    strategyVersionIds: house.value,
    seed: randomSeed(),
    thinkingFee: NO_THINKING_FEE,
  });
  return started.kind === 'ok' ? started.value : undefined;
}

function randomSeed(): number {
  return Math.round((Math.random() * 2 - 1) * Number.MAX_SAFE_INTEGER);
}
