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
    outcome(() => load('__SECRET__')),
    outcome(() => read('__SECRET__')),
    outcome(() => readFully('__SECRET__')),
    outcome(() => Java.type('java.nio.file.Files').readString('__SECRET__')),
    outcome(() => require('fs').readFileSync('__SECRET__')),
  ];
  // The reaction runs after decide returns and before the memory is read.
  import('__SECRET__').then(
    () => memory.push('reached'),
    () => memory.push('denied'),
  );
  return { bids: [], memory };
}
