import { useThree } from '@react-three/fiber';
import { useEffect, useState } from 'react';

/**
 * Throws once the browser takes the WebGL context away. The listener goes with the scene, before
 * the canvas forces the loss of its context on unmount.
 */
export function useContextLoss(): void {
  const canvas = useThree((state) => state.gl.domElement);
  const [lost, setLost] = useState(false);

  useEffect(() => {
    const fail = () => {
      setLost(true);
    };
    canvas.addEventListener('webglcontextlost', fail);
    return () => {
      canvas.removeEventListener('webglcontextlost', fail);
    };
  }, [canvas]);

  if (lost) throw new Error('The WebGL context was lost');
}
