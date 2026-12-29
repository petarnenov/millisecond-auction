import { useEffect, useRef, type RefObject } from 'react';
import { effectsAt } from './model/effects';
import { cameraPlacement } from './model/layout';
import {
  advancePlayhead,
  playheadLimit,
  shownRoundIndex,
} from './model/playback';
import {
  discardWindow,
  initialQuality,
  recordFrame,
  type QualityLevel,
} from './model/quality';
import type { Show, Stage } from './stage';
import { useArenaFrame } from './useArenaFrame';
import { useContextLoss } from './useContextLoss';

interface PlaybackProps {
  readonly show: Show;
  readonly ended: boolean;
  readonly stageRef: RefObject<Stage>;
  readonly onShownRound: (index: number | undefined) => void;
  readonly onQuality: (level: QualityLevel) => void;
}

// Looks a little below the core, to leave room for the labels under the front glyphs.
const LOOK_AT_HEIGHT = -0.4;

/** Moves the playhead, points the camera and watches the frame rate, before anything is drawn. */
export function Playback(props: PlaybackProps) {
  const { show, ended, stageRef, onShownRound, onQuality } = props;
  const aspectRef = useRef(0);
  const shownRef = useRef<number>(undefined);
  const qualityRef = useRef(initialQuality());
  const hiddenRef = useRef(false);
  useContextLoss();

  useEffect(() => {
    const markHidden = () => {
      hiddenRef.current = true;
    };
    document.addEventListener('visibilitychange', markHidden);
    return () => {
      document.removeEventListener('visibilitychange', markHidden);
    };
  }, []);

  useArenaFrame(({ camera, size }, delta) => {
    const aspect = size.width / size.height;
    if (aspect !== aspectRef.current) {
      aspectRef.current = aspect;
      const { y, z } = cameraPlacement(aspect);
      camera.position.set(0, y, z);
      camera.lookAt(0, LOOK_AT_HEIGHT, 0);
      camera.updateMatrixWorld();
    }

    const closed = show.match.rounds.length;
    const time = advancePlayhead(
      stageRef.current.time,
      delta,
      playheadLimit(closed, ended),
    );
    stageRef.current = {
      time,
      effects: effectsAt(show.match, time, show.motion),
    };

    const shown = shownRoundIndex(time, closed);
    if (shown !== shownRef.current) {
      shownRef.current = shown;
      onShownRound(shown);
    }

    const before = qualityRef.current;
    qualityRef.current = hiddenRef.current
      ? discardWindow(before)
      : recordFrame(before, delta);
    hiddenRef.current = false;
    if (qualityRef.current.level !== before.level) {
      onQuality(qualityRef.current.level);
    }
  }, -1);

  return null;
}
