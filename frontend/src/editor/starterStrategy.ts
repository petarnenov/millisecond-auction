import { SAMPLE_STRATEGY } from './sampleStrategy';
import type { Draft } from './strategyDraft';

/** The sample under the comment that connects decide() to its types in DECIDE_TYPES. */
export const STARTER_STRATEGY = `/**
 * @param {DecideInput} input
 * @returns {Decision}
 */
${SAMPLE_STRATEGY}`;

/** An untouched sample without the comment gives way to the starter; code of the author never does. */
export function openingDraft(stored: Draft | undefined): Draft {
  if (!stored) return { name: '', code: STARTER_STRATEGY };
  const isUntouchedSample = stored.code === SAMPLE_STRATEGY && !stored.saved;
  return isUntouchedSample ? { ...stored, code: STARTER_STRATEGY } : stored;
}
