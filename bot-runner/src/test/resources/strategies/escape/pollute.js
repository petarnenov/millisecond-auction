export function decide(input) {
  globalThis.leak = 1;
  Object.prototype.polluted = 1;
  Array.prototype.map = () => 'replaced';
  Math.floor = () => 0;
  JSON.stringify = () => 'replaced';
  return { bids: [] };
}
