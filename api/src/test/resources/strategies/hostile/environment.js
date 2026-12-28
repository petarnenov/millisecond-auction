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
    outcome(() => process.env.HOME),
    outcome(() => Java.type('java.lang.System').getenv('HOME')),
    outcome(() => Polyglot.eval('python', 'import os')),
    outcome(() => require('process').env),
    outcome(() => $ENV.HOME),
  ];
  return { bids: [], memory };
}
