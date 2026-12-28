export function decide(input) {
  const values = [];
  for (let k = 0; k < 300; k++) values.push((k * 7919) % 101);
  values.sort((a, b) => a - b);
  const byIndex = new Map(values.map((value, index) => [index, value]));
  let total = 0;
  for (const [index, value] of byIndex) total += index * value;
  return { bids: [{ jobId: 1, price: total % 50 }], memory: { total } };
}
