// Bids at random. Every draw comes from the jobs and prices of the match, so the match seed decides it.
export function decide({ round, credits, cores, jobs, lastClearingPrice, memory }) {
  let state = memory ?? 1;
  const draw = limit => {
    state = (Math.imul(state, 1664525) + 1013904223) >>> 0;
    return Math.floor((state / 2 ** 32) * limit);
  };
  const newest = jobs.at(-1);
  state = (state ^ ((newest?.reward ?? 0) * 31 + (lastClearingPrice ?? 0))) >>> 0;

  const bids = [];
  let budget = credits;
  for (let turn = draw(cores + 1); turn > 0 && jobs.length > 0; turn--) {
    const job = jobs[draw(jobs.length)];
    const price = draw(Math.min(budget, 30) + 1);
    if (bids.filter(bid => bid.jobId === job.id).length < job.remaining) {
      bids.push({ jobId: job.id, price });
      budget -= price;
    }
  }
  return { bids, memory: state };
}
