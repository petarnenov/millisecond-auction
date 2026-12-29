import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest';
import {
  listHouseBots,
  listStrategies,
  saveStrategy,
  validateStrategy,
} from './strategyApi';

const RAW = 'org.postgresql.util.PSQLException: refused at db-internal:5432';
const UNAVAILABLE = { kind: 'unavailable' };

const fetch = vi.fn<(url: string, init: RequestInit) => Promise<Response>>();
const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status });
const answers = (response: Response) => fetch.mockResolvedValue(response);

beforeEach(() => {
  vi.stubGlobal('fetch', fetch);
});

afterEach(() => {
  vi.unstubAllGlobals();
  fetch.mockReset();
});

const post = (body: string) => ({
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body,
});

test('lists the house strategies only, with version and name', async () => {
  answers(
    json([
      { origin: 'HOUSE', versionId: 'a', name: 'Alpha' },
      { origin: 'PLAYER', versionId: 'b', name: 'Mine' },
      { origin: 'HOUSE', versionId: 'c', name: 'Gamma' },
    ]),
  );

  expect(await listHouseBots()).toEqual({
    kind: 'ok',
    value: [
      { versionId: 'a', name: 'Alpha' },
      { versionId: 'c', name: 'Gamma' },
    ],
  });
  expect(fetch).toHaveBeenCalledWith('/api/strategies', {});
});

test('posts the code to validate and answers that it is valid', async () => {
  answers(json({ valid: true, rounds: 50 }));

  expect(await validateStrategy('code')).toEqual({
    kind: 'ok',
    value: { valid: true, rounds: 50 },
  });
  expect(fetch).toHaveBeenCalledWith(
    '/api/strategies/validate',
    post('{"code":"code"}'),
  );
});

test.each([
  'SYNTAX_ERROR',
  'MISSING_DECIDE',
  'INVALID_OUTPUT',
  'EXCEPTION',
  'LIMIT_EXCEEDED',
])('answers with the problem %s and its round', async (code) => {
  answers(json({ valid: false, problem: { code, round: 3 } }));

  expect(await validateStrategy('code')).toEqual({
    kind: 'ok',
    value: { valid: false, problem: { code, round: 3 } },
  });
});

test('posts name and code to save and answers with the version', async () => {
  answers(json({ versionId: 'v', versionNumber: 4 }, 201));

  expect(await saveStrategy('Mine', 'code')).toEqual({
    kind: 'ok',
    value: { versionId: 'v', versionNumber: 4 },
  });
  expect(fetch).toHaveBeenCalledWith(
    '/api/strategies',
    post('{"name":"Mine","code":"code"}'),
  );
});

const list = () => listHouseBots();
const { signal } = new AbortController();
const listAll = () => listStrategies(signal);
const validate = () => validateStrategy('code');
const save = () => saveStrategy('Mine', 'code');

test.each([
  ['list', 400, 'unavailable', list],
  ['list', 404, 'unavailable', list],
  ['list', 500, 'unavailable', list],
  ['list all', 400, 'unavailable', listAll],
  ['list all', 500, 'unavailable', listAll],
  ['validate', 400, 'invalid', validate],
  ['validate', 409, 'unavailable', validate],
  ['validate', 500, 'unavailable', validate],
  ['validate', 503, 'unavailable', validate],
  ['save', 400, 'invalid', save],
  ['save', 409, 'houseName', save],
  ['save', 404, 'unavailable', save],
  ['save', 500, 'unavailable', save],
  ['save', 503, 'unavailable', save],
])(
  '%s takes %i as %s and keeps no error text',
  async (_, status, kind, call) => {
    answers(json({ message: RAW }, status));

    expect(await call()).toStrictEqual({ kind });
  },
);

describe.each([
  ['list', list],
  ['list all', listAll],
  ['validate', validate],
  ['save', save],
])('%s', (_, call) => {
  test('takes a failed connection as unavailable without its text', async () => {
    fetch.mockRejectedValue(new TypeError(RAW));

    expect(await call()).toStrictEqual(UNAVAILABLE);
  });

  test('takes a body that is no JSON as unavailable', async () => {
    answers(new Response(RAW));

    expect(await call()).toStrictEqual(UNAVAILABLE);
  });
});

test.each([
  null,
  {},
  'text',
  [null],
  [{ versionId: 'a', name: 'Alpha' }],
  [{ origin: 'HOUSE', name: 'Alpha' }],
  [{ origin: 'HOUSE', versionId: 'a' }],
  [{ origin: 'HOUSE', versionId: 1, name: 'Alpha' }],
  [{ origin: 'GUEST', versionId: 'a', name: 'Alpha' }],
])('takes the strategy list %j as unavailable', async (body) => {
  answers(json(body));

  expect(await list()).toEqual(UNAVAILABLE);
});

test.each([
  null,
  'text',
  {},
  { rounds: 1 },
  { valid: 'true', rounds: 1 },
  { valid: true },
  { valid: true, rounds: '1' },
  { valid: true, rounds: 1.5 },
  { valid: false },
  { valid: false, problem: null },
  { valid: false, problem: { round: 1 } },
  { valid: false, problem: { code: 'NEW_PROBLEM', round: 1 } },
  { valid: false, problem: { code: 'EXCEPTION' } },
  { valid: false, problem: { code: 'EXCEPTION', round: '1' } },
  { problem: { code: 'EXCEPTION', round: 1 } },
])('takes the validation body %j as unavailable', async (body) => {
  answers(json(body));

  expect(await validate()).toEqual(UNAVAILABLE);
});

test.each([
  null,
  {},
  { versionId: 'v' },
  { versionNumber: 1 },
  { versionId: 1, versionNumber: 1 },
  { versionId: 'v', versionNumber: '1' },
  { versionId: 'v', versionNumber: 1.5 },
])('takes the save body %j as unavailable', async (body) => {
  answers(json(body, 201));

  expect(await save()).toEqual(UNAVAILABLE);
});

test('lists the latest version of every strategy', async () => {
  const strategies = [
    { origin: 'HOUSE', versionId: 'a', name: 'Alpha', versionNumber: 1 },
    { origin: 'PLAYER', versionId: 'b', name: 'Mine', versionNumber: 3 },
  ];
  answers(json(strategies));

  expect(await listAll()).toEqual({ kind: 'ok', value: strategies });
  expect(fetch).toHaveBeenCalledWith('/api/strategies', { signal });
});

const STRATEGY = {
  origin: 'HOUSE',
  versionId: 'a',
  name: 'Alpha',
  versionNumber: 1,
};

test.each([
  {},
  [null],
  [STRATEGY, { ...STRATEGY, versionNumber: undefined }],
  [{ ...STRATEGY, versionNumber: 1.5 }],
  [{ ...STRATEGY, versionNumber: '1' }],
  [{ ...STRATEGY, origin: 'GUEST' }],
  [{ ...STRATEGY, origin: undefined }],
  [{ ...STRATEGY, versionId: undefined }],
  [{ ...STRATEGY, name: undefined }],
])('takes the full strategy list %j as unavailable', async (body) => {
  answers(json(body));

  expect(await listAll()).toEqual(UNAVAILABLE);
});
