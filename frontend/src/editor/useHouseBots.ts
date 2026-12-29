import { useCallback, useEffect, useState } from 'react';
import { listHouseBots, type HouseBot } from '../api/strategyApi';
import { useSingleRequest } from './useSingleRequest';

/** Nothing while they load. An empty list counts as a failure, because no match can be made of it. */
export type HouseBots = readonly HouseBot[] | 'failed' | undefined;

export function useHouseBots() {
  const { run } = useSingleRequest();
  const [bots, setBots] = useState<HouseBots>();

  const load = useCallback(() => {
    run(listHouseBots, (reply) => {
      setBots(
        reply.kind === 'ok' && reply.value.length > 0 ? reply.value : 'failed',
      );
    });
  }, [run]);

  useEffect(load, [load]);

  const reload = useCallback(() => {
    setBots(undefined);
    load();
  }, [load]);

  return { bots, reload };
}
