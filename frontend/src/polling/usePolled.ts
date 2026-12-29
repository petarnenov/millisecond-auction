import { useEffect, useEffectEvent, useState } from 'react';
import type { Reply } from '../api/http';

type Answered<T, Outcome extends string> = Exclude<
  Reply<T, Outcome>,
  { readonly kind: 'unavailable' }
>;

export interface Polling<T, Outcome extends string> {
  readonly load: (signal: AbortSignal) => Promise<Reply<T, Outcome>>;
  /** The wait between an answer and the next request. */
  readonly delayMs: number;
  readonly isFinal: (reply: Reply<T, Outcome>) => boolean;
}

export interface Polled<T, Outcome extends string> {
  /** The newest usable answer, also while later requests fail. */
  readonly answer: Answered<T, Outcome> | undefined;
  /** Whether the newest request failed. */
  readonly failed: boolean;
}

/** Asks until an answer is final, and starts again under a new key. The answer is kept over it. */
export function usePolled<T, Outcome extends string = never>(
  key: string,
  { load, delayMs, isFinal }: Polling<T, Outcome>,
): Polled<T, Outcome> {
  const [polled, setPolled] = useState<Polled<T, Outcome>>({
    answer: undefined,
    failed: false,
  });
  const loadNow = useEffectEvent(load);
  const isFinalNow = useEffectEvent(isFinal);

  useEffect(() => {
    const abort = new AbortController();
    let timer: number | undefined;

    async function ask() {
      const reply = await loadNow(abort.signal);
      if (abort.signal.aborted) return;
      setPolled((before) => after(before, reply));
      if (!isFinalNow(reply)) {
        timer = window.setTimeout(() => void ask(), delayMs);
      }
    }
    void ask();

    return () => {
      abort.abort();
      window.clearTimeout(timer);
    };
  }, [key, delayMs]);

  return polled;
}

function after<T, Outcome extends string>(
  before: Polled<T, Outcome>,
  reply: Reply<T, Outcome>,
): Polled<T, Outcome> {
  return isAnswered(reply)
    ? { answer: reply, failed: false }
    : { answer: before.answer, failed: true };
}

function isAnswered<T, Outcome extends string>(
  reply: Reply<T, Outcome>,
): reply is Answered<T, Outcome> {
  return reply.kind !== 'unavailable';
}
