import type * as Fiber from '@react-three/fiber';
import { act, cleanup, render, screen } from '@testing-library/react';
import {
  Children,
  isValidElement,
  useEffect,
  useRef,
  type ComponentType,
  type PropsWithChildren,
} from 'react';
import { PerspectiveCamera } from 'three';
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest';
import { emptyScene, type RoundRecord, type Scene } from '../match/scene';
import { ArenaPanel } from './ArenaPanel';
import { LabelAnchors } from './SeatLabels';
import { Playback } from './Playback';

/**
 * jsdom has no WebGL, so the canvas and its frame loop are faked at the border of the library. The
 * fake canvas keeps only the children that draw nothing.
 */
const fiber = vi.hoisted(() => ({
  realCanvas: false,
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
              (child.type === Playback || child.type === LabelAnchors),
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

const record = (
  round: number,
  credits: readonly number[],
  bankruptcies: readonly number[] = [],
): RoundRecord => ({
  round,
  clearingPrice: null,
  bids: [],
  failures: [],
  fees: [],
  bankruptcies,
  credits,
});

/** A running match: bot 2 goes bankrupt in round 1, and round 2 is still open. */
const RUNNING: Scene = {
  ...emptyScene(),
  format: { rounds: 10, startingCredits: 100 },
  round: 2,
  bots: [
    { seat: 1, credits: 80, bankrupt: false },
    { seat: 2, credits: 0, bankrupt: true },
  ],
  rounds: [record(1, [90, 0], [2]), record(2, [80, 0])],
};

let reducedMotion = false;
const motionListeners = new Set<() => void>();
let canvas: HTMLCanvasElement;
let camera: PerspectiveCamera;

function setReducedMotion(reduced: boolean): void {
  act(() => {
    reducedMotion = reduced;
    motionListeners.forEach((listener) => {
      listener();
    });
  });
}

/** Frames of the fake frame loop, all of the same length in seconds. */
function play(frames: number, delta = 0.1): void {
  for (let index = 0; index < frames; index += 1) {
    act(() => {
      fiber.frames.forEach((frame) => {
        frame.run(delta);
      });
    });
  }
}

const panel = (scene: Scene = RUNNING) => (
  <ArenaPanel scene={scene} codeHashes={CODE_HASHES} />
);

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
  fiber.realCanvas = false;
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
    await openArena();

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
    const rounds = [1, 2, 3, 4, 5, 6].map((round) => record(round, [90, 0]));

    view.rerender(panel({ ...RUNNING, rounds }));
    play(1);

    expect(caption()).toBe('The arena shows round 2 of 10.');
  });

  test('plays the last round when the match has ended', async () => {
    const view = await openArena();
    play(30);

    view.rerender(panel({ ...RUNNING, winners: [1] }));
    play(30);

    expect(caption()).toBe('The arena shows round 2 of 10.');
    expect(labels()).toEqual(['Bot 180 credits', 'Bot 2bankrupt']);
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
  view.rerender(panel({ ...RUNNING, winners: [1] }));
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

    render(<fresh.ArenaPanel scene={RUNNING} codeHashes={CODE_HASHES} />);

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
