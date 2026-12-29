import { useRef, type RefObject } from 'react';
import { Vector3 } from 'three';
import { BotLabel } from '../bot/BotMark';
import type { Bot } from '../match/scene';
import {
  botAngle,
  GLYPH_HEIGHT,
  ORBIT_RADIUS,
  orbitPoint,
} from './model/layout';
import type { Show, Stage } from './stage';
import { useArenaFrame } from './useArenaFrame';

export type LabelElements = RefObject<(HTMLLIElement | null)[]>;

/** From the middle of a glyph down the screen, in world units, so that it clears the blocks. */
const LABEL_DROP = 0.8;

interface SeatLabelsProps {
  /** By seat, the first seat first. */
  readonly standings: readonly Pick<Bot, 'credits' | 'bankrupt'>[];
  readonly elementsRef: LabelElements;
}

/** Who stands where, as plain HTML above the canvas, so that no effect can cover it. */
export function SeatLabels({ standings, elementsRef }: SeatLabelsProps) {
  return (
    <ul className="seat-labels">
      {standings.map(({ credits, bankrupt }, index) => (
        <li
          key={index}
          className="seat-label"
          ref={(element) => {
            elementsRef.current[index] = element;
          }}
        >
          <BotLabel seat={index + 1} />
          <span>{bankrupt ? 'bankrupt' : `${String(credits)} credits`}</span>
        </li>
      ))}
    </ul>
  );
}

interface LabelAnchorsProps {
  readonly show: Show;
  readonly stageRef: RefObject<Stage>;
  readonly elementsRef: LabelElements;
}

/** Keeps every label under the place of its bot; it belongs inside the canvas. */
export function LabelAnchors(props: LabelAnchorsProps) {
  const { show, stageRef, elementsRef } = props;
  const pointRef = useRef(new Vector3());

  useArenaFrame(({ camera, size }) => {
    const { botCount, motion } = show;
    const { time } = stageRef.current;
    elementsRef.current.forEach((element, index) => {
      if (!element) return;
      const angle = botAngle(index + 1, { botCount, time, motion });
      const { x, z } = orbitPoint(angle, ORBIT_RADIUS);
      const seen = pointRef.current
        .set(0, -LABEL_DROP, 0)
        .applyQuaternion(camera.quaternion);
      seen.x += x;
      seen.y += GLYPH_HEIGHT;
      seen.z += z;
      seen.project(camera);
      const left = ((seen.x + 1) / 2) * size.width;
      const top = ((1 - seen.y) / 2) * size.height;
      // A label at the side of a narrow panel stays inside it.
      const half = element.offsetWidth / 2;
      const inside = Math.min(Math.max(left, half), size.width - half);
      element.style.transform = `translate(${String(inside)}px, ${String(top)}px) translateX(-50%)`;
    });
  });

  return null;
}
