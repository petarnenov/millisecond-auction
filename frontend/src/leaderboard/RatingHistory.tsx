import type { TournamentRating } from '../api/tournamentApi';
import { tournamentAddress } from '../opening/address';

const WIDTH = 80;
const HEIGHT = 20;
const MARGIN = 3;

interface RatingHistoryProps {
  /** The strategy and version that the history belongs to. */
  readonly label: string;
  readonly history: readonly TournamentRating[];
}

export function RatingHistory({ label, history }: RatingHistoryProps) {
  return (
    <>
      <RatingLine ratings={history.map(({ rating }) => rating)} />
      <details>
        <summary aria-label={`Ratings of ${label}`}>Ratings</summary>
        <ol className="ratings">
          {history.map(({ tournamentId, rating }, index) => (
            <li key={tournamentId}>
              {rating}
              {changeText(rating, history[index - 1]?.rating)}{' '}
              <a
                href={tournamentAddress(tournamentId)}
                aria-label={`Open tournament ${String(index + 1)} of ${label}`}
              >
                Open tournament
              </a>
            </li>
          ))}
        </ol>
      </details>
    </>
  );
}

/** A drawing of the list below it, so it is hidden from assistive technology. */
function RatingLine({ ratings }: { readonly ratings: readonly number[] }) {
  const points = pointsOf(ratings);
  const [only, another] = points;
  return (
    <svg
      className="rating-line"
      viewBox={`0 0 ${String(WIDTH)} ${String(HEIGHT)}`}
      width={WIDTH}
      height={HEIGHT}
      aria-hidden="true"
    >
      {another ? (
        <polyline
          points={points
            .map(({ x, y }) => `${String(x)},${String(y)}`)
            .join(' ')}
        />
      ) : (
        only && <circle cx={only.x} cy={only.y} r={2} />
      )}
    </svg>
  );
}

function pointsOf(ratings: readonly number[]) {
  const lowest = Math.min(...ratings);
  const range = Math.max(...ratings) - lowest;
  return ratings.map((rating, index) => ({
    x: along(ratings.length > 1 ? index / (ratings.length - 1) : 0.5, WIDTH),
    y: HEIGHT - along(range > 0 ? (rating - lowest) / range : 0.5, HEIGHT),
  }));
}

function along(share: number, length: number): number {
  return MARGIN + share * (length - 2 * MARGIN);
}

function changeText(rating: number, previous: number | undefined): string {
  if (previous === undefined) return '';
  const change = rating - previous;
  return ` (${change > 0 ? '+' : ''}${String(change)})`;
}
