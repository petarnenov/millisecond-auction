import { field, hasText, jsonPost, request, type Reply } from './http';

export type MatchStatus = 'RUNNING' | 'FINISHED' | 'VOID';

export type Answer<T> = Reply<T, 'notFound'>;

export interface MatchReport {
  readonly matchId: string;
  readonly status: MatchStatus;
  /** The SHA-256 of the strategy code of each seat, the first seat first. */
  readonly codeHashes: readonly string[];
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

const CODE_HASH = /^[0-9a-f]{64}$/;

// A refused ID or sequence number names no match that could be read.
const NO_SUCH_MATCH = new Map([
  [400, 'notFound'],
  [404, 'notFound'],
] as const);

export function readStatus(
  matchId: string,
  signal: AbortSignal,
): Promise<Answer<MatchReport>> {
  return request(
    matchUrl(matchId),
    { signal },
    {
      read: async (response) => toReport(await response.json()),
      outcomes: NO_SUCH_MATCH,
    },
  );
}

/** The lines of the event log from that sequence number on. */
export function readEvents(
  matchId: string,
  from: number,
  signal: AbortSignal,
): Promise<Answer<readonly string[]>> {
  const url = `${matchUrl(matchId)}/events?from=${String(from)}`;
  return request(
    url,
    { signal },
    {
      read: async (response) => {
        const log = await response.text();
        return log.split('\n').filter((line) => line !== '');
      },
      outcomes: NO_SUCH_MATCH,
    },
  );
}

/** Answers with the ID of the started match. */
export function startMatch(
  match: NewMatch,
): Promise<Reply<string, 'invalid' | 'notFound'>> {
  return request('/api/matches', jsonPost(match), {
    read: async (response) => {
      const body: unknown = await response.json();
      return hasText(body, 'matchId') ? body.matchId : undefined;
    },
    outcomes: new Map([
      [400, 'invalid'],
      [404, 'notFound'],
    ]),
  });
}

function matchUrl(matchId: string): string {
  return `/api/matches/${encodeURIComponent(matchId)}`;
}

function toReport(body: unknown): MatchReport | undefined {
  if (!hasText(body, 'matchId') || !hasText(body, 'status')) return undefined;
  const status = STATUSES.find((known) => known === body.status);
  const codeHashes = toCodeHashes(field(body, 'codeHashes'));
  return status && codeHashes && { matchId: body.matchId, status, codeHashes };
}

function toCodeHashes(value: unknown): readonly string[] | undefined {
  return Array.isArray(value) && value.every(isCodeHash) ? value : undefined;
}

function isCodeHash(value: unknown): value is string {
  return typeof value === 'string' && CODE_HASH.test(value);
}
