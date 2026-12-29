import { useRef, useState, type RefObject } from 'react';
import type { Mesh, ShaderMaterial } from 'three';
import type { Effect } from './model/effects';
import { CORE_RADIUS, ORBIT_RADIUS } from './model/layout';
import { setColourUniform, setUniform, shockwaveShader } from './shaders';
import type { Show, Stage } from './stage';
import { useArenaFrame } from './useArenaFrame';

const MAX_RINGS = 32;
const WIDEST_RADIUS = ORBIT_RADIUS + 0.8;

interface ShockwavesProps {
  readonly show: Show;
  readonly stageRef: RefObject<Stage>;
}

/** A ring in the colour of the winner for every shockwave, from a fixed pool of meshes. */
export function Shockwaves({ show, stageRef }: ShockwavesProps) {
  const meshesRef = useRef<(Mesh<never, ShaderMaterial> | null)[]>([]);
  const [shaders] = useState(() =>
    Array.from({ length: MAX_RINGS }, shockwaveShader),
  );

  useArenaFrame(() => {
    const waves = stageRef.current.effects.filter(
      ({ kind }) => kind === 'shockwave',
    );
    meshesRef.current.forEach((mesh, index) => {
      if (mesh) drawRing(mesh, waves[index], show);
    });
  });

  return (
    <group>
      {shaders.map((shader, index) => (
        <mesh
          // The pool never changes, so the index names a ring.
          key={index}
          ref={(mesh: Mesh<never, ShaderMaterial> | null) => {
            meshesRef.current[index] = mesh;
          }}
          rotation-x={-Math.PI / 2}
          visible={false}
        >
          <ringGeometry args={[0.7, 1, 96]} />
          <shaderMaterial args={[shader]} />
        </mesh>
      ))}
    </group>
  );
}

function drawRing(
  mesh: Mesh<never, ShaderMaterial>,
  wave: Effect | undefined,
  { colours }: Show,
): void {
  mesh.visible = wave !== undefined;
  if (!wave) return;
  const spread = 1 - (1 - wave.progress) ** 2;
  // Winners of one round start together; a small lag keeps their rings apart.
  const lag = ((wave.bid ?? 0) % 4) * 0.12;
  mesh.scale.setScalar(
    CORE_RADIUS + (WIDEST_RADIUS - CORE_RADIUS) * spread - lag,
  );
  setColourUniform(mesh.material, colours[wave.seat - 1] ?? [1, 1, 1]);
  setUniform(
    mesh.material,
    'opacity',
    (1 - wave.progress) * (0.35 + 0.65 * wave.strength),
  );
}
