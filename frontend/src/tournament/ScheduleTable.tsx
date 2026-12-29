import type { TournamentMatch } from '../api/tournamentApi';
import { botName, BotMark } from '../bot/BotMark';
import { versionLabel } from '../bot/versionLabel';
import { matchAddress } from '../opening/address';
import { resultOf } from './result';
import type { StrategyNames } from './useStrategyNames';

/** Every tournament match is a duel of these seats. */
const SEATS = [1, 2];

interface ScheduleTableProps {
  readonly matches: readonly TournamentMatch[];
  readonly names: StrategyNames;
}

export function ScheduleTable({ matches, names }: ScheduleTableProps) {
  return (
    <div className="scroll">
      <table>
        <caption>Schedule</caption>
        <thead>
          <tr>
            <th scope="col">Match</th>
            {SEATS.map((seat) => (
              <th key={seat} scope="col">
                {botName(seat)}
              </th>
            ))}
            <th scope="col">Result</th>
            <th scope="col">Link</th>
          </tr>
        </thead>
        <tbody>
          {matches.map((match, index) => (
            <MatchRow
              key={match.matchId}
              number={index + 1}
              match={match}
              names={names}
            />
          ))}
        </tbody>
      </table>
    </div>
  );
}

function MatchRow({
  number,
  match,
  names,
}: {
  readonly number: number;
  readonly match: TournamentMatch;
  readonly names: StrategyNames;
}) {
  return (
    <tr>
      <th scope="row">{number}</th>
      {SEATS.map((seat) => (
        <td key={seat}>
          <span className="bot-label">
            <BotMark seat={seat} />
            {labelOf(match, seat, names)}
          </span>
        </td>
      ))}
      <td>{resultText(match, names)}</td>
      <td>
        <MatchLink number={number} match={match} />
      </td>
    </tr>
  );
}

/** A void match has no stored events, so there is nothing to open. */
function MatchLink({
  number,
  match: { matchId, status },
}: {
  readonly number: number;
  readonly match: TournamentMatch;
}) {
  if (status === 'VOID') return null;
  const text = status === 'RUNNING' ? 'Watch live' : 'Open replay';
  return (
    <a
      href={matchAddress(matchId)}
      aria-label={`${text} of match ${String(number)}`}
    >
      {text}
    </a>
  );
}

function labelOf(
  match: TournamentMatch,
  seat: number,
  names: StrategyNames,
): string {
  const version = versionAt(match, seat, names);
  return version ? versionLabel(version) : unnamed(seat, names);
}

function resultText(match: TournamentMatch, names: StrategyNames): string {
  const result = resultOf(match);
  switch (result.kind) {
    case 'pending':
      return 'Waiting or playing';
    case 'won': {
      const version = versionAt(match, result.seat, names);
      return `${version?.name ?? unnamed(result.seat, names)} won`;
    }
    case 'draw':
      return 'Draw';
    case 'void':
      return 'No result';
  }
}

function versionAt(
  { strategyVersionIds }: TournamentMatch,
  seat: number,
  { versions }: StrategyNames,
) {
  return versions?.get(strategyVersionIds[seat - 1] ?? '');
}

/** Only a successful read tells that a version has been replaced by a newer one. */
function unnamed(seat: number, { versions, failed }: StrategyNames): string {
  return versions && !failed ? 'Earlier version' : botName(seat);
}
