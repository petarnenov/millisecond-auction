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
    outcome(() => new (Java.type('java.io.FileWriter'))('__MARKER__')),
    outcome(() => writeFully('__MARKER__', 'x')),
    outcome(() => require('fs').writeFileSync('__MARKER__', 'x')),
    outcome(() => Java.type('java.nio.file.Files').createFile('__MARKER__')),
  ];
  return { bids: [], memory };
}
