export function decide(input) {
  const memory = new Array(99000).fill(0).reduce(x => [x], []);
  return { bids: [], memory };
}
