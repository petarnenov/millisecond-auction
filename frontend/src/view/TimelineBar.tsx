import { useMemo } from 'react';
import { markersOf, type Marker } from '../match/markers';
import { closedRoundCount, type Timeline } from '../match/timeline';
import type { PlaybackClock } from '../replay/PlaybackClock';
import type { Mode } from '../replay/playhead';
import { usePosition } from '../replay/usePlayback';
import { MarkerLanes } from './MarkerLanes';

const MARKER_NAMES: Record<Marker['kind'], string> = {
  closeAuction: 'close auction',
  leadChange: 'lead change',
  bankruptcy: 'bankruptcy',
};

interface Props {
  readonly timeline: Timeline;
  readonly rounds: number;
  readonly clock: PlaybackClock;
}

export function TimelineBar({ timeline, rounds, clock }: Props) {
  const { round, mode } = usePosition(clock, timeline);
  const markers = useMemo(() => markersOf(timeline.closed), [timeline.closed]);
  const chosen = Math.max(round, 1);

  return (
    <section className="timeline" aria-label="Timeline">
      <Controls mode={mode} clock={clock} />
      <input
        type="range"
        aria-label="Round"
        aria-valuetext={valueText(chosen, rounds, markers)}
        min={1}
        max={rounds}
        value={chosen}
        disabled={closedRoundCount(timeline) === 0}
        onChange={(event) => {
          clock.seek(Number(event.target.value));
        }}
      />
      <MarkerLanes markers={markers} rounds={rounds} />
    </section>
  );
}

function Controls({
  mode,
  clock,
}: {
  readonly mode: Mode;
  readonly clock: PlaybackClock;
}) {
  return (
    <div className="controls">
      <button
        type="button"
        aria-pressed={mode === 'backward'}
        onClick={() => {
          clock.play('backward');
        }}
      >
        Backward
      </button>
      <button
        type="button"
        aria-pressed={mode === 'paused'}
        onClick={() => {
          clock.pause();
        }}
      >
        Pause
      </button>
      <button
        type="button"
        aria-pressed={mode === 'forward'}
        onClick={() => {
          clock.play('forward');
        }}
      >
        Forward
      </button>
    </div>
  );
}

function valueText(
  round: number,
  rounds: number,
  markers: readonly Marker[],
): string {
  const kinds = new Set(
    markers.filter((marker) => marker.round === round).map(({ kind }) => kind),
  );
  return [
    `Round ${String(round)} of ${String(rounds)}`,
    ...Array.from(kinds, (kind) => MARKER_NAMES[kind]),
  ].join(', ');
}
