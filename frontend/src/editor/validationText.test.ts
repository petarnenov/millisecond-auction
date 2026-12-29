import { expect, test } from 'vitest';
import type { Problem, ValidationReply } from '../api/strategyApi';
import { validationText } from './validationText';

const problem = (code: Problem['code']): ValidationReply => ({
  kind: 'ok',
  value: { valid: false, problem: { code, round: 7 } },
});

test.each<[string, ValidationReply, string]>([
  [
    'a valid strategy',
    { kind: 'ok', value: { valid: true, rounds: 50 } },
    'The strategy is valid. It played 50 rounds without a problem.',
  ],
  [
    'a syntax error',
    problem('SYNTAX_ERROR'),
    'The code is not valid JavaScript. If a place in the editor is underlined, start there.',
  ],
  [
    'a missing decide',
    problem('MISSING_DECIDE'),
    'The code has no exported function named decide.',
  ],
  [
    'an invalid output',
    problem('INVALID_OUTPUT'),
    'Round 7: decide returned something that is not a valid answer. Return { bids: [{ jobId, price }], memory } with jobs from the input and whole prices whose total you can pay.',
  ],
  ['an exception', problem('EXCEPTION'), 'Round 7: the code threw an error.'],
  [
    'a breached limit',
    problem('LIMIT_EXCEEDED'),
    'Round 7: the strategy went over a limit: too many statements, too much memory, too many nested calls, or a source or answer that is too long.',
  ],
  [
    'refused characters',
    { kind: 'invalid' },
    'The code cannot be checked. It contains characters that are not allowed.',
  ],
  [
    'no usable answer',
    { kind: 'unavailable' },
    'The strategy could not be checked. Try again.',
  ],
])('tells about %s', (_, reply, text) => {
  expect(validationText(reply)).toBe(text);
});
