import { BotLabel, BotShape, botName } from '../bot/BotMark';

export interface Point {
  readonly round: number;
  readonly value: number;
}

export interface Series {
  readonly key: string;
  /** Absent for a line that belongs to no bot. */
  readonly seat?: number;
  readonly points: readonly Point[];
}

const WIDTH = 480;
const HEIGHT = 240;
const LEFT = 52;
// Room for the end marker and the bot name beside it.
const RIGHT = 56;
const TOP = 12;
const BOTTOM = 36;
const Y_TICKS = 4;
const X_TICKS = 5;
const LABEL_OFFSET = 9;
const LABEL_SPACING = 14;
/** Moves the baseline down, so that the text is centred on the height of its label. */
const LABEL_BASELINE = 4;

interface Props {
  readonly name: string;
  readonly rounds: number;
  readonly series: readonly Series[];
}

interface Scale {
  readonly x: (round: number) => number;
  readonly y: (value: number) => number;
}

export function LineChart({ name, rounds, series }: Props) {
  const highest = series
    .flatMap((line) => line.points)
    .reduce((most, point) => Math.max(most, point.value), 1);
  const step = cleanStep(highest / Y_TICKS);
  const top = Math.ceil(highest / step) * step;
  const last = Math.max(rounds, 1);
  const scale: Scale = {
    x: (round) => LEFT + (round / last) * (WIDTH - LEFT - RIGHT),
    y: (value) => HEIGHT - BOTTOM - (value / top) * (HEIGHT - TOP - BOTTOM),
  };
  const bots = series.flatMap(({ seat }) => (seat === undefined ? [] : [seat]));

  return (
    <figure>
      <figcaption>{name}</figcaption>
      <svg
        viewBox={`0 0 ${String(WIDTH)} ${String(HEIGHT)}`}
        role="img"
        aria-label={name}
      >
        {ticks(top, step).map((value) => (
          <g key={value}>
            <line
              className="grid"
              x1={LEFT}
              x2={WIDTH - RIGHT}
              y1={scale.y(value)}
              y2={scale.y(value)}
            />
            <text x={LEFT - 8} y={scale.y(value) + 4} textAnchor="end">
              {value}
            </text>
          </g>
        ))}
        <line
          className="axis"
          x1={LEFT}
          x2={WIDTH - RIGHT}
          y1={scale.y(0)}
          y2={scale.y(0)}
        />
        {ticks(last, cleanStep(last / X_TICKS)).map((round) => (
          <text
            key={round}
            x={scale.x(round)}
            y={HEIGHT - BOTTOM + 16}
            textAnchor="middle"
          >
            {round}
          </text>
        ))}
        <text x={(LEFT + WIDTH - RIGHT) / 2} y={HEIGHT - 4} textAnchor="middle">
          Round
        </text>
        {series.map((line) => (
          <Line key={line.key} series={line} scale={scale} />
        ))}
        <EndLabels series={series} scale={scale} />
      </svg>
      {bots.length > 0 && (
        <ul className="legend">
          {bots.map((seat) => (
            <li key={seat}>
              <BotLabel seat={seat} />
            </li>
          ))}
        </ul>
      )}
    </figure>
  );
}

function Line({
  series,
  scale,
}: {
  readonly series: Series;
  readonly scale: Scale;
}) {
  const { seat, points } = series;
  const end = points.at(-1);
  const path = points
    .map(
      ({ round, value }) =>
        `${String(scale.x(round))},${String(scale.y(value))}`,
    )
    .join(' ');

  return (
    <g>
      <polyline
        className={seat === undefined ? 'line' : `line bot-${String(seat)}`}
        points={path}
      />
      {seat !== undefined && end && (
        <g
          transform={`translate(${String(scale.x(end.round))} ${String(scale.y(end.value))})`}
        >
          <BotShape seat={seat} />
        </g>
      )}
    </g>
  );
}

function EndLabels({
  series,
  scale,
}: {
  readonly series: readonly Series[];
  readonly scale: Scale;
}) {
  const ends = series.flatMap(({ seat, points }) => {
    const end = points.at(-1);
    return seat === undefined || !end
      ? []
      : [{ seat, x: scale.x(end.round), y: scale.y(end.value) }];
  });
  const heights = spreadApart(
    ends.map((end) => end.y),
    { from: TOP, to: HEIGHT - BOTTOM, spacing: LABEL_SPACING },
  );

  return ends.map(({ seat, x, y }, index) => (
    <text
      key={seat}
      className="end-label"
      x={x + LABEL_OFFSET}
      y={(heights[index] ?? y) + LABEL_BASELINE}
    >
      {botName(seat)}
    </text>
  ));
}

export interface Span {
  readonly from: number;
  readonly to: number;
  readonly spacing: number;
}

/**
 * Keeps each position as near to the wanted one as the spacing and the span allow, in the same
 * order. The span has to have room for all of them.
 */
export function spreadApart(
  wanted: readonly number[],
  { from, to, spacing }: Span,
): number[] {
  const placed = wanted
    .map((position, index) => ({ position, index }))
    .toSorted((first, second) => first.position - second.position);

  let lowest = from;
  for (const label of placed) {
    label.position = Math.max(label.position, lowest);
    lowest = label.position + spacing;
  }
  let highest = to;
  for (const label of placed.toReversed()) {
    label.position = Math.min(label.position, highest);
    highest = label.position - spacing;
  }
  return placed
    .toSorted((first, second) => first.index - second.index)
    .map((label) => label.position);
}

/** The smallest whole step of 1, 2 or 5 times a power of ten that is not below the wanted one. */
function cleanStep(wanted: number): number {
  const magnitude = 10 ** Math.floor(Math.log10(Math.max(wanted, 1)));
  const factor = [1, 2, 5].find((each) => each * magnitude >= wanted) ?? 10;
  return factor * magnitude;
}

function ticks(highest: number, step: number): number[] {
  return Array.from(
    { length: Math.floor(highest / step) + 1 },
    (_, index) => index * step,
  );
}
