import {
  cleanup,
  fireEvent,
  render,
  screen,
  within,
} from '@testing-library/react';
import { act, Profiler, StrictMode } from 'react';
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest';
import type { DecisionFailure, MatchEvent } from '../match/matchEvent';
import type * as HeadlineModule from './Headline';
import { MatchView } from './MatchView';

/** The headline is drawn whenever the view renders again, so it counts the renders of the view. */
const headline = vi.hoisted(() => ({ renders: 0 }));

vi.mock('./Headline', async (importOriginal) => {
  const real = await importOriginal<typeof HeadlineModule>();
  return {
    Headline: (props: Parameters<typeof real.Headline>[0]) => {
      headline.renders += 1;
      return real.Headline(props);
    },
  };
});

const MATCH_ID = '00000000-0000-0000-0000-000000000001';
const CODE_HASHES = ['1'.repeat(64), '2'.repeat(64)];

type WithoutHeader<E> = E extends unknown
  ? Omit<E, 'match' | 'sequence'>
  : never;

type Body = WithoutHeader<MatchEvent>;

const numbered = (bodies: readonly Body[]): MatchEvent[] =>
  bodies.map((body, index) => ({
    match: MATCH_ID,
    sequence: index + 1,
    ...body,
  }));

const toLines = (bodies: readonly Body[]) =>
  numbered(bodies).map((event) => JSON.stringify(event));

const started = (bots = 2, rounds = 10, startingCredits = 100): Body => ({
  type: 'MATCH_STARTED',
  round: 0,
  engineVersion: 1,
  bots,
  cores: 4,
  rounds,
  virtualMillisPerSlice: 10,
  startingCredits,
  reservePrice: 1,
});

const arrived = (
  round: number,
  job: number,
  size = 2,
  deadline = 8,
  reward = 20,
): Body => ({ type: 'JOB_ARRIVED', round, job, size, deadline, reward });

const bid = (round: number, bot: number, job: number, price: number): Body => ({
  type: 'BID_SUBMITTED',
  round,
  bot,
  job,
  price,
});

const cleared = (round: number, price: number): Body => ({
  type: 'CLEARING_PRICE_SET',
  round,
  price,
});

const won = (
  round: number,
  bot: number,
  job: number,
  price: number,
  paid: number,
): Body => ({ type: 'BID_WON', round, bot, job, price, paid });

const lost = (
  round: number,
  bot: number,
  job: number,
  price: number,
): Body => ({
  type: 'BID_LOST',
  round,
  bot,
  job,
  price,
});

const completed = (
  round: number,
  bot: number,
  job: number,
  reward = 20,
): Body => ({ type: 'JOB_COMPLETED', round, bot, job, reward });

const missed = (round: number, bot: number, job: number): Body => ({
  type: 'DEADLINE_MISSED',
  round,
  bot,
  job,
});

const charged = (round: number, bot: number, fee: number): Body => ({
  type: 'THINKING_FEE_CHARGED',
  round,
  bot,
  fee,
});

const bankrupted = (round: number, bot: number): Body => ({
  type: 'BOT_BANKRUPT',
  round,
  bot,
});

const failed = (
  round: number,
  bot: number,
  reason: DecisionFailure = 'EXCEPTION',
): Body => ({ type: 'DECISION_FAILED', round, bot, reason });

const ended = (round: number, winners: readonly number[]): Body => ({
  type: 'MATCH_ENDED',
  round,
  winners,
});

/** Two bots, one job of two slices: bot 1 wins both and completes it, bot 2 loses. */
const SHORT_MATCH: readonly Body[] = [
  started(2, 2),
  arrived(1, 1),
  bid(1, 1, 1, 9),
  bid(1, 1, 1, 9),
  bid(1, 2, 1, 3),
  cleared(1, 3),
  won(1, 1, 1, 9, 3),
  won(1, 1, 1, 9, 3),
  lost(1, 2, 1, 3),
  completed(1, 1, 1),
  charged(1, 2, 5),
  cleared(2, 1),
  ended(2, [1]),
];

class FakeSocket {
  onopen: (() => void) | null = null;
  onmessage: ((message: { data: unknown }) => void) | null = null;
  onclose: ((end: { code: number; reason: string }) => void) | null = null;
  closed = false;

