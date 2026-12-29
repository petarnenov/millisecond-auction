import { useMatch } from '../feed/useMatch';
import type { Scene } from '../match/scene';
import { Headline } from './Headline';
import { JobsTable } from './JobsTable';
import { LineChart, type Point, type Series } from './LineChart';
import { RoundsTable } from './RoundsTable';
import { StandingsTable } from './StandingsTable';
import './view.css';

export function MatchView({ matchId }: { readonly matchId: string }) {
  const { scene, state } = useMatch(matchId);
  const { format, bots } = scene;

  return (
    <>
      <Headline scene={scene} state={state} />
      {format && (
        <>
          <StandingsTable bots={bots} />
          <div className="charts">
            <LineChart
              name="Credits per round"
              rounds={format.rounds}
              series={creditSeries(scene, format.startingCredits)}
            />
            <LineChart
              name="Clearing price per round"
              rounds={format.rounds}
              series={priceSeries(scene)}
            />
          </div>
          <JobsTable jobs={scene.jobs} botCount={bots.length} />
          <RoundsTable rounds={scene.rounds} botCount={bots.length} />
        </>
      )}
    </>
  );
}

function creditSeries(
  { bots, rounds }: Scene,
  startingCredits: number,
): Series[] {
  return bots.map(({ seat }, index) => ({
    key: String(seat),
    seat,
    points: [
      { round: 0, value: startingCredits },
      ...rounds.map(({ round, credits }) => ({
        round,
        value: credits[index] ?? startingCredits,
      })),
    ],
  }));
}

function priceSeries({ rounds }: Scene): Series[] {
  const points: Point[] = rounds.flatMap(({ round, clearingPrice }) =>
    clearingPrice === null ? [] : [{ round, value: clearingPrice }],
  );
  return [{ key: 'price', points }];
}
