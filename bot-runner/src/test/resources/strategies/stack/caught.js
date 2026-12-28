const nested = () => new Array(99000).fill(0).reduce(x => [x], []);

export function decide(input) {
  try {
    JSON.stringify(nested());
  } catch {}
  return { bids: [] };
}
