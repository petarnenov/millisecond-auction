import { useRef, useState, type RefObject } from 'react';
import type { MeshBasicMaterial, ShaderMaterial } from 'three';
import { coreFlash } from './model/effects';
import { CORE_RADIUS } from './model/layout';
import { coreColour, tintWeights, type Rgb } from './model/tint';
import { haloShader, setColourUniform } from './shaders';
import type { Show, Stage } from './stage';
import { useArenaFrame } from './useArenaFrame';

const REST_COLOUR: Rgb = [0.12, 0.22, 0.5];
const FLASH_GAIN = 3;

interface CoreProps {
  readonly show: Show;
  readonly stageRef: RefObject<Stage>;
}

/** The CPU: constant at rest, flashing with a shockwave, or tinted by the last winners. */
export function Core({ show, stageRef }: CoreProps) {
  const bodyRef = useRef<MeshBasicMaterial>(null);
  const haloRef = useRef<ShaderMaterial>(null);
  const [halo] = useState(haloShader);

  useArenaFrame(() => {
    const colour = currentColour(show, stageRef.current);
    bodyRef.current?.color.setRGB(...colour);
    if (haloRef.current) setColourUniform(haloRef.current, colour);
  });

  return (
    <group>
      <mesh>
        <sphereGeometry args={[CORE_RADIUS * 0.8, 48, 32]} />
        <meshBasicMaterial ref={bodyRef} />
      </mesh>
      <mesh>
        <icosahedronGeometry args={[CORE_RADIUS, 1]} />
        <meshBasicMaterial color="#3a5a8c" wireframe />
      </mesh>
      <mesh>
        <sphereGeometry args={[CORE_RADIUS * 1.8, 48, 32]} />
        <shaderMaterial ref={haloRef} args={[halo]} />
      </mesh>
    </group>
  );
}

function currentColour(
  { match, botCount, colours, motion }: Show,
  { time, effects }: Stage,
): [number, number, number] {
  const reduced = motion === 'reduced';
  const weights = reduced ? tintWeights(match.rounds, time, botCount) : [];
  const [red, green, blue] = coreColour(weights, colours, REST_COLOUR);
  const gain = 1 + FLASH_GAIN * coreFlash(effects);
  return [red * gain, green * gain, blue * gain];
}
