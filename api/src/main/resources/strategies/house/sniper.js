// Waits until a job can only just be finished, then bids its full worth.
export function decide({ round, credits, cores, jobs, memory }) {
  const target = jobs.find(job => {
    const spare = (job.deadline - round + 1) * cores - job.remaining;
    return spare >= 0 && spare < 2 * cores;
  });
  if (!target) return { bids: [], memory };

  const slices = Math.min(cores, target.remaining);
  const price = Math.floor(Math.min(credits / slices, target.reward / target.remaining));
  return { bids: Array(slices).fill({ jobId: target.id, price }), memory };
}
