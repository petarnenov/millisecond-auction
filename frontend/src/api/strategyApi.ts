import {
  field,
  hasText,
  isWholeNumber,
  jsonPost,
  listOf,
  request,
  type Reply,
} from './http';

export type StrategyOrigin = 'HOUSE' | 'PLAYER';

const ORIGINS: readonly StrategyOrigin[] = ['HOUSE', 'PLAYER'];

export interface HouseBot {
  readonly versionId: string;
  readonly name: string;
}

/** The latest version of a strategy. */
export interface Strategy extends HouseBot {
  readonly origin: StrategyOrigin;
  readonly versionNumber: number;
}

const PROBLEM_CODES = [
  'SYNTAX_ERROR',
  'MISSING_DECIDE',
  'INVALID_OUTPUT',
  'EXCEPTION',
  'LIMIT_EXCEEDED',
] as const;

export interface Problem {
  readonly code: (typeof PROBLEM_CODES)[number];
  readonly round: number;
}

export type Validation =
  | { readonly valid: true; readonly rounds: number }
  | { readonly valid: false; readonly problem: Problem };

export interface SavedStrategy {
  readonly versionId: string;
  readonly versionNumber: number;
}

export type ValidationReply = Reply<Validation, 'invalid'>;
export type SaveReply = Reply<SavedStrategy, 'invalid' | 'houseName'>;

const STRATEGIES_URL = '/api/strategies';

export function listStrategies(
  signal: AbortSignal,
): Promise<Reply<readonly Strategy[]>> {
  return request(
    STRATEGIES_URL,
    { signal },
    { read: async (response) => listOf(await response.json(), toStrategy) },
  );
}

export function listHouseBots(): Promise<Reply<readonly HouseBot[]>> {
  return request(
    STRATEGIES_URL,
    {},
    { read: async (response) => toHouseBots(await response.json()) },
  );
}

export function validateStrategy(code: string): Promise<ValidationReply> {
  return request('/api/strategies/validate', jsonPost({ code }), {
    read: async (response) => toValidation(await response.json()),
    outcomes: new Map([[400, 'invalid']]),
  });
}

export function saveStrategy(name: string, code: string): Promise<SaveReply> {
  return request('/api/strategies', jsonPost({ name, code }), {
    read: async (response) => toSavedStrategy(await response.json()),
    outcomes: new Map([
      [400, 'invalid'],
      [409, 'houseName'],
    ]),
  });
}

function toHouseBots(body: unknown): HouseBot[] | undefined {
  return listOf(body, toListed)
    ?.filter(({ origin }) => origin === 'HOUSE')
    .map(({ versionId, name }) => ({ versionId, name }));
}

function toListed(strategy: unknown) {
  if (!hasText(strategy, 'versionId') || !hasText(strategy, 'name')) {
    return undefined;
  }
  const origin = toOrigin(field(strategy, 'origin'));
  const { versionId, name } = strategy;
  return origin && { origin, versionId, name };
}

function toStrategy(strategy: unknown): Strategy | undefined {
  const listed = toListed(strategy);
  const versionNumber = field(strategy, 'versionNumber');
  return listed && isWholeNumber(versionNumber)
    ? { ...listed, versionNumber }
    : undefined;
}

export function toOrigin(value: unknown): StrategyOrigin | undefined {
  return ORIGINS.find((known) => known === value);
}

function toValidation(body: unknown): Validation | undefined {
  const valid = field(body, 'valid');
  if (valid === true) {
    const rounds = field(body, 'rounds');
    return isWholeNumber(rounds) ? { valid, rounds } : undefined;
  }
  const problem = toProblem(field(body, 'problem'));
  return valid === false && problem ? { valid, problem } : undefined;
}

function toProblem(problem: unknown): Problem | undefined {
  const code = PROBLEM_CODES.find((known) => known === field(problem, 'code'));
  const round = field(problem, 'round');
  return code && isWholeNumber(round) ? { code, round } : undefined;
}

function toSavedStrategy(body: unknown): SavedStrategy | undefined {
  const versionNumber = field(body, 'versionNumber');
  return hasText(body, 'versionId') && isWholeNumber(versionNumber)
    ? { versionId: body.versionId, versionNumber }
    : undefined;
}