  constructor(readonly url: string) {}

  close(): void {
    this.closed = true;
  }
}

interface Request {
  readonly url: string;
  readonly signal: AbortSignal | undefined;
}

type Route = (request: Request) => Response | Promise<Response>;

const statusRoute =
  (status: string): Route =>
  () =>
    new Response(
      JSON.stringify({ matchId: MATCH_ID, status, codeHashes: CODE_HASHES }),
    );

/** Replaces fetch, WebSocket, the animation frames, the time of them and the timers. */
function fakeBrowser() {
  vi.useFakeTimers();
  const sockets: FakeSocket[] = [];
  const requests: Request[] = [];
  const frames = new Map<number, () => void>();
  let lastFrame = 0;
  const api = { route: statusRoute('RUNNING') };
  let millis = 0;
  vi.spyOn(performance, 'now').mockImplementation(() => millis);

  vi.stubGlobal(
    'WebSocket',
    class extends FakeSocket {
      constructor(url: string) {
        super(url);
        sockets.push(this);
      }
    },
  );
  vi.stubGlobal('fetch', async (url: string, init: RequestInit = {}) => {
    const request = { url, signal: init.signal ?? undefined };
    requests.push(request);
    return api.route(request);
  });
  vi.stubGlobal('requestAnimationFrame', (callback: () => void) => {
    frames.set(++lastFrame, callback);
    return lastFrame;
  });
  vi.stubGlobal('cancelAnimationFrame', (frame: number) => {
    frames.delete(frame);
  });

  const socket = (): FakeSocket => {
    const latest = sockets.at(-1);
    if (!latest) throw new Error('no socket was opened');
    return latest;
  };
  const settle = (millis = 0) =>
    act(async () => {
      await vi.advanceTimersByTimeAsync(millis);
    });
  const runFrames = () => {
    act(() => {
      const due = [...frames.values()];
      frames.clear();
      due.forEach((callback) => {
        callback();
      });
    });
  };
  const paint = async () => {
    runFrames();
    await settle();
  };
  /** Lets so much time pass, in frames of a tenth of a second. */
  const playFor = (seconds: number) => {
    for (let frame = 0; frame < Math.round(seconds * 10); frame += 1) {
      millis += 100;
      runFrames();
    }
  };

  return {
    api,
    sockets,
    requests,
    frames,
    socket,
    settle,
    paint,
    playFor,
    async open() {
      act(() => socket().onopen?.());
      await paint();
    },
    async send(lines: readonly string[]) {
      act(() => {
        lines.forEach((data) => socket().onmessage?.({ data }));
      });
      await paint();
    },
    async end(code: number, reason = '') {
      act(() => socket().onclose?.({ code, reason }));
      await paint();
    },
  };
}

const LINES = toLines(SHORT_MATCH);
const WAITING = 'Waiting for the first round of the match.';
const LOST = 'The connection was lost. Trying again.';
const UNCONFIRMED =
  'The last round was played. The result is not confirmed yet.';

let browser: ReturnType<typeof fakeBrowser>;
let commits: number;

beforeEach(() => {
  browser = fakeBrowser();
  vi.stubGlobal('IS_REACT_ACT_ENVIRONMENT', true);
  commits = 0;
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  vi.useRealTimers();
  vi.restoreAllMocks();
});

async function show() {
  const view = render(
    <Profiler
      id="view"
      onRender={() => {
        commits += 1;
      }}
    >
      <MatchView matchId={MATCH_ID} />
    </Profiler>,
  );
  await browser.settle();
  return view;
}

async function showMatch(bodies: readonly Body[]) {
  const view = await show();
  await browser.open();
  await browser.send(toLines(bodies));
  return view;
}

const summary = () => screen.getByRole('region', { name: 'Summary' });
const says = (text: string) => within(summary()).queryByText(text) !== null;
const table = (name: string) => screen.getByRole('table', { name });
const rows = (name: string) =>
  within(table(name))
    .getAllByRole('row')
    .slice(1)
    .map((row) =>
      [...row.querySelectorAll('th, td')].map((cell) => cell.textContent),
    );
const STANDINGS = 'Standings';
const JOBS = 'Jobs: slices won of the size, per bot';
const ROUNDS = 'Rounds: clearing price and bids';

