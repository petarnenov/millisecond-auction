export function decide(input) {
  const memory = [];
  import('MODULE_PATH').then(
    () => memory.push('loaded'),
    () => memory.push('refused'),
  );
  return { bids: [], memory };
}
