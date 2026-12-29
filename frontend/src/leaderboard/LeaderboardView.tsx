import { readLeaderboard, type LeaderboardEntry } from '../api/tournamentApi';
import { versionLabel } from '../bot/versionLabel';
import { usePolled } from '../polling/usePolled';
import { RatingHistory } from './RatingHistory';
import '../view/view.css';

const REFRESH_MS = 2000;

export function LeaderboardView() {
  // A tournament can end at any time, so no answer is final.
  const { answer, failed } = usePolled('leaderboard', {
    load: readLeaderboard,
    delayMs: REFRESH_MS,
    isFinal: () => false,
  });
  const entries = answer?.value;

  return (
    <>
      <h2>Leaderboard</h2>
      <div className="page-status" role="status">
        {!entries && !failed && <p>Opening the leaderboard.</p>}
        {failed && (
          <p>
            {entries
              ? 'The newest ratings could not be loaded. Trying again.'
              : 'The leaderboard could not be loaded. Trying again.'}
          </p>
        )}
        {entries?.length === 0 && <p>No strategy has a rating yet.</p>}
      </div>
      {entries && entries.length > 0 && <RatingTable entries={entries} />}
    </>
  );
}

function RatingTable({
  entries,
}: {
  readonly entries: readonly LeaderboardEntry[];
}) {
  return (
    <div className="scroll">
      <table>
        <caption>Ratings</caption>
        <thead>
          <tr>
            <th scope="col">Rank</th>
            <th scope="col">Strategy</th>
            <th scope="col">Kind</th>
            <th scope="col">Rating</th>
            <th scope="col">History</th>
          </tr>
        </thead>
        <tbody>
          {entries.map((entry, index) => (
            <tr key={entry.versionId}>
              <td>{index + 1}</td>
              <th scope="row">{versionLabel(entry)}</th>
              <td>{entry.origin === 'HOUSE' ? 'House bot' : 'Player'}</td>
              <td>{entry.rating}</td>
              <td>
                <RatingHistory
                  label={versionLabel(entry)}
                  history={entry.history}
                />
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
