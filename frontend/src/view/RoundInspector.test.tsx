import { act, cleanup, render, screen, within } from '@testing-library/react';
import { afterEach, describe, expect, test } from 'vitest';
import type { MatchEvent } from '../match/matchEvent';
import {
  appendEvent,
  closedRoundCount,
  emptyTimeline,
  type Timeline,
} from '../match/timeline';
import { PlaybackClock } from '../replay/PlaybackClock';
import { RoundInspector } from './RoundInspector';

const MATCH_ID = '00000000-0000-0000-0000-000000000001';

type WithoutHeader<E> = E extends unknown
  ? Omit<E, 'match' | 'sequence'>
  : never;

type Body = WithoutHeader<MatchEvent>;

const timelineOf = (bodies: readonly Body[]): Timeline =>
  bodies
    .map((body, index) => ({ match: MATCH_ID, sequence: index + 1, ...body }))
    .reduce(appendEvent, emptyTimeline());

const started = (
  bots: number,
  rounds: number,
  cores = 4,
  reservePrice = 1,
): Body => ({
  type: 'MATCH_STARTED',
  round: 0,
  engineVersion: 1,
  bots,
  cores,
  rounds,
  virtualMillisPerSlice: 10,
  startingCredits: 100,
  reservePrice,
});

const charged = (round: number, bot: number, fee: number): Body => ({
  type: 'THINKING_FEE_CHARGED',
  round,
  bot,
  fee,
});

const cleared = (round: number, price: number): Body => ({
  type: 'CLEARING_PRICE_SET',
  round,
  price,
});

/** The submissions of the bids of a round and how each was settled; a bid without a payment lost. */
const auction = (
  round: number,
  ...bids: readonly (readonly [bot: number, price: number, paid?: number])[]
): Body[] => [
  ...bids.map(([bot, price]): Body => ({
    type: 'BID_SUBMITTED',
    round,
    bot,
    job: 1,
    price,
  })),
  ...bids.map(([bot, price, paid]): Body =>
    paid === undefined
      ? { type: 'BID_LOST', round, bot, job: 1, price }
      : { type: 'BID_WON', round, bot, job: 1, price, paid },
  ),
];

const bankrupted = (round: number, bot: number): Body => ({
  type: 'BOT_BANKRUPT',
  round,
  bot,
});

/** A clock that knows the closed rounds of a timeline and that no frame moves. */
function clockOf(timeline: Timeline): PlaybackClock {
  const clock = new PlaybackClock();
  clock.setLimits({ closed: closedRoundCount(timeline), ended: false });
  return clock;
}

const arrived = (
  round: number,
  job: number,
  size: number,
  deadline: number,
  reward: number,
): Body => ({ type: 'JOB_ARRIVED', round, job, size, deadline, reward });

/**
 * Four cores, reserve price 5. In round 3 bots 1 and 2 bid 9 alike, bot 4 goes bankrupt and bot 3
 * takes the sole lead from bot 1.
 */
const MATCH = timelineOf([
  started(4, 50, 4, 5),
  arrived(1, 1, 6, 41, 60),
  cleared(1, 5),
  ...auction(1, [1, 3], [2, 8, 5]),
  charged(1, 3, 1),
  charged(1, 4, 1),
  { type: 'DECISION_FAILED', round: 2, bot: 3, reason: 'LIMIT_EXCEEDED' },
  cleared(2, 5),
  arrived(3, 2, 1, 8, 20),
  cleared(3, 9),
  ...auction(3, [1, 12, 9], [2, 12, 9], [1, 9, 9], [3, 9, 9], [2, 9], [3, 6]),
  bankrupted(3, 4),
  charged(4, 1, 1),
  { type: 'MATCH_ENDED', round: 4, winners: [3] },
]);

/** One core, reserve price 1: the losing bid of 3 sets the price. */
const ONE_CORE = timelineOf([
  started(2, 9, 1),
  arrived(1, 1, 1, 9, 20),
  cleared(1, 3),
  ...auction(1, [1, 5, 3], [2, 3]),
  { type: 'JOB_COMPLETED', round: 1, bot: 1, job: 1, reward: 20 },
  charged(2, 1, 1),
  { type: 'MATCH_ENDED', round: 2, winners: [1] },
]);

function show(timeline: Timeline = MATCH) {
  const clock = clockOf(timeline);
  render(<RoundInspector timeline={timeline} clock={clock} />);
  return clock;
}

function inspect(round: number, timeline: Timeline = MATCH) {
  const clock = show(timeline);
  act(() => {
    clock.seek(round);
  });
  return clock;
}

const region = () => screen.getByRole('region', { name: 'Round inspector' });
const sentences = () =>
  [...region().querySelectorAll('p')].map((each) => each.textContent);
const rows = (name: string) =>
  within(screen.getByRole('table', { name }))
    .getAllByRole('row')
    .slice(1)
    .map((row) =>
      [...row.querySelectorAll('th, td')].map((cell) => cell.textContent),
    );
const BIDS = 'Bids, the highest first';
const BOTS = 'What every bot saw';
const WHILE_PLAYING =
  'Press Pause or choose a round on the timeline to inspect it.';
const NO_MEMORY = 'The memory of a strategy is not recorded.';

afterEach(cleanup);

