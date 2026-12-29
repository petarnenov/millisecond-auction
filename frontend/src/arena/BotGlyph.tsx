import {
  useLayoutEffect,
  useMemo,
  useRef,
  useState,
  type RefObject,
} from 'react';
import {
  Object3D,
  type Group,
  type InstancedMesh,
  type ShaderMaterial,
} from 'three';
import { glyphPresence, heatOf } from './model/effects';
import { GLYPH_COLUMNS, GLYPH_ROWS, glyphBlocks } from './model/glyph';
import {
  botAngle,
  GLYPH_HEIGHT,
  ORBIT_RADIUS,
  orbitPoint,
} from './model/layout';
import { glyphShader, setUniform } from './shaders';
import type { Show, Stage } from './stage';
import { useArenaFrame } from './useArenaFrame';

const CELL = 0.25;
const ROCK_ANGLE = 0.45;

interface BotGlyphProps {
  readonly seat: number;
  readonly codeHash: string;
  readonly show: Show;
  readonly stageRef: RefObject<Stage>;
}

/** The bot of a seat: blocks from the hash of its code, facing the camera. */
export function BotGlyph({ seat, codeHash, show, stageRef }: BotGlyphProps) {
  const groupRef = useRef<Group>(null);
  const meshRef = useRef<InstancedMesh>(null);
  const materialRef = useRef<ShaderMaterial>(null);
  const [material] = useState(() =>
    glyphShader(show.colours[seat - 1] ?? [1, 1, 1]),
  );
  const blocks = useMemo(() => glyphBlocks(codeHash), [codeHash]);
  const tones = useMemo(
    () => Float32Array.from(blocks, ({ tone }) => tone),
    [blocks],
  );

  useLayoutEffect(() => {
    const mesh = meshRef.current;
    if (!mesh) return;
    const cell = new Object3D();
    blocks.forEach(({ column, row, depth }, index) => {
      cell.position.set(
        (column - (GLYPH_COLUMNS - 1) / 2) * CELL,
        ((GLYPH_ROWS - 1) / 2 - row) * CELL,
        0,
      );
      cell.scale.set(CELL * 0.9, CELL * 0.9, CELL * 0.8 * depth);
      cell.updateMatrix();
      mesh.setMatrixAt(index, cell.matrix);
    });
    mesh.instanceMatrix.needsUpdate = true;
  }, [blocks]);

  useArenaFrame(({ camera, clock }) => {
    const group = groupRef.current;
    const shader = materialRef.current;
    if (!group || !shader) return;
    const { time, effects } = stageRef.current;
    const { botCount, motion } = show;
    const full = motion === 'full';

    const angle = botAngle(seat, { botCount, time, motion });
    const { x, z } = orbitPoint(angle, ORBIT_RADIUS);
    group.position.set(x, GLYPH_HEIGHT, z);
    group.quaternion.copy(camera.quaternion);
    if (full) {
      group.rotateY(Math.sin(clock.elapsedTime * 1.1 + seat) * ROCK_ANGLE);
    }

    const bankruptAt = show.bankruptcies.find(
      (each) => each.seat === seat,
    )?.time;
    const presence = glyphPresence(time, bankruptAt);
    group.visible = presence > 0;
    // With reduced motion a bankrupt bot fades where it stands instead of imploding.
    group.scale.setScalar(full ? presence : 1);
    setUniform(shader, 'opacity', full ? 1 : presence);
    setUniform(shader, 'heat', heatOf(effects, seat));
    setUniform(shader, 'wobble', full ? 1 : 0);
    setUniform(shader, 'time', clock.elapsedTime);
  });

  return (
    <group ref={groupRef}>
      <instancedMesh
        key={codeHash}
        ref={meshRef}
        args={[undefined, undefined, blocks.length]}
      >
        <boxGeometry>
          <instancedBufferAttribute
            attach="attributes-tone"
            args={[tones, 1]}
          />
        </boxGeometry>
        <shaderMaterial ref={materialRef} args={[material]} />
      </instancedMesh>
    </group>
  );
}
