import type { TournamentMatch } from '../api/tournamentApi';

export type MatchResult =
  | { readonly kind: 'pending' }
  | { readonly kind: 'won'; readonly seat: number }
  | { readonly kind: 'draw' }
  | { readonly kind: 'void' };

export function resultOf({
  status,
  strategyVersionIds,
  winners,
}: TournamentMatch): MatchResult {
  if (status === 'RUNNING') return { kind: 'pending' };
  if (status === 'VOID') return { kind: 'void' };
  const [winner, another] = winners;
  return winner === undefined || another !== undefined
    ? { kind: 'draw' }
    : { kind: 'won', seat: strategyVersionIds.indexOf(winner) + 1 };
}
