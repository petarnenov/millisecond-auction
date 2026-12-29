import { memo } from 'react';
import type { DecisionFailure } from '../match/matchEvent';
import type { Bid, RoundRecord } from '../match/scene';
import { BotLabel } from '../bot/BotMark';

const FAILURE_TEXTS: Record<DecisionFailure, string> = {
  INVALID_OUTPUT: 'No bid: invalid output',
  EXCEPTION: 'No bid: the strategy failed',
  LIMIT_EXCEEDED: 'No bid: limit exceeded',
};

interface Props {
  readonly rounds: readonly RoundRecord[];
  readonly botCount: number;
}

export function RoundsTable({ rounds, botCount }: Props) {
  return (
    <div className="scroll">
      <table>
        <caption>Rounds: clearing price and bids</caption>
        <thead>
          <tr>
            <th scope="col">Round</th>
            <th scope="col">Clearing price</th>
            {Array.from({ length: botCount }, (_, index) => (
              <th key={index} scope="col">
                <BotLabel seat={index + 1} />
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {rounds.toReversed().map((record) => (
            <RoundRow key={record.round} record={record} botCount={botCount} />
          ))}
        </tbody>
      </table>
    </div>
  );
}

const RoundRow = memo(function RoundRow({
  record,
  botCount,
}: {
  readonly record: RoundRecord;
  readonly botCount: number;
}) {
  return (
    <tr>
      <th scope="row">{record.round}</th>
      <td>{record.clearingPrice ?? '-'}</td>
      {Array.from({ length: botCount }, (_, index) => (
        <td key={index}>
          <Decision record={record} seat={index + 1} />
        </td>
      ))}
    </tr>
  );
});

function Decision({
  record,
  seat,
}: {
  readonly record: RoundRecord;
  readonly seat: number;
}) {
  const failure = record.failures.find((each) => each.seat === seat);
  if (failure) return FAILURE_TEXTS[failure.reason];

  const bids = record.bids.filter((bid) => bid.seat === seat);
  if (bids.length === 0) return '-';

  return (
    <ul className="bids">
      {bids.map((bid, index) => (
        <li key={index}>{describe(bid)}</li>
      ))}
    </ul>
  );
}

function describe({ job, price, outcome }: Bid): string {
  const bid = `Job ${String(job)} at ${String(price)}`;
  switch (outcome.kind) {
    case 'open':
      return bid;
    case 'won':
      return `${bid}: won, paid ${String(outcome.paid)}`;
    case 'lost':
      return `${bid}: lost`;
  }
}
