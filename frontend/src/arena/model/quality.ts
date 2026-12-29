export type QualityLevel = 'full' | 'reduced' | 'low';

export interface QualitySettings {
  readonly bloom: boolean;
  readonly particleShare: number;
  readonly maxPixelRatio: number;
}

export const QUALITY_SETTINGS: Readonly<Record<QualityLevel, QualitySettings>> =
  {
    full: { bloom: true, particleShare: 1, maxPixelRatio: 2 },
    reduced: { bloom: false, particleShare: 0.5, maxPixelRatio: 1.5 },
    low: { bloom: false, particleShare: 0.25, maxPixelRatio: 1 },
  };

export const WINDOW_SECONDS = 1;
export const LOWEST_GOOD_FRAMES_PER_SECOND = 50;
export const BAD_WINDOWS_TO_LOWER = 2;

const LOWER: Readonly<Record<QualityLevel, QualityLevel>> = {
  full: 'reduced',
  reduced: 'low',
  low: 'low',
};

export interface QualityState {
  readonly level: QualityLevel;
  readonly seconds: number;
  readonly frames: number;
  /** The bad windows in a row. */
  readonly badWindows: number;
}

export function initialQuality(): QualityState {
  return { level: 'full', seconds: 0, frames: 0, badWindows: 0 };
}

/** The level only ever falls, so that it cannot swing between two. */
export function recordFrame(
  state: QualityState,
  frameSeconds: number,
): QualityState {
  const seconds = state.seconds + frameSeconds;
  const frames = state.frames + 1;
  if (seconds < WINDOW_SECONDS) return { ...state, seconds, frames };

  const bad = frames / seconds < LOWEST_GOOD_FRAMES_PER_SECOND;
  const badWindows = bad ? state.badWindows + 1 : 0;
  const lower = badWindows >= BAD_WINDOWS_TO_LOWER;
  return {
    level: lower ? LOWER[state.level] : state.level,
    seconds: 0,
    frames: 0,
    badWindows: lower ? 0 : badWindows,
  };
}

/** Drops the current window, for one in which the page was hidden. */
export function discardWindow(state: QualityState): QualityState {
  return { ...state, seconds: 0, frames: 0 };
}
