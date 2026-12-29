import {
  field,
  hasText,
  isWholeNumber,
  jsonPost,
  listOf,
  request,
  type Reply,
} from './http';
import type { Answer, MatchStatus, NewMatch } from './matchApi';
import { toOrigin, type Strategy } from './strategyApi';

export type TournamentStatus = 'RUNNING' | 'FINISHED';

export interface TournamentMatch {
  readonly matchId: string;
  readonly status: MatchStatus;
  /** The first seat first. */
  readonly strategyVersionIds: readonly string[];
  /** Empty unless the match is finished with a solvent bot. */
  readonly winners: readonly string[];
}

export interface Tournament {
  readonly status: TournamentStatus;
  readonly matches: readonly TournamentMatch[];
}

export interface TournamentRating {
  readonly tournamentId: string;
  readonly rating: number;
}

export interface LeaderboardEntry extends Strategy {
  readonly rating: number;
  /** The oldest tournament first. */
  readonly history: readonly TournamentRating[];
}

const TOURNAMENT_STATUSES: readonly TournamentStatus[] = [
  'RUNNING',
  'FINISHED',
];
const MATCH_STATUSES: readonly MatchStatus[] = ['RUNNING', 'FINISHED', 'VOID'];
const BOTS_PER_MATCH = 2;

const NO_SUCH_TOURNAMENT = new Map([
  [400, 'notFound'],
  [404, 'notFound'],
] as const);

/** Answers with the ID of the started tournament. */
export function startTournament(
  tournament: NewMatch,
): Promise<Reply<string, 'invalid' | 'notFound'>> {
  return request('/api/tournaments', jsonPost(tournament), {
    read: async (response) => {
      const body: unknown = await response.json();
      return hasText(body, 'tournamentId') ? body.tournamentId : undefined;
    },
    outcomes: new Map([
      [400, 'invalid'],
      [404, 'notFound'],
    ]),
  });
}

export function readTournament(
  tournamentId: string,
  signal: AbortSignal,
): Promise<Answer<Tournament>> {
  return request(
    `/api/tournaments/${encodeURIComponent(tournamentId)}`,
    { signal },
    {
      read: async (response) => toTournament(await response.json()),
      outcomes: NO_SUCH_TOURNAMENT,
    },
  );
}

/** The highest rating first. */
export function readLeaderboard(
  signal: AbortSignal,
): Promise<Reply<readonly LeaderboardEntry[]>> {
  return request(
    '/api/leaderboard',
    { signal },
    { read: async (response) => listOf(await response.json(), toEntry) },
  );
}

function toTournament(body: unknown): Tournament | undefined {
  const status = TOURNAMENT_STATUSES.find(
    (known) => known === field(body, 'status'),
  );
  const matches = listOf(field(body, 'matches'), toMatch);
  return status && matches && { status, matches };
}

function toMatch(match: unknown): TournamentMatch | undefined {
  if (!hasText(match, 'matchId')) return undefined;
  const status = MATCH_STATUSES.find(
    (known) => known === field(match, 'status'),
  );
  const strategyVersionIds = listOf(field(match, 'strategyVersionIds'), toText);
  const winners = listOf(field(match, 'winners'), toText);
  if (!status || strategyVersionIds?.length !== BOTS_PER_MATCH || !winners) {
    return undefined;
  }
  return winners.every((winner) => strategyVersionIds.includes(winner))
    ? { matchId: match.matchId, status, strategyVersionIds, winners }
    : undefined;
}

function toText(value: unknown): string | undefined {
  return typeof value === 'string' ? value : undefined;
}

function toEntry(entry: unknown): LeaderboardEntry | undefined {
  if (!hasText(entry, 'versionId') || !hasText(entry, 'name')) return undefined;
  const origin = toOrigin(field(entry, 'origin'));
  const versionNumber = field(entry, 'versionNumber');
  const rating = field(entry, 'rating');
  const history = listOf(field(entry, 'history'), toRating);
  if (!origin || !isWholeNumber(versionNumber) || !isWholeNumber(rating)) {
    return undefined;
  }
  const { versionId, name } = entry;
  return history && { versionId, name, origin, versionNumber, rating, history };
}

function toRating(tournament: unknown): TournamentRating | undefined {
  const rating = field(tournament, 'rating');
  return hasText(tournament, 'tournamentId') && isWholeNumber(rating)
    ? { tournamentId: tournament.tournamentId, rating }
    : undefined;
}
