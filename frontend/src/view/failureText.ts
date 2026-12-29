import type { DecisionFailure } from '../match/matchEvent';

export const FAILURE_TEXTS: Record<DecisionFailure, string> = {
  INVALID_OUTPUT: 'No bid: invalid output',
  EXCEPTION: 'No bid: the strategy failed',
  LIMIT_EXCEEDED: 'No bid: limit exceeded',
};
