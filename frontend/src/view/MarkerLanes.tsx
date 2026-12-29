import type { Marker } from '../match/markers';

const LANES: readonly {
  readonly kind: Marker['kind'];
  readonly label: string;
}[] = [
  { kind: 'closeAuction', label: 'Close auctions' },
  { kind: 'leadChange', label: 'Lead changes' },
  { kind: 'bankruptcy', label: 'Bankruptcies' },
];

interface Props {
  readonly markers: readonly Marker[];
  /** All rounds of the match, the length of a lane. */
  readonly rounds: number;
}

export function MarkerLanes({ markers, rounds }: Props) {
  return (
    <ul className="lanes">
      {LANES.map(({ kind, label }) => {
        const inLane = markers.filter((marker) => marker.kind === kind);
        return (
          <li key={kind} className={`lane lane-${kind}`}>
            <span>
              {label}: {inLane.length}
            </span>
            <svg
              viewBox={`0 0 ${String(rounds)} 1`}
              preserveAspectRatio="none"
              aria-hidden="true"
            >
              {inLane.map((marker, index) => (
                <line
                  key={index}
                  x1={marker.round - 0.5}
                  x2={marker.round - 0.5}
                  y1="0"
                  y2="1"
                />
              ))}
            </svg>
          </li>
        );
      })}
    </ul>
  );
}
