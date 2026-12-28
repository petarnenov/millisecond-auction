export function decide(input) {
  const memory = {
    globals: Object.getOwnPropertyNames(globalThis).sort(),
    math: Object.getOwnPropertyNames(Math).sort(),
    arguments: globalThis.arguments,
  };
  return { bids: [], memory };
}
