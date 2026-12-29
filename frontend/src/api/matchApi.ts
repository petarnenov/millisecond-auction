export type MatchStatus = 'RUNNING' | 'FINISHED' | 'VOID';

export type Answer<T> =
  | { readonly kind: 'ok'; readonly value: T }
  | { readonly kind: 'notFound' }
  | { readonly kind: 'unavailable' };

export interface MatchReport {
  readonly matchId: string;
  readonly status: MatchStatus;
}

export interface NewMatch {
  readonly strategyVersionIds: readonly string[];
  readonly seed: number;
  readonly thinkingFee: {
    readonly credits: number;
    readonly instructions: number;
  };
}

const STATUSES: readonly MatchStatus[] = ['RUNNING', 'FINISHED', 'VOID'];

export function readStatus(
  matchId: string,
  signal: AbortSignal,
): Promise<Answer<MatchReport>> {
  return request(matchUrl(matchId), { signal }, async (response) =>
    toReport(await response.json()),
  );
}

/** The lines of the event log from that sequence number on. */
export function readEvents(
  matchId: string,
  from: number,
  signal: AbortSignal,
): Promise<Answer<readonly string[]>> {
  const url = `${matchUrl(matchId)}/events?from=${String(from)}`;
  return request(url, { signal }, async (response) => {
    const log = await response.text();
    return log.split('\n').filter((line) => line !== '');
  });
}

export function listHouseVersionIds(): Promise<Answer<readonly string[]>> {
  return request('/api/strategies', {}, async (response) =>
    toHouseVersionIds(await response.json()),
  );
}

/** Answers with the ID of the started match. */
export function startMatch(match: NewMatch): Promise<Answer<string>> {
  const init = {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(match),
  };
  return request('/api/matches', init, async (response) => {
    const body: unknown = await response.json();
    return hasText(body, 'matchId') ? body.matchId : undefined;
  });
}

function matchUrl(matchId: string): string {
  return `/api/matches/${encodeURIComponent(matchId)}`;
}

/** The body of an error answer is never read: its text is not meant for the page. */
async function request<T>(
  url: string,
  init: RequestInit,
  read: (response: Response) => Promise<T | undefined>,
): Promise<Answer<T>> {
  try {
    const response = await fetch(url, init);
    if (response.status === 400 || response.status === 404) {
      return { kind: 'notFound' };
    }
    const value = response.ok ? await read(response) : undefined;
    return value === undefined
      ? { kind: 'unavailable' }
      : { kind: 'ok', value };
  } catch {
    // A failed connection, an abort and a broken body all mean no answer.
    return { kind: 'unavailable' };
  }
}

function toReport(body: unknown): MatchReport | undefined {
  if (!hasText(body, 'matchId') || !hasText(body, 'status')) return undefined;
  const status = STATUSES.find((known) => known === body.status);
  return status && { matchId: body.matchId, status };
}

function toHouseVersionIds(body: unknown): string[] | undefined {
  if (!Array.isArray(body)) return undefined;
  const ids: string[] = [];
  for (const strategy of body as unknown[]) {
    if (!hasText(strategy, 'origin') || !hasText(strategy, 'versionId')) {
      return undefined;
    }
    if (strategy.origin === 'HOUSE') ids.push(strategy.versionId);
  }
  return ids;
}

function hasText<K extends string>(
  value: unknown,
  key: K,
): value is Record<K, string> {
  return (
    typeof value === 'object' &&
    value !== null &&
    typeof (value as Partial<Record<K, unknown>>)[key] === 'string'
  );
}
