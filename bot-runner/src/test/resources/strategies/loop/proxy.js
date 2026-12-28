export function decide(input) {
  const endless = new Proxy({}, { get: () => { for (;;) {} } });
  return endless.anything;
}
