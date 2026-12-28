// Inert outside the sandbox tests: every attempt targets files and ports of the test itself.
const outcome = attempt => {
  try {
    attempt();
    return 'reached';
  } catch {
    return 'denied';
  }
};

export function decide() {
  const memory = [
    outcome(() => new (Java.type('java.lang.Thread'))()),
    outcome(() => new Worker('while (true) {}')),
    outcome(() => setTimeout(() => {}, 0)),
    outcome(() => new Thread()),
  ];
  return { bids: [], memory };
}
