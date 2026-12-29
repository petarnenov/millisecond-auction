const NUMBER_FIELDS = {
  MATCH_STARTED: [
    'engineVersion',
    'bots',
    'cores',
    'rounds',
    'virtualMillisPerSlice',
    'startingCredits',
    'reservePrice',
  ],
  JOB_ARRIVED: ['job', 'size', 'deadline', 'reward'],
  BID_SUBMITTED: ['bot', 'job', 'price'],
  DECISION_FAILED: ['bot'],
  CLEARING_PRICE_SET: ['price'],
  BID_WON: ['bot', 'job', 'price', 'paid'],
  BID_LOST: ['bot', 'job', 'price'],
  JOB_COMPLETED: ['bot', 'job', 'reward'],
  DEADLINE_MISSED: ['bot', 'job'],
  THINKING_FEE_CHARGED: ['bot', 'fee'],
  BOT_BANKRUPT: ['bot'],
  MATCH_ENDED: [],
} as const;

const DECISION_FAILURES = [
  'INVALID_OUTPUT',
  'EXCEPTION',
  'LIMIT_EXCEEDED',
] as const;

export type DecisionFailure = (typeof DECISION_FAILURES)[number];

type EventType = keyof typeof NUMBER_FIELDS;

interface OtherFields {
  DECISION_FAILED: { readonly reason: DecisionFailure };
  MATCH_ENDED: { readonly winners: readonly number[] };
}

type EventOfType<T extends EventType> = {
  readonly match: string;
  readonly sequence: number;
  readonly round: number;
  readonly type: T;
} & Readonly<Record<(typeof NUMBER_FIELDS)[T][number], number>> &
  (T extends keyof OtherFields ? OtherFields[T] : unknown);

export type MatchEvent = { [T in EventType]: EventOfType<T> }[EventType];

type Json = Readonly<Record<string, unknown>>;

const OTHER_FIELDS: {
  readonly [T in keyof OtherFields]: (json: Json) => OtherFields[T] | undefined;
} = {
  DECISION_FAILED: ({ reason }) => {
    const known = DECISION_FAILURES.find((failure) => failure === reason);
    return known && { reason: known };
  },
  MATCH_ENDED: ({ winners }) =>
    Array.isArray(winners) && winners.every(isWholeNumber)
      ? { winners }
      : undefined,
};

/** Returns nothing for a line that is not an event of this match. */
export function parseEvent(
  line: string,
  matchId: string,
): MatchEvent | undefined {
  const json = parseObject(line);
  if (json?.match !== matchId || !isEventType(json.type)) return undefined;

  const numbers = readNumbers(json, json.type);
  const others = hasOtherFields(json.type) ? OTHER_FIELDS[json.type](json) : {};
  if (!numbers || !others) return undefined;

  return {
    match: matchId,
    type: json.type,
    ...numbers,
    ...others,
  } as MatchEvent;
}

function parseObject(line: string): Json | undefined {
  try {
    const value: unknown = JSON.parse(line);
    return isObject(value) ? value : undefined;
  } catch {
    return undefined;
  }
}

function readNumbers(
  json: Json,
  type: EventType,
): Record<string, number> | undefined {
  const names = ['sequence', 'round', ...NUMBER_FIELDS[type]];
  const numbers: Record<string, number> = {};
  for (const name of names) {
    const value = json[name];
    if (!isWholeNumber(value)) return undefined;
    numbers[name] = value;
  }
  return numbers;
}

function isObject(value: unknown): value is Json {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function isWholeNumber(value: unknown): value is number {
  return Number.isSafeInteger(value);
}

function isEventType(value: unknown): value is EventType {
  return typeof value === 'string' && Object.hasOwn(NUMBER_FIELDS, value);
}

function hasOtherFields(type: EventType): type is keyof OtherFields {
  return Object.hasOwn(OTHER_FIELDS, type);
}
