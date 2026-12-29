import type * as Fiber from '@react-three/fiber';
import { act, cleanup, render, screen } from '@testing-library/react';
import {
  Children,
  isValidElement,
  useEffect,
  useMemo,
  useRef,
  type ComponentType,
  type PropsWithChildren,
} from 'react';
import { Color, PerspectiveCamera } from 'three';
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest';
import type { MatchEvent } from '../match/matchEvent';
import { appendEvent, emptyTimeline, type Timeline } from '../match/timeline';
import { PlaybackClock } from '../replay/PlaybackClock';
import { usePlayback } from '../replay/usePlayback';
import { ArenaPanel } from './ArenaPanel';
import { Core } from './Core';
import { coreColour, type Rgb } from './model/tint';
import { readPalette } from './palette';
import { LabelAnchors } from './SeatLabels';
import { Playback } from './Playback';

/**
 * jsdom has no WebGL, so the canvas and its frame loop are faked at the border of the library. The
 * fake canvas keeps only the children that draw nothing.
 */
const fiber = vi.hoisted(() => ({
  realCanvas: false,
  drawsCore: false,
  frames: new Set<{ run: (delta: number) => void }>(),
  state: null as object | null,
}));

vi.mock('@react-three/fiber', async (importOriginal) => {
  const real = await importOriginal<typeof Fiber>();
  const RealCanvas = real.Canvas as ComponentType<PropsWithChildren>;
  return {
    ...real,
    Canvas: (props: PropsWithChildren) =>
      fiber.realCanvas ? (
        <RealCanvas {...props} />
      ) : (
        <div>
          {Children.toArray(props.children).filter(
            (child) =>
              isValidElement(child) &&
              (child.type === Playback ||
                child.type === LabelAnchors ||
                (fiber.drawsCore && child.type === Core)),
          )}
        </div>
      ),
    useThree: (select: (state: unknown) => unknown) => select(fiber.state),
    useFrame: (callback: (state: unknown, delta: number) => void) => {
      const latest = useRef(callback);
      useEffect(() => {
        latest.current = callback;
      });
      useEffect(() => {
        const frame = {
          run: (delta: number) => {
            latest.current(fiber.state, delta);
          },
        };
        fiber.frames.add(frame);
        return () => {
          fiber.frames.delete(frame);
        };
      }, []);
    },
  };
});

const CANNOT_SHOW =
  'The 3D arena cannot be shown here. The tables show the whole match.';
const WAITS = 'The arena waits for the first round.';
const CODE_HASHES = ['1'.repeat(64), '2'.repeat(64)];

const MATCH_ID = '00000000-0000-0000-0000-000000000001';

type WithoutHeader<E> = E extends unknown
  ? Omit<E, 'match' | 'sequence'>
  : never;

type Body = WithoutHeader<MatchEvent>;

const timelineOf = (bodies: readonly Body[]): Timeline =>
  bodies
    .map((body, index) => ({ match: MATCH_ID, sequence: index + 1, ...body }))
    .reduce(appendEvent, emptyTimeline());