test('shows no fact of the match before its first event', async () => {
  await show();
  await browser.open();

  expect(summary().textContent).toBe(WAITING);
  expect(screen.queryByRole('table')).toBeNull();
  expect(screen.queryByRole('img')).toBeNull();
});

test('names the round, the number of bots and the winning rule', async () => {
  await showMatch(SHORT_MATCH.slice(0, 2));

  expect(says('Round 1 of 2, 2 bots')).toBe(true);
  expect(says('The bot with the most credits after round 2 wins.')).toBe(true);
});

describe('who is winning', () => {
  test.each<[string, readonly Body[]]>([
    ['Bot 2 is winning with 100 credits.', [started(), charged(1, 1, 1)]],
    ['Bot 1 is winning with 1 credit.', [started(2, 9, 1), charged(1, 2, 1)]],
    ['Bot 1 and Bot 2 share the lead with 100 credits.', [started()]],
    ['Bot 1, Bot 2 and Bot 3 share the lead with 100 credits.', [started(3)]],
    [
      'Bot 2 is winning with 40 credits.',
      [started(), charged(1, 2, 60), charged(1, 1, 10), bankrupted(1, 1)],
    ],
    [
      'Nobody is winning: every bot is bankrupt.',
      [started(), bankrupted(1, 1), bankrupted(1, 2)],
    ],
  ])('says "%s"', async (text, bodies) => {
    await showMatch(bodies);

    expect(says(text)).toBe(true);
  });

  test('announces the winner only when the result is confirmed', async () => {
    await showMatch(SHORT_MATCH);
    expect(says(UNCONFIRMED)).toBe(true);
    expect(summary().textContent).not.toContain('won with');

    await browser.end(1000);

    expect(says('Bot 1 won with 114 credits.')).toBe(true);
    expect(says(UNCONFIRMED)).toBe(false);
  });

  test.each<[string, readonly number[]]>([
    ['Bot 1 and Bot 2 share the win with 100 credits.', [1, 2]],
    ['Nobody won the match.', []],
  ])('says "%s" after the confirmation', async (text, winners) => {
    await showMatch([started(), ended(1, winners)]);

    await browser.end(1000);

    expect(says(text)).toBe(true);
  });

  test('takes the winner from the end of the match, not from the lead', async () => {
    await showMatch([started(), charged(1, 1, 1), ended(1, [1])]);

    await browser.end(1000);

    expect(says('Bot 1 won with 99 credits.')).toBe(true);
  });

  test('keeps the lead when the log is complete without an end', async () => {
    await showMatch([started(), charged(1, 1, 1)]);

    await browser.end(1000);

    expect(says('Bot 2 is winning with 100 credits.')).toBe(true);
  });

  test('shows a finished match with its winner', async () => {
    browser.api.route = ({ url }) =>
      url.includes('/events')
        ? new Response(LINES.join('\n') + '\n')
        : statusRoute('FINISHED')({ url, signal: undefined });

    await show();
    await browser.settle();
    await browser.paint();

    expect(says('Bot 1 won with 114 credits.')).toBe(true);
    expect(browser.sockets).toEqual([]);
  });

  test('names neither leader nor winner of a void match', async () => {
    await showMatch(SHORT_MATCH);

    await browser.end(4409);

    expect(says('This match has no result.')).toBe(true);
    expect(summary().textContent).not.toMatch(/winning|won|lead/);
    expect(within(summary()).queryByText(/wins\.$/)).toBeNull();
    expect(rows(STANDINGS)).toHaveLength(2);
  });

  test.each([
    [4404, 'There is no match at this address.'],
    [4400, 'There is no match at this address.'],
    [4409, 'This match has no result.'],
  ])('shows the close code %i as "%s"', async (code, text) => {
    await show();

    await browser.end(code);

    expect(summary().textContent).toBe(text);
  });

  test('says that the events cannot be read', async () => {
    await showMatch([started()]);

    await browser.send(['not json']);

    expect(says('The events of this match cannot be read.')).toBe(true);
  });
});

