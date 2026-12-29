import type { ArenaMatch, Bankruptcy, Effect } from './model/effects';
import type { Motion } from './model/layout';
import type { Rgb } from './model/tint';

/** What the arena shows, the same for every part of the scene. */
export interface Show {
  readonly match: ArenaMatch;
  readonly bankruptcies: readonly Bankruptcy[];
  readonly botCount: number;
  /** The seats that won, nothing while the match has not ended. */
  readonly winners: readonly number[] | null;
  /** By seat, the first seat first. */
  readonly colours: readonly Rgb[];
  readonly motion: Motion;
}

/** The playhead and its effects, renewed in every frame and read by every part. */
export interface Stage {
  readonly time: number;
  readonly effects: readonly Effect[];
}
