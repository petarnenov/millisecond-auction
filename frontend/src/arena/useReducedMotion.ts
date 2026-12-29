import { useSyncExternalStore } from 'react';
import type { Motion } from './model/layout';

const QUERY = '(prefers-reduced-motion: reduce)';

function subscribe(onChange: () => void): () => void {
  const media = window.matchMedia(QUERY);
  media.addEventListener('change', onChange);
  return () => {
    media.removeEventListener('change', onChange);
  };
}

function currentMotion(): Motion {
  return window.matchMedia(QUERY).matches ? 'reduced' : 'full';
}

/** Follows the setting while the page is open. */
export function useReducedMotion(): Motion {
  return useSyncExternalStore(subscribe, currentMotion);
}