test('keeps the tables when the arena cannot be shown', async () => {
  // jsdom answers no media query and has no WebGL, so the arena fails here.
  vi.spyOn(console, 'error').mockImplementation(() => undefined);
  await showMatch(SHORT_MATCH);
  await act(() => vi.dynamicImportSettled());

  expect(
    screen.getByText(
      'The 3D arena cannot be shown here. The tables show the whole match.',
    ),
  ).toBeTruthy();
  expect(rows(STANDINGS)).toHaveLength(2);
  expect(table(JOBS)).toBeTruthy();
  expect(table(ROUNDS)).toBeTruthy();
});

describe('standings', () => {
  test('rank by credits, then seat, and show who is bankrupt', async () => {
    await showMatch([started(3), charged(1, 1, 10), bankrupted(1, 1)]);

    expect(rows(STANDINGS)).toEqual([
      ['Bot 2', '100', 'In play'],
      ['Bot 3', '100', 'In play'],
      ['Bot 1', '90', 'Bankrupt'],
    ]);
  });

  test('give eight bots eight names and eight marks', async () => {
    await showMatch([started(8)]);

    const headers = within(table(STANDINGS)).getAllByRole('rowheader');
    const marks = headers.map((header) =>
      header.querySelector('path')?.getAttribute('d'),
    );

    expect(headers.map((header) => header.textContent)).toEqual(
      [1, 2, 3, 4, 5, 6, 7, 8].map((seat) => `Bot ${String(seat)}`),
    );
    expect(new Set(marks.filter(Boolean)).size).toBe(8);
    expect(
      new Set(
        headers.map((header) =>
          header.querySelector('path')?.getAttribute('class'),
        ),
      ).size,
    ).toBe(8);
  });
});

test('shows each job with the progress of each bot, newest first', async () => {
  await showMatch([
    started(3),
    arrived(1, 1, 2, 5, 20),
    bankrupted(1, 3),
    arrived(1, 2, 3, 6, 30),
    completed(1, 1, 1),
    missed(1, 2, 1),
    bid(1, 1, 2, 4),
    won(1, 1, 2, 4, 1),
  ]);

  expect(rows(JOBS)).toEqual([
    ['2', '3', '6', '30', '1 of 3, open', '0 of 3, open', '-'],
    [
      '1',
      '2',
      '5',
      '20',
      '0 of 2, completed',
      '0 of 2, missed',
      '0 of 2, given up, bankrupt',
    ],
  ]);
});

test('shows the price, bids and failures of each round, newest first', async () => {
  await showMatch([
    started(5),
    arrived(1, 1),
    bid(1, 1, 1, 9),
    bid(1, 1, 1, 2),
    failed(1, 2, 'INVALID_OUTPUT'),
    failed(1, 3, 'EXCEPTION'),
    failed(1, 4, 'LIMIT_EXCEEDED'),
    cleared(1, 2),
    won(1, 1, 1, 9, 2),
    lost(1, 1, 1, 2),
    bid(2, 5, 1, 7),
  ]);

  expect(rows(ROUNDS)).toEqual([
    ['2', '-', '-', '-', '-', '-', 'Job 1 at 7'],
    [
      '1',
      '2',
      'Job 1 at 9: won, paid 2Job 1 at 2: lost',
      'No bid: invalid output',
      'No bid: the strategy failed',
      'No bid: limit exceeded',
      '-',
    ],
  ]);
  expect(within(table(ROUNDS)).getAllByRole('listitem')).toHaveLength(3);
});

test('names both charts, each with one axis and the credit lines of all bots', async () => {
  await showMatch(SHORT_MATCH);

  const creditChart = screen.getByRole('img', { name: 'Credits per round' });
  const priceChart = screen.getByRole('img', {
    name: 'Clearing price per round',
  });
  const points = (chart: HTMLElement) =>
    [...chart.querySelectorAll('polyline')].map(
      (line) => line.getAttribute('points')?.split(' ').length,
    );

  expect(creditChart.querySelectorAll('line.axis')).toHaveLength(1);
  expect(priceChart.querySelectorAll('line.axis')).toHaveLength(1);
  expect(points(creditChart)).toEqual([3, 3]);
  expect(points(priceChart)).toEqual([2]);
});

