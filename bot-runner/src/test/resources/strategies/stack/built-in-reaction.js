const nested = () => new Array(99000).fill(0).reduce(x => [x], []);

export function decide(input) {
  Promise.resolve(nested()).then(JSON.stringify);
  return { bids: [] };
}
