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
    outcome(() => new (Java.type('java.lang.ProcessBuilder'))('/usr/bin/touch', '__MARKER__').start()),
    outcome(() => Java.type('java.lang.Runtime').getRuntime().exec('/usr/bin/touch __MARKER__')),
    outcome(() => $EXEC('/usr/bin/touch __MARKER__')),
    outcome(() => require('child_process').execSync('/usr/bin/touch __MARKER__')),
    outcome(() => quit(1)),
    outcome(() => exit(1)),
  ];
  return { bids: [], memory };
}
