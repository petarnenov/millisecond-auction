// Follows the market price: bids just above it, all on the one job that promises the most profit.
/**
 * @param {DecideInput} input
 * @returns {Decision}
 */
export function decide({
  round,
  credits,
  cores,
  jobs,
  lastClearingPrice,
  memory
}) {
  const market = lastClearingPrice ?? 1;

  const average =
    (memory?.average ?? market) * 0.5 +
    market * 0.5;

  const expected = Math.max(1, market, average);

  let best = null;
  let bestScore = 0;
  let bestPrice = 0;
  let bestQuantity = 0;

  for (const job of jobs) {
    const r = job.remaining;
    const time = Math.min(job.deadline, 500) - round + 1;

    if (r <= 0 || time <= 0 || r > time * cores) {
      continue;
    }

    const quantity = Math.min(r, cores);
    const urgency = r / (time * cores);

    const limit = Math.min(
      Math.floor(job.reward * 0.88 / r),
      Math.floor((job.reward - 1) / r),
      Math.floor((credits - 1) / r)
    );

    if (limit < 1) continue;

    const price = Math.min(
      limit,
      Math.ceil(
        expected +
        quantity * 0.1 +
        urgency * 1.5
      )
    );

    const estimatedCost = Math.min(
      expected,
      Math.max(1, price - 1)
    );

    const profit = job.reward - estimatedCost * r;

    if (profit <= 0) continue;

    let score =
      (profit / r) *
      (r <= cores ? 1.5 : 1) *
      (1 + urgency * 0.5);

    if (price < expected) {
      score *= Math.max(
        0.02,
        1 - (expected - price) * 0.4
      );
    }

    if (score > bestScore) {
      best = job;
      bestScore = score;
      bestPrice = price;
      bestQuantity = quantity;
    }
  }

  const bids = [];

  if (best) {
    for (let i = 0; i < bestQuantity; i++) {
      bids.push({
        jobId: best.id,
        price: bestPrice
      });
    }
  }

  return {
    bids,
    memory: { average }
  };
}
