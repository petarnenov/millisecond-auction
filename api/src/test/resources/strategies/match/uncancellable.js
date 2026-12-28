export function decide() {
  // A built-in that runs no statement and cannot be cancelled.
  Array.prototype.indexOf.call({ length: 2 ** 53 - 1 }, 1);
  return { bids: [] };
}
