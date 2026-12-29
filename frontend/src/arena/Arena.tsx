import { Canvas } from '@react-three/fiber';
import { useMemo, useRef, useState } from 'react';
import type { Scene } from '../match/scene';
import { closedRoundCount, type Timeline } from '../match/timeline';
import type { PlaybackClock } from '../replay/PlaybackClock';
import { usePosition } from '../replay/usePlayback';
import { Bloom } from './Bloom';
import { BotGlyph } from './BotGlyph';
import { Core } from './Core';
import { bankruptciesOf } from './model/effects';
import { CAMERA_FOV } from './model/layout';
import { QUALITY_SETTINGS, type QualityLevel } from './model/quality';
import { Orbit } from './Orbit';
import { readPalette } from './palette';
import { ParticleCloud } from './ParticleCloud';
import { Playback } from './Playback';
import { LabelAnchors, SeatLabels } from './SeatLabels';
import { Shockwaves } from './Shockwaves';
import type { Show, Stage } from './stage';
import { useReducedMotion } from './useReducedMotion';

export interface ArenaProps {
  readonly timeline: Timeline;
  readonly clock: PlaybackClock;
  /** By seat, the first seat first. */
  readonly codeHashes: readonly string[];
}

const BACKGROUND = '#05060a';

export function Arena({ timeline, clock, codeHashes }: ArenaProps) {
  const scene = timeline.newest;
  const show = useShow(timeline);
  const { shownRound } = usePosition(clock, timeline);
  const shownScene = timeline.closed[shownRound] ?? scene;
  const [quality, setQuality] = useState<QualityLevel>('full');
  const stageRef = useRef<Stage>({ time: 0, effects: [] });
  const labelsRef = useRef<(HTMLLIElement | null)[]>([]);
  const { bloom, particleShare, maxPixelRatio } = QUALITY_SETTINGS[quality];
  const parts = { show, stageRef };

  return (
    <figure className="arena" aria-label="Arena" data-quality={quality}>
      <figcaption>{captionOf(shownScene, shownRound)}</figcaption>
      <div className="arena-stage">
        <Canvas
          className="arena-canvas"
          aria-hidden="true"
          style={{ position: 'absolute' }}
          flat
          dpr={[1, maxPixelRatio]}
          camera={{ fov: CAMERA_FOV }}
        >
          <color attach="background" args={[BACKGROUND]} />
          <Playback {...parts} clock={clock} onQuality={setQuality} />
          <Core {...parts} />
          <Orbit {...parts} />
          <Shockwaves {...parts} />
          <ParticleCloud {...parts} share={particleShare} />
          {scene.bots.map(({ seat }) => {
            const codeHash = codeHashes[seat - 1];
            return (
              codeHash && (
                <BotGlyph
                  key={seat}
                  seat={seat}
                  codeHash={codeHash}
                  {...parts}
                />
              )
            );
          })}
          <LabelAnchors {...parts} elementsRef={labelsRef} />
          {bloom && show.motion === 'full' && <Bloom />}
        </Canvas>
        <SeatLabels standings={shownScene.bots} elementsRef={labelsRef} />
      </div>
    </figure>
  );
}

/** What may be played of the scene: its closed rounds, in the colours and motion of the page. */
function useShow(timeline: Timeline): Show {
  const motion = useReducedMotion();
  const [colours] = useState(readPalette);
  const closed = closedRoundCount(timeline);
  const { rounds, bots, format, winners } = timeline.newest;
  const startingCredits = format?.startingCredits ?? 0;
  const match = useMemo(
    () => ({ rounds: rounds.slice(0, closed), startingCredits }),
    [rounds, closed, startingCredits],
  );
  const bankruptcies = useMemo(() => bankruptciesOf(match.rounds), [match]);
  const botCount = bots.length;
  return { match, bankruptcies, botCount, winners, colours, motion };
}

function captionOf({ format, rounds }: Scene, shownRound: number): string {
  // A round without any event has no record, so the number is not the position.
  const record = shownRound === 0 ? undefined : rounds.at(-1);
  if (!record || !format) return 'The arena waits for the first round.';
  return `The arena shows round ${String(record.round)} of ${String(format.rounds)}.`;
}
