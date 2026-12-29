import {
  act,
  cleanup,
  fireEvent,
  render,
  screen,
} from '@testing-library/react';
import { afterEach, describe, expect, test } from 'vitest';
import type { MatchEvent } from '../match/matchEvent';
import {
  appendEvent,
  closedRoundCount,
  emptyTimeline,
  type Timeline,
} from '../match/timeline';
import { PlaybackClock } from '../replay/PlaybackClock';
import { TimelineBar } from './TimelineBar';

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

/**
 * Three closed rounds and an open fourth. In round 2 equal bids of two bots are settled
 * differently and bot 3 goes bankrupt; in round 3 bot 2 takes the sole lead from bot 1.
 */
const RUNNING = timelineOf([
  started(3, 10),
  { type: 'JOB_ARRIVED', round: 1, job: 1, size: 9, deadline: 9, reward: 20 },
  charged(1, 2, 5),
  charged(1, 3, 5),
  ...auction(2, [1, 4, 1], [2, 4]),
  charged(2, 3, 95),
  bankrupted(2, 3),
  charged(3, 1, 50),
  charged(4, 1, 1),
]);

function show(timeline: Timeline = RUNNING) {
  const clock = clockOf(timeline);
  render(<TimelineBar timeline={timeline} rounds={10} clock={clock} />);
  return clock;
}

const slider = () =>
  screen.getByRole<HTMLInputElement>('slider', { name: 'Round' });
const choose = (round: number) => {
  fireEvent.change(slider(), { target: { value: String(round) } });
};
const valueText = () => slider().getAttribute('aria-valuetext');
const button = (name: string) => screen.getByRole('button', { name });
const pressed = () =>
  ['Backward', 'Pause', 'Forward'].filter(
    (name) => button(name).getAttribute('aria-pressed') === 'true',
  );
const lanes = () =>
  screen.getAllByRole('listitem').map((lane) => ({
    text: lane.textContent,
    marks: [...lane.querySelectorAll('line')].map((line) =>
      Number(line.getAttribute('x1')),
    ),
  }));

afterEach(cleanup);

describe('the buttons', () => {
  test('show that the match plays forwards at first', () => {
    show();

    expect(pressed()).toEqual(['Forward']);
  });

  test.each(['Backward', 'Pause', 'Forward'])(
    'show %s as the only pressed one after it is pressed',
    (name) => {
      show();
      fireEvent.click(button('Pause'));

      fireEvent.click(button(name));

      expect(pressed()).toEqual([name]);
    },
  );

  test('follow a mode that the clock changes', () => {
    const clock = show();

    act(() => {
      clock.play('backward');
    });

    expect(pressed()).toEqual(['Backward']);
  });
});

describe('the slider', () => {
  test('spans all rounds of the match', () => {
    show();

    expect([slider().type, slider().min, slider().max]).toEqual([
      'range',
      '1',
      '10',
    ]);
  });

  test('is disabled while no round is closed', () => {
    show(timelineOf([started(3, 10), charged(1, 2, 5)]));

    expect(slider().disabled).toBe(true);
  });

  test('is enabled once a round is closed', () => {
    show();

    expect(slider().disabled).toBe(false);
  });

  test('pauses on the chosen round', () => {
    show();

    choose(2);

    expect(slider().value).toBe('2');
    expect(pressed()).toEqual(['Pause']);
  });

  test('goes no further than the last closed round', () => {
    show();

    choose(8);

    expect(slider().value).toBe('3');
  });

  test.each([
    [1, 'Round 1 of 10'],
    [2, 'Round 2 of 10, close auction, bankruptcy'],
    [3, 'Round 3 of 10, lead change'],
  ])('reads round %i as "%s"', (round, text) => {
    show();

    choose(round);

    expect(valueText()).toBe(text);
  });
});

test('draws each marker in its lane, in the middle of its round', () => {
  show();

  expect(screen.getByRole('region', { name: 'Timeline' })).toBeTruthy();
  expect(lanes()).toEqual([
    { text: 'Close auctions: 1', marks: [1.5] },
    { text: 'Lead changes: 1', marks: [2.5] },
    { text: 'Bankruptcies: 1', marks: [1.5] },
  ]);
  expect(
    screen
      .getByRole('region', { name: 'Timeline' })
      .querySelector('svg')
      ?.getAttribute('viewBox'),
  ).toBe('0 0 10 1');
});
