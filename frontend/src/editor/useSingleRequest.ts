import { useCallback, useEffect, useRef, useState } from 'react';

/** Runs one request at a time and drops an answer that arrives after unmount. */
export function useSingleRequest() {
  const [running, setRunning] = useState(false);
  // A second click can arrive before the button is drawn as disabled.
  const busy = useRef(false);
  const mounted = useRef(true);

  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
    };
  }, []);

  const run = useCallback(
    <T>(send: () => Promise<T>, onAnswer: (answer: T) => void) => {
      if (busy.current) return;
      busy.current = true;
      setRunning(true);
      void send().then((answer) => {
        if (!mounted.current) return;
        busy.current = false;
        setRunning(false);
        onAnswer(answer);
      });
    },
    [],
  );

  return { running, run };
}