describe('what the charts draw', () => {
  /** The credits of the two bots differ from round 1 on: 100, 90, 90, 70 and 100, 100, 40, 40. */
  const DIVERGING: readonly Body[] = [
    started(2, 3),
    charged(1, 1, 10),
    cleared(1, 4),
    charged(2, 2, 60),
    cleared(2, 8),
    charged(3, 1, 20),
    cleared(3, 2),
  ];
  const chart = (name: string) => screen.getByRole('img', { name });
  const number = (element: Element, name: string) =>
    Number(element.getAttribute(name));
  const polylines = (name: string) => [
    ...chart(name).querySelectorAll('polyline'),
  ];
  const coordinates = (line: Element) =>
    (line.getAttribute('points') ?? '')
      .split(' ')
      .map((point) => point.split(',').map(Number) as [number, number]);

  /** Maps a coordinate back to the number of its axis, from the first and last tick. */
  function scaleOf(
    ticks: readonly Element[],
    position: (tick: Element) => number,
  ) {
    const [first, last] = [ticks.at(0), ticks.at(-1)];
    if (!first || !last) throw new Error('the axis has no ticks');
    const perUnit =
      (position(last) - position(first)) /
      (Number(last.textContent) - Number(first.textContent));
    return (coordinate: number) =>
      Number(
        (
          Number(first.textContent) +
          (coordinate - position(first)) / perUnit
        ).toFixed(6),
      );
  }

  /** The [round, value] pairs of each line, as read from the axes of the chart. */
  function drawn(name: string) {
    const texts = [...chart(name).querySelectorAll('text')];
    const round = scaleOf(
      texts.filter(
        (text) =>
          text.getAttribute('text-anchor') === 'middle' &&
          text.textContent !== 'Round',
      ),
      (tick) => number(tick, 'x'),
    );
    // A tick label of the value axis stands 4 below its grid line.
    const value = scaleOf(
      texts.filter((text) => text.getAttribute('text-anchor') === 'end'),
      (tick) => number(tick, 'y') - 4,
    );
    return polylines(name).map((line) =>
      coordinates(line).map(([x, y]) => [round(x), value(y)]),
    );
  }

  const endLabels = () => [
    ...chart('Credits per round').querySelectorAll('text.end-label'),
  ];

  test('draws the credits of each bot after each round', async () => {
    await showMatch(DIVERGING);

    expect(drawn('Credits per round')).toEqual([
      [
        [0, 100],
        [1, 90],
        [2, 90],
        [3, 70],
      ],
      [
        [0, 100],
        [1, 100],
        [2, 40],
        [3, 40],
      ],
    ]);
  });

  test('draws the clearing price of each round', async () => {
    await showMatch(DIVERGING);

    expect(drawn('Clearing price per round')).toEqual([
      [
        [1, 4],
        [2, 8],
        [3, 2],
      ],
    ]);
  });

  test('puts the mark and the name of each bot at the end of its line', async () => {
    await showMatch(DIVERGING);

    const labels = endLabels();
    expect(labels.map((label) => label.textContent)).toEqual([
      'Bot 1',
      'Bot 2',
    ]);
    polylines('Credits per round').forEach((line, index) => {
      const [x, y] = coordinates(line).at(-1) ?? [NaN, NaN];
      const mark = line.parentElement?.querySelector('g[transform]');
      const label = labels[index] as Element;

      expect(mark?.getAttribute('transform')).toBe(
        `translate(${String(x)} ${String(y)})`,
      );
      expect(number(label, 'x') - x).toBeGreaterThan(0);
      expect(number(label, 'x') - x).toBeLessThan(16);
      // The baseline of a text stands 4 below the height it is centred on.
      expect(number(label, 'y') - 4).toBeCloseTo(y);
    });
  });

  test('keeps the names of bots with equal credits apart', async () => {
    await showMatch([started(2, 3), cleared(1, 4)]);

    const [first, second] = endLabels().map((label) => number(label, 'y'));

    expect(Math.abs((second ?? NaN) - (first ?? NaN))).toBeCloseTo(14);
  });

  test('names no line of the price chart', async () => {
    await showMatch(DIVERGING);

    const price = chart('Clearing price per round');

    expect(price.querySelector('text.end-label')).toBeNull();
    expect(price.querySelector('g[transform]')).toBeNull();
  });
});

