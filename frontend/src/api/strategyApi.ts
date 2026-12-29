import { field, hasText, jsonPost, request, type Reply } from './http';

export interface HouseBot {
  readonly versionId: string;
  readonly name: string;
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

export function listHouseBots(): Promise<Reply<readonly HouseBot[]>> {
  return request(
    '/api/strategies',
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
  if (!Array.isArray(body)) return undefined;
  const bots: HouseBot[] = [];
  for (const strategy of body as unknown[]) {
    if (
      !hasText(strategy, 'origin') ||
      !hasText(strategy, 'versionId') ||
      !hasText(strategy, 'name')
    ) {
      return undefined;
    }
    const { origin, versionId, name } = strategy;
    if (origin === 'HOUSE') bots.push({ versionId, name });
  }
  return bots;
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

function isWholeNumber(value: unknown): value is number {
  return Number.isSafeInteger(value);
}
