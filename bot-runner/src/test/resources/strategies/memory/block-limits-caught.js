export function decide(input) {
  const memory = [];
  for (const request of [() => 'x'.repeat(65537), () => new Uint8Array(1000001)]) {
    try {
      request();
      memory.push('allowed');
    } catch (error) {
      memory.push(error.name);
    }
  }
  return { bids: [], memory };
}
