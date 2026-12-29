import { useThree } from '@react-three/fiber';
import { useEffect, useRef } from 'react';
import { Vector2 } from 'three';
import { EffectComposer } from 'three/addons/postprocessing/EffectComposer.js';
import { OutputPass } from 'three/addons/postprocessing/OutputPass.js';
import { RenderPass } from 'three/addons/postprocessing/RenderPass.js';
import { UnrealBloomPass } from 'three/addons/postprocessing/UnrealBloomPass.js';
import { useArenaFrame } from './useArenaFrame';

const STRENGTH = 0.7;
const RADIUS = 0.35;
const THRESHOLD = 0.6;

/** Draws the frame through a bloom pass instead of directly. */
export function Bloom() {
  const gl = useThree((state) => state.gl);
  const scene = useThree((state) => state.scene);
  const camera = useThree((state) => state.camera);
  const size = useThree((state) => state.size);
  const pixelRatio = useThree((state) => state.viewport.dpr);
  const composerRef = useRef<EffectComposer>(null);

  useEffect(() => {
    const composer = new EffectComposer(gl);
    const passes = [
      new RenderPass(scene, camera),
      new UnrealBloomPass(new Vector2(), STRENGTH, RADIUS, THRESHOLD),
      new OutputPass(),
    ];
    for (const pass of passes) composer.addPass(pass);
    composerRef.current = composer;

    return () => {
      composerRef.current = null;
      for (const pass of passes) pass.dispose();
      composer.dispose();
    };
  }, [gl, scene, camera]);

  useEffect(() => {
    composerRef.current?.setPixelRatio(pixelRatio);
    composerRef.current?.setSize(size.width, size.height);
  }, [gl, scene, camera, size, pixelRatio]);

  useArenaFrame(() => {
    if (composerRef.current) composerRef.current.render();
    else gl.render(scene, camera);
  }, 1);

  return null;
}
