import { useEffect, useRef, type RefObject } from 'react';
import type { PlaybackClock } from '../replay/PlaybackClock';
import { effectsAt } from './model/effects';
import { cameraPlacement } from './model/layout';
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
  readonly clock: PlaybackClock;
  readonly stageRef: RefObject<Stage>;
  readonly onQuality: (level: QualityLevel) => void;
}

// Looks a little below the core, to leave room for the labels under the front glyphs.
const LOOK_AT_HEIGHT = -0.4;

/** Stages the effects at the time of the clock, points the camera and watches the frame rate, before anything is drawn. */
export function Playback(props: PlaybackProps) {
  const { show, clock, stageRef, onQuality } = props;
  const aspectRef = useRef(0);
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

    const time = clock.time();
    stageRef.current = {
      time,
      effects: effectsAt(show.match, time, show.motion),
    };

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
