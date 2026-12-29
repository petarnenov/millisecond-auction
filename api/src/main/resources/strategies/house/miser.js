// Never pays more than half of what a slice is worth.
export function decide({ round, credits, cores, jobs, lastClearingPrice, memory }) {
  const job = jobs
    .filter(job => (job.deadline - round + 1) * cores >= job.remaining)
    .sort((a, b) => a.remaining - b.remaining)[0];
  if (!job) return { bids: [], memory };

  const ceiling = Math.floor(job.reward / job.remaining / 2);
  const price = Math.min(credits, ceiling, (lastClearingPrice ?? 0) + 1);
  return { bids: [{ jobId: job.id, price }], memory };
}
