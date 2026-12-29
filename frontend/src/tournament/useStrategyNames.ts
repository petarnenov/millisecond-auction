import type { Reply } from '../api/http';
import { listStrategies, type Strategy } from '../api/strategyApi';
import { readLeaderboard } from '../api/tournamentApi';
import { usePolled } from '../polling/usePolled';

const RETRY_MS = 1000;

export interface StrategyNames {
  /** By version ID, nothing until both reads have succeeded once. */
  readonly versions: ReadonlyMap<string, Strategy> | undefined;
  readonly failed: boolean;
}

/** Read when the page opens, and again when the tournament has ended. */
export function useStrategyNames(ended: boolean): StrategyNames {
  const { answer, failed } = usePolled(ended ? 'ended' : 'opened', {
    load: readVersions,
    delayMs: RETRY_MS,
    isFinal: (reply) => reply.kind === 'ok',
  });
  return { versions: answer?.value, failed };
}

/** The latest version of each strategy and every rated version. */
async function readVersions(
  signal: AbortSignal,
): Promise<Reply<ReadonlyMap<string, Strategy>>> {
  const [latest, rated] = await Promise.all([
    listStrategies(signal),
    readLeaderboard(signal),
  ]);
  if (latest.kind !== 'ok' || rated.kind !== 'ok') {
    return { kind: 'unavailable' };
  }
  const versions = [...latest.value, ...rated.value];
  return {
    kind: 'ok',
    value: new Map(versions.map((version) => [version.versionId, version])),
  };
}
