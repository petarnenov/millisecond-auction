import { useFrame, type RenderCallback } from '@react-three/fiber';
import { useRef, useState } from 'react';

/**
 * A frame callback whose failure is thrown while rendering, where the error boundary of the panel
 * catches it. A priority above 0 takes over the drawing of the frame.
 */
export function useArenaFrame(callback: RenderCallback, priority = 0): void {
  const [failure, setFailure] = useState<Error>();
  const failed = useRef(false);
  if (failure) throw failure;

  useFrame((state, delta, frame) => {
    if (failed.current) return;
    try {
      callback(state, delta, frame);
    } catch (error) {
      failed.current = true;
      setFailure(new Error('The arena could not be drawn', { cause: error }));
    }
  }, priority);
}