const started: Body = {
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

const charged = (round: number, bot: number, fee: number): Body => ({
  type: 'THINKING_FEE_CHARGED',
  round,
  bot,
  fee,
});

const cleared = (round: number): Body => ({
  type: 'CLEARING_PRICE_SET',
  round,
  price: 1,
});

/** Bot 2 goes bankrupt in round 1. */
const ROUND_1: readonly Body[] = [
  started,
  charged(1, 1, 10),
  charged(1, 2, 100),
  { type: 'BOT_BANKRUPT', round: 1, bot: 2 },
];

/** A running match: round 2 is still open. */
const RUNNING = [...ROUND_1, charged(2, 1, 10)];
const ENDED: readonly Body[] = [
  ...RUNNING,
  { type: 'MATCH_ENDED', round: 2, winners: [1] },
];

let reducedMotion = false;
const motionListeners = new Set<() => void>();
let canvas: HTMLCanvasElement;
let camera: PerspectiveCamera;
let pageClock: PlaybackClock;
let millis = 0;
let lastFrame = 0;
const clockFrames = new Map<number, () => void>();

function setReducedMotion(reduced: boolean): void {
  act(() => {
    reducedMotion = reduced;
    motionListeners.forEach((listener) => {
      listener();
    });
  });
}

/** Frames of the clock and of the fake frame loop, all of the same length in seconds. */
function play(frames: number, delta = 0.1): void {
  for (let index = 0; index < frames; index += 1) {
    act(() => {
      millis += delta * 1000;
      const due = [...clockFrames.values()];
      clockFrames.clear();
      due.forEach((callback) => {
        callback();
      });
      fiber.frames.forEach((frame) => {
        frame.run(delta);
      });
    });
  }
}

/** The panel on the clock of a page, as the match view wires them. */
function Page({ log }: { readonly log: readonly Body[] }) {
  const timeline = useMemo(() => timelineOf(log), [log]);
  const clock = usePlayback(timeline);
  useEffect(() => {
    pageClock = clock;
  }, [clock]);
  return (
    <ArenaPanel timeline={timeline} clock={clock} codeHashes={CODE_HASHES} />
  );
}

const panel = (log: readonly Body[] = RUNNING) => <Page log={log} />;

async function openArena() {
  const view = render(panel());
  await screen.findByRole('figure', { name: 'Arena' });
  return view;
}

const labels = () =>
  screen.getAllByRole('listitem').map((label) => label.textContent);
const caption = () => document.querySelector('figcaption')?.textContent;
const quality = () => screen.getByRole('figure').dataset.quality;
const firstLabelPlace = () =>
  screen.getAllByRole('listitem')[0]?.style.transform;

beforeEach(() => {
  millis = 0;
  clockFrames.clear();
  vi.spyOn(performance, 'now').mockImplementation(() => millis);
  vi.stubGlobal('requestAnimationFrame', (callback: () => void) => {
    clockFrames.set(++lastFrame, callback);
    return lastFrame;
  });
  vi.stubGlobal('cancelAnimationFrame', (frame: number) => {
    clockFrames.delete(frame);
  });
  fiber.realCanvas = false;
  fiber.drawsCore = false;
  fiber.frames.clear();
  canvas = document.createElement('canvas');
  camera = new PerspectiveCamera(45, 2);
  fiber.state = {
    gl: { domElement: canvas },
    camera,
    size: { width: 800, height: 400 },
  };
  reducedMotion = false;
  motionListeners.clear();
  vi.stubGlobal('matchMedia', () => ({
    get matches() {
      return reducedMotion;
    },
    addEventListener: (_: string, listener: () => void) =>
      motionListeners.add(listener),
    removeEventListener: (_: string, listener: () => void) =>
      motionListeners.delete(listener),
  }));
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe('labels and caption', () => {
  test('waits for the first round with the starting credits', async () => {
    render(panel([started, charged(1, 1, 10)]));
    await screen.findByRole('figure', { name: 'Arena' });

    expect(caption()).toBe(WAITS);
    expect(labels()).toEqual(['Bot 1100 credits', 'Bot 2100 credits']);
  });

  test('names the closed round it shows, and never the open one', async () => {
    await openArena();

    play(30);

    expect(caption()).toBe('The arena shows round 1 of 10.');
    expect(labels()).toEqual(['Bot 190 credits', 'Bot 2bankrupt']);
  });

  test('waits while the match runs, then goes on with the next round', async () => {
    const view = await openArena();
    play(30);
    const sixRounds = [
      ...ROUND_1,
      ...[2, 3, 4, 5, 6].map((round) => cleared(round)),
    ];

    view.rerender(panel(sixRounds));
    play(1);

    expect(caption()).toBe('The arena shows round 2 of 10.');
  });

  test('plays the last round when the match has ended', async () => {
    const view = await openArena();
    play(30);

    view.rerender(panel(ENDED));
    play(30);

    expect(caption()).toBe('The arena shows round 2 of 10.');
    expect(labels()).toEqual(['Bot 180 credits', 'Bot 2bankrupt']);
  });

  test('follows the clock back to an earlier round', async () => {
    const view = await openArena();
    view.rerender(panel(ENDED));
    play(12);
    expect(caption()).toBe('The arena shows round 2 of 10.');

    act(() => {
      pageClock.seek(1);
    });
    play(30);

    expect(caption()).toBe('The arena shows round 1 of 10.');
    expect(labels()).toEqual(['Bot 190 credits', 'Bot 2bankrupt']);
  });
});

describe('the colour of the core', () => {
  const REST: Rgb = [0.12, 0.22, 0.5];
  const atRest = () => coreColour([0, 0], readPalette(), REST);
  const ofWinner = () => coreColour([1, 0], readPalette(), REST);

  /** jsdom draws no material, so the elements get what the core writes to. */
  async function openCore(log: readonly Body[]) {
    vi.spyOn(console, 'error').mockImplementation(() => undefined);
    fiber.drawsCore = true;
    const view = render(panel(log));
    await screen.findByRole('figure', { name: 'Arena' });
    const body = new Color();
    const halo = new Color();
    Object.assign(view.container.querySelector('meshbasicmaterial') as object, {
      color: body,
    });
    Object.assign(view.container.querySelector('shadermaterial') as object, {
      uniforms: { colour: { value: halo } },
    });
    const colours = () => [body.toArray(), halo.toArray()];
    return { view, colours };
  }

  const both = (colour: Rgb) => [[...colour], [...colour]];

  test.each([false, true])(
    'is that of the winner after an ended match, reduced motion: %s',
    async (reduced) => {
      reducedMotion = reduced;
      const { colours } = await openCore(ENDED);

      play(2);
      expect(colours()).toEqual(both(atRest()));
      play(30);

      expect(colours()).toEqual(both(ofWinner()));
      expect(ofWinner()).not.toEqual(atRest());
    },
  );

  test('stays at rest while the match has not ended', async () => {
    const { colours } = await openCore(RUNNING);

    play(30);

    expect(colours()).toEqual(both(atRest()));
  });

  test('takes the colour when the end of the match arrives, and gives it back backwards', async () => {
    const { view, colours } = await openCore(RUNNING);
    play(30);

    view.rerender(panel(ENDED));
    play(30);
    expect(colours()).toEqual(both(ofWinner()));
    act(() => {
      pageClock.play('backward');
    });
    play(30);

    expect(colours()).toEqual(both(atRest()));
  });

  test('stays at rest after a match without a winner', async () => {
    const { colours } = await openCore([
      ...RUNNING,
      { type: 'MATCH_ENDED', round: 2, winners: [] },
    ]);

    play(30);

    expect(colours()).toEqual(both(atRest()));
  });
});

describe('quality', () => {
  test('drops after two seconds of slow frames', async () => {
    await openArena();

    play(100, 1 / 40);

    expect(quality()).toBe('reduced');
  });

  test('does not count the frame after the page was hidden', async () => {
    await openArena();

    for (let index = 0; index < 4; index += 1) {
      document.dispatchEvent(new Event('visibilitychange'));
      play(1, 5);
    }
    expect(quality()).toBe('full');

    play(2, 5);
    expect(quality()).toBe('reduced');
  });
});

test('follows reduced motion while the page is open', async () => {
  // The playhead of a running match waits, so the bots of an ended one are watched.
  const view = await openArena();
  view.rerender(panel(ENDED));
  const moves = () => {
    play(1);
    const before = firstLabelPlace();
    play(5);
    return firstLabelPlace() !== before;
  };

  expect(moves()).toBe(true);
  setReducedMotion(true);
  expect(moves()).toBe(false);
  setReducedMotion(false);
  expect(moves()).toBe(true);
});

describe('when the arena cannot be shown', () => {
  beforeEach(() => {
    // React and the boundary report what they catch.
    vi.spyOn(console, 'error').mockImplementation(() => undefined);
    vi.spyOn(console, 'warn').mockImplementation(() => undefined);
  });

  async function expectOnlyThePlainText(raw: string) {
    expect(await screen.findByText(CANNOT_SHOW)).toBeTruthy();
    expect(screen.queryByRole('figure')).toBeNull();
    expect(document.documentElement.innerHTML).not.toContain(raw);
    expect(document.documentElement.innerHTML).not.toContain(
      'The arena could not be drawn',
    );
  }

  test('because its code cannot be loaded', async () => {
    const raw =
      'Failed to fetch dynamically imported module: /assets/Arena-9f3c.js';
    vi.resetModules();
    vi.doMock('./Arena', () => {
      throw new TypeError(raw);
    });
    const fresh = await import('./ArenaPanel');

    render(
      <fresh.ArenaPanel
        timeline={timelineOf(RUNNING)}
        clock={new PlaybackClock()}
        codeHashes={CODE_HASHES}
      />,
    );

    await expectOnlyThePlainText(raw);
    vi.doUnmock('./Arena');
    vi.resetModules();
  });

  test('because the browser gives no WebGL context', async () => {
    fiber.realCanvas = true;
    vi.stubGlobal(
      'ResizeObserver',
      class {
        constructor(private readonly resized: () => void) {}
        observe() {
          this.resized();
        }
        unobserve() {}
        disconnect() {}
      },
    );
    vi.spyOn(Element.prototype, 'getBoundingClientRect').mockReturnValue(
      DOMRect.fromRect({ width: 400, height: 400 }),
    );
    vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue(null);

    render(panel());

    await expectOnlyThePlainText('WebGL context');
    expect(String(vi.mocked(console.error).mock.calls.flat())).toContain(
      'Error creating WebGL context',
    );
  });

  test('because the WebGL context is lost', async () => {
    await openArena();

    act(() => {
      canvas.dispatchEvent(new Event('webglcontextlost'));
    });

    await expectOnlyThePlainText('context lost');
  });

  test('because a frame cannot be drawn', async () => {
    const raw = "Cannot read properties of null (reading 'matrixWorld')";
    vi.spyOn(camera, 'lookAt').mockImplementation(() => {
      throw new TypeError(raw);
    });
    await openArena();

    play(3);

    await expectOnlyThePlainText(raw);
  });

  test('but not because it is taken off the page', async () => {
    const view = await openArena();
    play(3);

    view.unmount();
    canvas.dispatchEvent(new Event('webglcontextlost'));

    expect(document.body.textContent).toBe('');
    expect(console.error).not.toHaveBeenCalled();
    expect(fiber.frames.size).toBe(0);
    expect(motionListeners.size).toBe(0);
  });
});
