export function decide({ round, jobs, memory }) {
  if (round === 2) throw new Error('failed on purpose');
  const turn = (memory ?? 0) + 1;
  return { bids: [{ jobId: jobs[0].id, price: turn }], memory: turn };
}
