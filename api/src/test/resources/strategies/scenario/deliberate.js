// Plans every slice from scratch over every set of open jobs: the better plan, at a high price.
export function decide({ round, credits, cores, jobs, memory }) {
  const open = jobs.map(job => ({ ...job })).sort((a, b) => a.deadline - b.deadline);
  const bids = [];
  let budget = credits;
  while (bids.length < cores) {
    const job = bestPlan(open, round, cores)[0];
    if (!job) break;
    const price = Math.floor((job.reward / job.remaining) * 0.8);
    if (price > budget) break;
    bids.push({ jobId: job.id, price });
    budget -= price;
    job.reward -= job.reward / job.remaining;
    job.remaining -= 1;
  }
  return { bids, memory };
}

function bestPlan(open, round, cores) {
  let best = [];
  let bestReward = 0;
  for (let set = 1; set < 2 ** open.length; set++) {
    const plan = open.filter((job, index) => set & (1 << index) && job.remaining > 0);
    const reward = plan.reduce((sum, job) => sum + job.reward, 0);
    if (reward > bestReward && isFeasible(plan, round, cores)) {
      best = plan;
      bestReward = reward;
    }
  }
  return best;
}

function isFeasible(plan, round, cores) {
  let slices = 0;
  return plan.every(job => {
    slices += job.remaining;
    return slices <= (job.deadline - round + 1) * cores;
  });
}
