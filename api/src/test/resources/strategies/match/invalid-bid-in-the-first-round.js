export function decide({ round, jobs, memory }) {
  const turn = (memory ?? 0) + 1;
  return { bids: [{ jobId: round === 1 ? 0 : jobs[0].id, price: turn }], memory: turn };
}
