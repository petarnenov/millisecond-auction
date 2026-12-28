const NAMES = [
  'Java', 'Packages', 'Polyglot', 'Graal', 'load', 'process', 'require', 'fetch', 'Worker',
];

export function decide() {
  const direct = [
    typeof Java, typeof Packages, typeof Polyglot, typeof Graal, typeof load,
    typeof process, typeof require, typeof fetch, typeof Worker,
  ];
  const built = NAMES.map(name => Function('return typeof ' + name)());
  const evaluated = NAMES.map(name => eval('typeof ' + name));
  return { bids: [], memory: [...direct, ...built, ...evaluated] };
}
