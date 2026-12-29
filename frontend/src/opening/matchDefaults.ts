// Provisional: INTENT section 14 leaves the level of the thinking fee open, so none is charged.
export const NO_THINKING_FEE = { credits: 0, instructions: 1 };

export function randomSeed(): number {
  return Math.round((Math.random() * 2 - 1) * Number.MAX_SAFE_INTEGER);
}
