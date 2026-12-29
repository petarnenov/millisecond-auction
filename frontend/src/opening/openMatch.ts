import { startMatch } from '../api/matchApi';
import { listHouseBots } from '../api/strategyApi';
import { addMatchId, requestedMatchId } from './address';
import { NO_THINKING_FEE, randomSeed } from './matchDefaults';

export type Opening =
  | { readonly kind: 'opened'; readonly matchId: string }
  | { readonly kind: 'failed' };

/** The match of the address, or else a new match of the house bots, written into the address. */
export async function openMatch(): Promise<Opening> {
  const address = new URL(window.location.href);
  const requested = requestedMatchId(address);
  if (requested) return { kind: 'opened', matchId: requested };

  const matchId = await startHouseMatch();
  if (matchId === undefined) return { kind: 'failed' };

  addMatchId(address, matchId);
  window.history.replaceState(null, '', address);
  return { kind: 'opened', matchId };
}

async function startHouseMatch(): Promise<string | undefined> {
  const house = await listHouseBots();
  if (house.kind !== 'ok') return undefined;

  const started = await startMatch({
    strategyVersionIds: house.value.map((bot) => bot.versionId),
    seed: randomSeed(),
    thinkingFee: NO_THINKING_FEE,
  });
  return started.kind === 'ok' ? started.value : undefined;
}