test('scales the credit axis to whole round steps above the highest value', async () => {
  await showMatch([started(2, 4, 350)]);

  const chart = screen.getByRole('img', { name: 'Credits per round' });
  const labels = [...chart.querySelectorAll('text[text-anchor="end"]')].map(
    (label) => label.textContent,
  );

  expect(labels).toEqual(['0', '100', '200', '300', '400']);
});

describe('dropped connection', () => {
  const texts = () => document.body.textContent;

  test('keeps the known state, says so and resumes to the same page', async () => {
    const unbroken = await showMatch(SHORT_MATCH);
    const expected = unbroken.container.innerHTML;
    unbroken.unmount();
    const view = await showMatch(SHORT_MATCH.slice(0, 6));
    const known = rows(ROUNDS);

    await browser.end(1006);

    expect(says(LOST)).toBe(true);
    expect(says('Bot 1 and Bot 2 share the lead with 100 credits.')).toBe(true);
    expect(rows(ROUNDS)).toEqual(known);
    await browser.settle(500);
    expect(browser.socket().url).toMatch(/from=7$/);
    await browser.open();
    await browser.send(LINES.slice(4));
    expect(texts()).not.toContain(LOST);
    expect(view.container.innerHTML).toBe(expected);
  });

  test('says so once when no event has arrived', async () => {
    await show();

    await browser.end(1006);

    expect(summary().textContent).toBe(LOST);
  });
});

test('renders once per animation frame, however many events arrive', async () => {
  await show();
  await browser.open();
  const before = commits;

  act(() => {
    LINES.forEach((data) => browser.socket().onmessage?.({ data }));
  });

  expect(browser.frames.size).toBe(1);
  expect(commits).toBe(before);
  expect(says(WAITING)).toBe(true);
  await browser.paint();
  expect(commits).toBe(before + 1);
  expect(says(UNCONFIRMED)).toBe(true);
});

describe('unmount', () => {
  test('closes the socket and cancels the frame', async () => {
    const view = await show();
    act(() => browser.socket().onopen?.());
    expect(browser.frames.size).toBe(1);

    view.unmount();

    expect(browser.socket().closed).toBe(true);
    expect(browser.frames.size).toBe(0);
  });

  test('aborts the waiting request', async () => {
    browser.api.route = () => new Promise<Response>(() => undefined);
    const view = await show();

    view.unmount();

    expect(browser.requests[0]?.signal?.aborted).toBe(true);
  });

  test('cancels the retry timer', async () => {
    const view = await show();
    await browser.end(1006);

    view.unmount();
    await browser.settle(10_000);

    expect(browser.requests).toHaveLength(1);
  });
});

describe('raw error texts', () => {
  const RAW =
    'org.postgresql.util.PSQLException: Connection to db.internal:5432 refused';
  const page = () => document.body.innerHTML;

  test.each([
    ['an error body', () => new Response(RAW, { status: 503 })],
    ['a missing match', () => new Response(RAW, { status: 404 })],
    ['a failed request', () => Promise.reject(new TypeError(RAW))],
  ])('of %s never reach the page', async (_, route) => {
    browser.api.route = route;

    await show();
    await browser.settle();
    await browser.paint();

    expect(page()).not.toContain('PSQLException');
    expect(summary().textContent).toMatch(
      /^(The connection was lost\. Trying again\.|There is no match at this address\.)$/,
    );
  });

  test.each([1011, 4404, 4409, 1000])(
    'of a close reason with code %i never reach the page',
    async (code) => {
      await showMatch([started()]);

      await browser.end(code, RAW);

      expect(page()).not.toContain('PSQLException');
    },
  );

  test('of a broken line never reach the page', async () => {
    browser.api.route = statusRoute('RUNNING');
    await show();

    await browser.send([RAW]);

    expect(page()).not.toContain('PSQLException');
    expect(says('The events of this match cannot be read.')).toBe(true);
  });
});

