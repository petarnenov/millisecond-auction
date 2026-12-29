/** The sample of INTENT section 5, the same text as strategies/sample.js of the API. */
export const SAMPLE_STRATEGY = `export function decide({ round, credits, cores, jobs, lastClearingPrice, memory }) {
  const urgent = jobs
    .filter(job => job.deadline - round >= Math.ceil(job.remaining / cores))
    .sort((a, b) => a.deadline - b.deadline)[0];

  if (!urgent) return { bids: [], memory };

  const worthPerSlice = urgent.reward / urgent.remaining;
  const price = Math.floor(Math.min(credits, worthPerSlice * 0.8));
  return { bids: [{ jobId: urgent.id, price }], memory };
}
`;
