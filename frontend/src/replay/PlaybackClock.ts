import {
  advancePlayhead,
  initialPlayhead,
  isMoving,
  pause,
  play,
  resumeAt,
  roundAt,
  seek,
  type Direction,
  type Limits,
  type Mode,
  type Playhead,
} from './playhead';

export interface Position {
  /** The chosen round, or else the round in which the playhead stands; 0 while none is closed. */
  readonly round: number;
  /** The round in which the playhead stands. */
  readonly shownRound: number;
  readonly mode: Mode;
}

/** Holds the playhead and moves it once per animation frame while something moves. */
export class PlaybackClock {
  private playhead = initialPlayhead();
  private limits: Limits = { closed: 0, ended: false };
  private newestPosition: Position = {
    round: 0,
    shownRound: 0,
    mode: 'forward',
  };
  private publishedPosition = this.newestPosition;
  private frame: number | undefined;
  private running = false;
  private readonly listeners = new Set<() => void>();

  start(): void {
    this.running = true;
    this.wake();
  }

  dispose(): void {
    this.running = false;
    if (this.frame !== undefined) cancelAnimationFrame(this.frame);
    this.frame = undefined;
    this.listeners.clear();
  }

  /** Told when a round or the mode changes, not in every frame. */
  readonly subscribe = (listener: () => void): (() => void) => {
    this.listeners.add(listener);
    return () => {
      this.listeners.delete(listener);
    };
  };

  /**
   * Takes the closed rounds from the caller, so that a render with a newer timeline than the limits
   * of the clock needs no second render. Equal positions are the same object.
   */
  position(closed: number): Position {
    const { time, mode, seekRound } = this.playhead;
    const shownRound = roundAt(time, closed);
    const next = { round: seekRound ?? shownRound, shownRound, mode };
    if (!samePosition(next, this.newestPosition)) this.newestPosition = next;
    return this.newestPosition;
  }

  time(): number {
    return this.playhead.time;
  }

  setLimits(limits: Limits): void {
    this.limits = limits;
    this.change(this.playhead);
  }

  play(direction: Direction): void {
    this.change(play(this.playhead, direction));
  }

  pause(): void {
    this.change(pause(this.playhead));
  }

  /** No round beyond the closed ones can be chosen. */
  seek(round: number): void {
    const { closed } = this.limits;
    if (closed === 0) return;
    this.change(seek(this.playhead, Math.min(Math.max(round, 1), closed)));
  }

  private change(playhead: Playhead): void {
    this.playhead = playhead;
    this.wake();
    this.publish();
  }

  private wake(): void {
    if (!this.running || this.frame !== undefined) return;
    if (!isMoving(this.playhead, this.limits)) return;
    this.playhead = resumeAt(this.playhead, seconds());
    this.requestFrame();
  }

  private requestFrame(): void {
    this.frame = requestAnimationFrame(() => {
      this.frame = undefined;
      this.playhead = advancePlayhead(this.playhead, seconds(), this.limits);
      if (isMoving(this.playhead, this.limits)) this.requestFrame();
      this.publish();
    });
  }

  private publish(): void {
    const next = this.position(this.limits.closed);
    if (next === this.publishedPosition) return;
    this.publishedPosition = next;
    this.listeners.forEach((listener) => {
      listener();
    });
  }
}

function samePosition(one: Position, other: Position): boolean {
  return (
    one.round === other.round &&
    one.shownRound === other.shownRound &&
    one.mode === other.mode
  );
}

function seconds(): number {
  return performance.now() / 1000;
}
