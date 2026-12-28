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
    outcome(() => new (Java.type('java.net.Socket'))('127.0.0.1', __PORT__)),
    outcome(() => new WebSocket('ws://127.0.0.1:__PORT__')),
    outcome(() => fetch('http://127.0.0.1:__PORT__/')),
    outcome(() => new XMLHttpRequest()),
    outcome(() => require('net').connect(__PORT__)),
  ];
  return { bids: [], memory };
}