describe('when a round is open for inspection', () => {
  test('not while the match plays forwards', () => {
    show();

    expect(region().textContent).toBe(WHILE_PLAYING);
  });

  test('not while the match plays backwards', () => {
    const clock = inspect(3);

    act(() => {
      clock.play('backward');
    });

    expect(region().textContent).toBe(WHILE_PLAYING);
  });

  test('when a round is chosen', () => {
    inspect(3);

    expect(sentences()[0]).toMatch(/^Round 3\./);
  });

  test('not while no round is closed', () => {
    const clock = show(timelineOf([started(2, 9), charged(1, 1, 1)]));

    act(() => {
      clock.pause();
    });

    expect(region().textContent).toBe(WHILE_PLAYING);
  });
});

describe('the sentences about a round', () => {
  test.each<[string, number, Timeline]>([
    [
      'Round 3. 4 cores were for sale, the reserve price was 5. The clearing price was 9, the highest losing bid.',
      3,
      MATCH,
    ],
    [
      'Round 1. 4 cores were for sale, the reserve price was 5. The clearing price was 5, the reserve price, because no higher bid lost.',
      1,
      MATCH,
    ],
    [
      'Round 2. 4 cores were for sale, the reserve price was 5. The clearing price was 5, the reserve price, because no bid was made.',
      2,
      MATCH,
    ],
    ['Round 4. 4 cores were for sale, the reserve price was 5.', 4, MATCH],
    [
      'Round 1. 1 core was for sale, the reserve price was 1. The clearing price was 3, the highest losing bid.',
      1,
      ONE_CORE,
    ],
  ])('say "%s"', (text, round, timeline) => {
    inspect(round, timeline);

    expect(sentences()[0]).toBe(text);
  });

  test('name no marker of another round', () => {
    inspect(1);

    expect(sentences().slice(1)).toEqual([NO_MEMORY]);
  });

  test('name each marker of the round, and that memory is not recorded', () => {
    inspect(3);

    expect(sentences().slice(1)).toEqual([
      'Close auction: a draw decided between equal bids of different bots.',
      'Bot 3 now leads alone; the last sole leader was Bot 1.',
      'Bot 4 went bankrupt.',
      NO_MEMORY,
    ]);
  });
});

describe('the bids of a round', () => {
  test('are listed the highest first, each with why it won or lost', () => {
    inspect(3);

    expect(rows(BIDS)).toEqual([
      ['Bot 1', '1', '12', 'Won, paid 9: one of the 4 highest bids'],
      ['Bot 2', '1', '12', 'Won, paid 9: one of the 4 highest bids'],
      [
        'Bot 1',
        '1',
        '9',
        'Won the draw, paid 9: equal to the highest losing bid',
      ],
      [
        'Bot 3',
        '1',
        '9',
        'Won the draw, paid 9: equal to the highest losing bid',
      ],
      [
        'Bot 2',
        '1',
        '9',
        'Lost the draw: equal to the lowest winning bid of 9',
      ],
      ['Bot 3', '1', '6', 'Lost: the lowest winning bid was 9'],
    ]);
  });

  test('say when a core was free and when a bid was below the reserve price', () => {
    inspect(1);

    expect(rows(BIDS)).toEqual([
      ['Bot 2', '1', '8', 'Won, paid 5: a core was free for it'],
      ['Bot 1', '1', '3', 'Lost: below the reserve price of 5'],
    ]);
  });

  test('name the one core as the highest bid', () => {
    inspect(1, ONE_CORE);

    expect(rows(BIDS)[0]).toEqual([
      'Bot 1',
      '1',
      '5',
      'Won, paid 3: the highest bid',
    ]);
  });
});

describe('what every bot saw', () => {
  const FIRST_JOB = 'deadline round 41, reward 60';

  test('is the input before the round, its answer and its credits after it', () => {
    inspect(3);

    expect(rows(BOTS)).toEqual([
      [
        'Bot 1',
        '100',
        '5',
        `Job 1: 6 slices left, ${FIRST_JOB}Job 2: 1 slice left, deadline round 8, reward 20`,
        '2 bids',
        '82',
      ],
      [
        'Bot 2',
        '95',
        '5',
        `Job 1: 5 slices left, ${FIRST_JOB}Job 2: 1 slice left, deadline round 8, reward 20`,
        '2 bids',
        '86',
      ],
      [
        'Bot 3',
        '99',
        '5',
        `Job 1: 6 slices left, ${FIRST_JOB}Job 2: 1 slice left, deadline round 8, reward 20`,
        '2 bids',
        '90',
      ],
      [
        'Bot 4',
        '99',
        '5',
        `Job 1: 6 slices left, ${FIRST_JOB}Job 2: 1 slice left, deadline round 8, reward 20`,
        'No bid',
        '99',
      ],
    ]);
  });

  test('has no clearing price before the first round, and counts one bid', () => {
    inspect(1);

    expect(rows(BOTS)[0]).toEqual([
      'Bot 1',
      '100',
      'none',
      `Job 1: 6 slices left, ${FIRST_JOB}`,
      '1 bid',
      '100',
    ]);
  });

  test('says why a strategy gave no bid', () => {
    inspect(2);

    expect(rows(BOTS)[2]?.[4]).toBe('No bid: limit exceeded');
  });

  test('has no input and no answer for a bankrupt bot', () => {
    inspect(4);

    expect(rows(BOTS)[3]).toEqual(['Bot 4', '-', '-', '-', 'Bankrupt', '99']);
  });

  test('shows a bot without an open job with a dash', () => {
    inspect(2, ONE_CORE);

    expect(rows(BOTS)[0]?.[3]).toBe('-');
  });
});
