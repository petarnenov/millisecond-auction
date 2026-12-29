// Wants everything: pays almost full worth for as many slices as it can afford.
export function decide({ round, credits, cores, jobs, memory }) {
  const bids = [];
  let budget = credits;
  const feasible = jobs
    .filter(job => (job.deadline - round + 1) * cores >= job.remaining)
    .sort((a, b) => b.reward / b.remaining - a.reward / a.remaining);
  for (const job of feasible) {
    const price = Math.floor((job.reward / job.remaining) * 0.9);
    for (let slice = 0; slice < job.remaining && bids.length < cores; slice++) {
      if (price > budget) return { bids, memory };
      bids.push({ jobId: job.id, price });
      budget -= price;
    }
  }
  return { bids, memory };
}
