import { describe, expect, test } from 'vitest';
import { parseEvent } from './matchEvent';

const MATCH_ID = '00000000-0000-0000-0000-000000000001';

type Body = { readonly type: string; readonly round: number } & Record<
  string,
  unknown
>;

const FAILED: Body = {
  type: 'DECISION_FAILED',
  round: 1,
  bot: 1,
  reason: 'EXCEPTION',
};
const ENDED: Body = { type: 'MATCH_ENDED', round: 1, winners: [1] };
const BANKRUPT: Body = { type: 'BOT_BANKRUPT', round: 1, bot: 1 };
const STARTED: Body = {
  type: 'MATCH_STARTED',
  round: 0,
  engineVersion: 1,
  bots: 2,
  cores: 4,
  rounds: 10,
  virtualMillisPerSlice: 10,
  startingCredits: 100,
  reservePrice: 1,
};

const at = { round: 1, bot: 1, job: 1 };

const CASES: readonly Body[] = [
  STARTED,
  { type: 'JOB_ARRIVED', round: 1, job: 1, size: 2, deadline: 8, reward: 20 },
  { type: 'BID_SUBMITTED', ...at, price: 9 },
  FAILED,
  { type: 'CLEARING_PRICE_SET', round: 1, price: 3 },
  { type: 'BID_WON', ...at, price: 9, paid: 3 },
  { type: 'BID_LOST', ...at, price: 9 },
  { type: 'JOB_COMPLETED', ...at, reward: 20 },
  { type: 'DEADLINE_MISSED', ...at },
  { type: 'THINKING_FEE_CHARGED', round: 1, bot: 1, fee: 2 },
  BANKRUPT,
  ENDED,
];

const numberFields = (body: Body) => [
  'sequence',
  ...Object.keys(body).filter((name) =>
    ['type', 'reason', 'winners'].every((other) => other !== name),
  ),
];

function fieldsOf(body: Body): Record<string, unknown> {
  return { match: MATCH_ID, sequence: 1, ...body };
}

function parse(fields: unknown) {
  return parseEvent(JSON.stringify(fields), MATCH_ID);
}

test('the cases cover each of the twelve event types', () => {
  expect(new Set(CASES.map((body) => body.type)).size).toBe(12);
});

describe.each(CASES)('$type', (body) => {
  test('is read with all its fields', () => {
    expect(parse(fieldsOf(body))).toEqual(fieldsOf(body));
  });

  test.each(numberFields(body))('needs %s as a whole safe number', (name) => {
    const unfit = [undefined, null, '1', 1.5, Number.MAX_SAFE_INTEGER + 1];

    for (const value of unfit) {
      expect(parse({ ...fieldsOf(body), [name]: value })).toBeUndefined();
    }
  });
});

test.each(['INVALID_OUTPUT', 'EXCEPTION', 'LIMIT_EXCEEDED'] as const)(
  'reads the failure reason %s',
  (reason) => {
    const body = { ...FAILED, reason };

    expect(parse(fieldsOf(body))).toEqual(fieldsOf(body));
  },
);

test.each(['SYNTAX_ERROR', undefined, 1])(
  'refuses the failure reason %s',
  (reason) => {
    expect(parse({ ...fieldsOf(FAILED), reason })).toBeUndefined();
  },
);

test.each([undefined, 1, '1', [1.5], ['1']])(
  'refuses the winners %j',
  (winners) => {
    expect(parse({ ...fieldsOf(ENDED), winners })).toBeUndefined();
  },
);

test.each(['JOB_STARTED', 'toString', 1, undefined])(
  'refuses the type %s',
  (type) => {
    expect(parse({ ...fieldsOf(BANKRUPT), type })).toBeUndefined();
  },
);

test('refuses an event of another match', () => {
  const line = JSON.stringify(fieldsOf(STARTED));

  expect(parseEvent(line, 'another-match')).toBeUndefined();
});

test.each(['', 'not json', '{"match":', 'null', '[]', '"text"', '7'])(
  'refuses the line %j',
  (line) => {
    expect(parseEvent(line, MATCH_ID)).toBeUndefined();
  },
);

test('drops fields that the event type does not have', () => {
  const body = BANKRUPT;

  expect(parse({ ...fieldsOf(body), note: 'x' })).toEqual(fieldsOf(body));
});
