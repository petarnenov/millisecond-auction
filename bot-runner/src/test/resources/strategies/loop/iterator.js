export function decide(input) {
  const endless = { [Symbol.iterator]: () => ({ next: () => ({ done: false }) }) };
  for (const value of endless) {}
}
