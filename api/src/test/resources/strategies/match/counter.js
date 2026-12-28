export function decide({ jobs, memory }) {
  const turn = (memory ?? 0) + 1;
  return { bids: [{ jobId: jobs[0].id, price: turn }], memory: turn };
}
