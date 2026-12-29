import { useRef, type RefObject } from 'react';
import type { Group, MeshBasicMaterial } from 'three';
import { glyphPresence, type Bankruptcy } from './model/effects';
import { botAngle, ORBIT_RADIUS, orbitPoint } from './model/layout';
import type { Show, Stage } from './stage';
import { useArenaFrame } from './useArenaFrame';

interface OrbitProps {
  readonly show: Show;
  readonly stageRef: RefObject<Stage>;
}

/** The ring of the bots, with a dark scar where one went bankrupt. */
export function Orbit({ show, stageRef }: OrbitProps) {
  return (
    <group>
      <mesh rotation-x={-Math.PI / 2}>
        <ringGeometry
          args={[ORBIT_RADIUS - 0.015, ORBIT_RADIUS + 0.015, 128]}
        />
        <meshBasicMaterial color="#4b6ea8" />
      </mesh>
      {show.bankruptcies.map((bankruptcy) => (
        <Scar
          key={bankruptcy.seat}
          bankruptcy={bankruptcy}
          show={show}
          stageRef={stageRef}
        />
      ))}
    </group>
  );
}

function Scar({
  bankruptcy,
  show,
  stageRef,
}: OrbitProps & { readonly bankruptcy: Bankruptcy }) {
  const groupRef = useRef<Group>(null);
  const holeRef = useRef<MeshBasicMaterial>(null);
  const rimRef = useRef<MeshBasicMaterial>(null);

  useArenaFrame(() => {
    const group = groupRef.current;
    if (!group || !holeRef.current || !rimRef.current) return;
    const { seat, time } = bankruptcy;
    const { botCount, motion } = show;
    const angle = botAngle(seat, { botCount, time, motion });
    const { x, z } = orbitPoint(angle, ORBIT_RADIUS);
    group.position.set(x, -0.05, z);

    const shown = 1 - glyphPresence(stageRef.current.time, time);
    group.visible = shown > 0;
    holeRef.current.opacity = shown;
    rimRef.current.opacity = shown;
  });

  return (
    <group ref={groupRef} visible={false}>
      <mesh rotation-x={-Math.PI / 2} position-y={0.01}>
        <circleGeometry args={[0.55, 32]} />
        <meshBasicMaterial ref={holeRef} color="#000000" transparent />
      </mesh>
      <mesh rotation-x={-Math.PI / 2} position-y={0.02}>
        <ringGeometry args={[0.5, 0.62, 32]} />
        <meshBasicMaterial ref={rimRef} color="#5c2b22" transparent />
      </mesh>
    </group>
  );
}
