import { readTournament } from '../api/tournamentApi';
import { usePolled } from '../polling/usePolled';
import { ScheduleTable } from './ScheduleTable';
import { useStrategyNames } from './useStrategyNames';
import '../view/view.css';

const REFRESH_MS = 1000;

export function TournamentView({
  tournamentId,
}: {
  readonly tournamentId: string;
}) {
  const { answer, failed } = usePolled(tournamentId, {
    load: (signal) => readTournament(tournamentId, signal),
    delayMs: REFRESH_MS,
    isFinal: (reply) =>
      reply.kind === 'notFound' ||
      (reply.kind === 'ok' && reply.value.status === 'FINISHED'),
  });
  const tournament = answer?.kind === 'ok' ? answer.value : undefined;
  const names = useStrategyNames(tournament?.status === 'FINISHED');

  return (
    <>
      <h2>Tournament</h2>
      <div className="page-status" role="status">
        <p>{statusText(answer?.kind, tournament?.status)}</p>
        {failed && (
          <p>
            {answer
              ? 'The newest state could not be loaded. Trying again.'
              : 'The tournament could not be loaded. Trying again.'}
          </p>
        )}
        {tournament && (!names.versions || names.failed) && (
          <p>The names of the strategies are not loaded.</p>
        )}
      </div>
      {tournament && (
        <ScheduleTable matches={tournament.matches} names={names} />
      )}
    </>
  );
}

function statusText(
  answered: 'ok' | 'notFound' | undefined,
  status: 'RUNNING' | 'FINISHED' | undefined,
): string {
  if (answered === 'notFound') return 'There is no such tournament.';
  if (status === undefined) return 'Opening the tournament.';
  return status === 'RUNNING'
    ? 'The tournament is running.'
    : 'The tournament has ended.';
}
