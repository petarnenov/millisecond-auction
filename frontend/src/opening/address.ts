const MATCH_PARAMETER = 'match';
const TOURNAMENT_PARAMETER = 'tournament';
const LEADERBOARD_PARAMETER = 'leaderboard';
const EDITOR_PARAMETER = 'editor';

export const EDITOR_ADDRESS = `?${EDITOR_PARAMETER}`;
export const LEADERBOARD_ADDRESS = `?${LEADERBOARD_PARAMETER}`;

/** The page that an address asks for. Without a request it is the opening match. */
export type Page =
  | { readonly kind: 'match'; readonly matchId: string }
  | { readonly kind: 'tournament'; readonly tournamentId: string }
  | { readonly kind: 'leaderboard' }
  | { readonly kind: 'editor' }
  | { readonly kind: 'opening' };

/** Of several requests the first in the order of the page kinds wins. */
export function requestedPage(address: URL): Page {
  const matchId = requestedMatchId(address);
  if (matchId) return { kind: 'match', matchId };
  const tournamentId = address.searchParams.get(TOURNAMENT_PARAMETER);
  if (tournamentId) return { kind: 'tournament', tournamentId };
  if (address.searchParams.has(LEADERBOARD_PARAMETER)) {
    return { kind: 'leaderboard' };
  }
  if (address.searchParams.has(EDITOR_PARAMETER)) return { kind: 'editor' };
  return { kind: 'opening' };
}

export function requestedMatchId(address: URL): string | undefined {
  return address.searchParams.get(MATCH_PARAMETER) || undefined;
}

export function addMatchId(address: URL, matchId: string): void {
  address.searchParams.set(MATCH_PARAMETER, matchId);
}

export function matchAddress(matchId: string): string {
  return addressWith(MATCH_PARAMETER, matchId);
}

export function tournamentAddress(tournamentId: string): string {
  return addressWith(TOURNAMENT_PARAMETER, tournamentId);
}

function addressWith(parameter: string, value: string): string {
  return `?${String(new URLSearchParams({ [parameter]: value }))}`;
}