describe('replay', () => {
  const HIDDEN_ARENA =
    'The 3D arena cannot be shown here. The tables show the whole match.';

  const slider = () =>
    screen.getByRole<HTMLInputElement>('slider', { name: 'Round' });
  const pressed = (name: string) =>
    screen.getByRole('button', { name }).getAttribute('aria-pressed') ===
    'true';
  const press = (name: string) => {
    fireEvent.click(screen.getByRole('button', { name }));
  };
  const choose = (round: number) => {
    fireEvent.change(slider(), { target: { value: String(round) } });
  };
  const inspector = () =>
    screen.getByRole('region', { name: 'Round inspector' }).textContent;

  function serveFinishedMatch(): void {
    browser.api.route = ({ url }) =>
      url.includes('/events')
        ? new Response(LINES.join('\n') + '\n')
        : statusRoute('FINISHED')({ url, signal: undefined });
  }

  async function showFinishedMatch() {
    serveFinishedMatch();
    const view = await show();
    await browser.settle();
    await browser.paint();
    return view;
  }

  /** Round 1 of a running match is closed, round 2 is open. */
  const LIVE: readonly Body[] = [started(), charged(1, 2, 5), charged(2, 2, 5)];

  async function nextRoundArrives() {
    const lines = toLines([...LIVE, charged(3, 2, 5)]);
    await browser.send(lines.slice(LIVE.length));
  }

  test('keeps the timeline and the inspector when the arena cannot be shown', async () => {
    // jsdom answers no media query and has no WebGL, so the arena fails here.
    vi.spyOn(console, 'error').mockImplementation(() => undefined);
    await showFinishedMatch();
    await act(() => vi.dynamicImportSettled());

    press('Pause');

    expect(screen.getByText(HIDDEN_ARENA)).toBeTruthy();
    expect(screen.getByRole('region', { name: 'Timeline' })).toBeTruthy();
    expect(inspector()).toContain('Round 1.');
  });

  test('plays a finished match by itself and stops after the last round', async () => {
    await showFinishedMatch();

    browser.playFor(2.3);
    expect(slider().value).toBe('2');
    expect(pressed('Forward')).toBe(true);

    browser.playFor(0.4);
    expect(pressed('Pause')).toBe(true);
    expect(inspector()).toContain('Round 2.');
    expect(browser.frames.size).toBe(0);
  });

  test('offers no round beyond the last closed one of a running match', async () => {
    await showMatch(LIVE);

    choose(5);

    expect(slider().value).toBe('1');
    expect(inspector()).toContain('Round 1.');
  });

  test('offers a round that closes while the playback is paused', async () => {
    await showMatch(LIVE);
    press('Pause');

    await nextRoundArrives();
    expect(slider().value).toBe('1');
    choose(2);

    expect(slider().value).toBe('2');
    expect(inspector()).toContain('Round 2.');
  });

  test('waits at the newest closed round and plays on when the next one closes', async () => {
    await showMatch(LIVE);
    browser.playFor(2);
    expect(slider().value).toBe('1');
    expect(browser.frames.size).toBe(0);

    await nextRoundArrives();
    browser.playFor(0.5);

    expect(slider().value).toBe('2');
    expect(pressed('Forward')).toBe(true);
  });

  test('stays on its round when paused at the live edge and the next one closes', async () => {
    await showMatch(LIVE);
    browser.playFor(2);
    press('Pause');

    await nextRoundArrives();

    expect(slider().value).toBe('1');
    expect(inspector()).toContain('Round 1.');
  });

  test('draws nothing again while the playhead moves inside a round', async () => {
    await showFinishedMatch();
    browser.playFor(0.1);
    const drawn = commits;

    browser.playFor(0.3);

    expect(commits).toBe(drawn);
  });

  test('does not draw the view again when the playhead reaches the next round', async () => {
    await showFinishedMatch();
    const drawn = headline.renders;

    browser.playFor(0.8);

    expect(slider().value).toBe('2');
    expect(headline.renders).toBe(drawn);
  });

  test('plays under the strict mode of React', async () => {
    serveFinishedMatch();
    render(
      <StrictMode>
        <MatchView matchId={MATCH_ID} />
      </StrictMode>,
    );
    await browser.settle();
    await browser.paint();

    browser.playFor(0.8);

    expect(slider().value).toBe('2');
  });

  test('asks for no further frame once the page is left', async () => {
    const view = await showFinishedMatch();
    expect(browser.frames.size).toBe(1);

    view.unmount();

    expect(browser.frames.size).toBe(0);
  });
});
