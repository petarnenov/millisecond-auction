export function decide(input) {
  const again = () => Promise.resolve().then(again);
  again();
  return { bids: [] };
}
