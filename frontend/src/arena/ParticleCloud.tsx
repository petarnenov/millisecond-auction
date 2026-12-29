import { useRef, useState, type RefObject } from 'react';
import {
  DynamicDrawUsage,
  Vector2,
  type BufferGeometry,
  type ShaderMaterial,
} from 'three';
import { CAMERA_FOV } from './model/layout';
import { createParticleBuffers, writeParticles } from './model/particles';
import { particleShader, setUniform } from './shaders';
import type { Show, Stage } from './stage';
import { useArenaFrame } from './useArenaFrame';

interface ParticleCloudProps {
  readonly show: Show;
  readonly stageRef: RefObject<Stage>;
  readonly share: number;
}

/** Comets, trails, bursts and sparks: one cloud of points with buffers made once. */
export function ParticleCloud({ show, stageRef, share }: ParticleCloudProps) {
  const geometryRef = useRef<BufferGeometry>(null);
  const materialRef = useRef<ShaderMaterial>(null);
  const bufferSizeRef = useRef(new Vector2());
  const [buffers] = useState(createParticleBuffers);
  const [shader] = useState(particleShader);

  useArenaFrame(({ gl }) => {
    const geometry = geometryRef.current;
    const material = materialRef.current;
    if (!geometry || !material) return;
    const { height } = gl.getDrawingBufferSize(bufferSizeRef.current);
    const halfAngle = (CAMERA_FOV * Math.PI) / 360;
    setUniform(material, 'pixelScale', height / (2 * Math.tan(halfAngle)));

    const { time, effects } = stageRef.current;
    const { botCount, motion, colours } = show;
    const scene = { botCount, motion, colours, time, share };
    geometry.setDrawRange(0, writeParticles(effects, scene, buffers));
    for (const attribute of Object.values(geometry.attributes)) {
      attribute.needsUpdate = true;
    }
  });

  return (
    <points frustumCulled={false}>
      <bufferGeometry ref={geometryRef} drawRange={{ start: 0, count: 0 }}>
        <bufferAttribute
          attach="attributes-position"
          args={[buffers.positions, 3]}
          usage={DynamicDrawUsage}
        />
        <bufferAttribute
          attach="attributes-tint"
          args={[buffers.tints, 3]}
          usage={DynamicDrawUsage}
        />
        <bufferAttribute
          attach="attributes-size"
          args={[buffers.sizes, 1]}
          usage={DynamicDrawUsage}
        />
      </bufferGeometry>
      <shaderMaterial ref={materialRef} args={[shader]} />
    </points>
  );
}
