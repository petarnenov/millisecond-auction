import './bot.css';

const SHAPES = [
  'M0-5A5 5 0 1 1 0 5A5 5 0 1 1 0-5Z',
  'M-4.5-4.5H4.5V4.5H-4.5Z',
  'M0-5.5L5.5 4.5H-5.5Z',
  'M0-6L6 0L0 6L-6 0Z',
  'M0 5.5L-5.5-4.5H5.5Z',
  'M-2-6H2V-2H6V2H2V6H-2V2H-6V-2H-2Z',
  'M-5.5-3L-3-5.5L0-2.5L3-5.5L5.5-3L2.5 0L5.5 3L3 5.5L0 2.5L-3 5.5L-5.5 3L-2.5 0Z',
  'M0-6L5.7-1.9L3.5 4.9H-3.5L-5.7-1.9Z',
];

export function BotShape({ seat }: { readonly seat: number }) {
  return <path className={`mark bot-${String(seat)}`} d={SHAPES[seat - 1]} />;
}

export function BotMark({ seat }: { readonly seat: number }) {
  return (
    <svg
      className="bot-mark"
      viewBox="-7 -7 14 14"
      width="14"
      height="14"
      aria-hidden="true"
    >
      <BotShape seat={seat} />
    </svg>
  );
}

export function BotLabel({ seat }: { readonly seat: number }) {
  return (
    <span className="bot-label">
      <BotMark seat={seat} />
      {botName(seat)}
    </span>
  );
}

export function botName(seat: number): string {
  return `Bot ${String(seat)}`;
}
