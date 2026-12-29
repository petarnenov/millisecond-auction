const MATCH_PARAMETER = 'match';
const EDITOR_PARAMETER = 'editor';

export const EDITOR_ADDRESS = `?${EDITOR_PARAMETER}`;

export function requestedMatchId(address: URL): string | undefined {
  return address.searchParams.get(MATCH_PARAMETER) || undefined;
}

/** A requested match wins over the editor. */
export function asksForEditor(address: URL): boolean {
  return (
    !requestedMatchId(address) && address.searchParams.has(EDITOR_PARAMETER)
  );
}

export function addMatchId(address: URL, matchId: string): void {
  address.searchParams.set(MATCH_PARAMETER, matchId);
}

export function matchAddress(matchId: string): string {
  return `?${String(new URLSearchParams({ [MATCH_PARAMETER]: matchId }))}`;
}
