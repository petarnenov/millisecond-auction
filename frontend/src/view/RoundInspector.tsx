import { memo, useMemo } from 'react';
import { BotLabel, botName } from '../bot/BotMark';
import { markersOf, type Marker } from '../match/markers';
import {
  botRoundsOf,
  type Answer,
  type BotRound,
  type OpenJobView,
} from '../match/roundView';
import type { MatchFormat, RoundRecord, Scene } from '../match/scene';
import type { Timeline } from '../match/timeline';
import {
  clearingOf,
  judgedBids,
  type ClearingPrice,
  type JudgedBid,
  type Verdict,
} from '../match/verdict';
import type { PlaybackClock } from '../replay/PlaybackClock';
import { usePosition } from '../replay/usePlayback';
import { FAILURE_TEXTS } from './failureText';

const CLOSED_WHILE_PLAYING =
  'Press Pause or choose a round on the timeline to inspect it.';

const PRICE_REASONS: Record<ClearingPrice['setBy'], string> = {
  losingBid: 'the highest losing bid',
  reservePrice: 'the reserve price, because no higher bid lost',
  noBid: 'the reserve price, because no bid was made',
};

interface Props {
  readonly timeline: Timeline;
  readonly clock: PlaybackClock;
}

export function RoundInspector({ timeline, clock }: Props) {
  const { round, mode } = usePosition(clock, timeline);
  const markers = useMemo(() => markersOf(timeline.closed), [timeline.closed]);
  const before = timeline.closed[round - 1];
  const after = timeline.closed[round];

  return (
    <section className="inspector" aria-label="Round inspector">
      {mode === 'paused' && before && after ? (
        <RoundDetails before={before} after={after} markers={markers} />
      ) : (
        <p>{CLOSED_WHILE_PLAYING}</p>
      )}
    </section>
  );
}

interface DetailsProps {
  readonly before: Scene;
  readonly after: Scene;
  readonly markers: readonly Marker[];
}

const RoundDetails = memo(function RoundDetails({
  before,
  after,
  markers,
}: DetailsProps) {
  const record = after.rounds.at(-1);
  const { format } = after;
  if (!record || !format) return null;

  return (
    <>
      <p>{summaryOf(record, format)}</p>
      {markers
        .filter((marker) => marker.round === record.round)
        .map((marker, index) => (
          <p key={index}>{sentenceOf(marker)}</p>
        ))}
      <BidsTable bids={judgedBids(record, format)} />
      <BotsTable bots={botRoundsOf(before, after)} />
      <p>The memory of a strategy is not recorded.</p>
    </>
  );
});

function BidsTable({ bids }: { readonly bids: readonly JudgedBid[] }) {
  return (
    <div className="scroll">
      <table>
        <caption>Bids, the highest first</caption>
        <thead>
          <tr>
            <th scope="col">Bot</th>
            <th scope="col">Job</th>
            <th scope="col">Bid</th>
            <th scope="col">Result</th>
          </tr>
        </thead>
        <tbody>
          {bids.map(({ bid, verdict }, index) => (
            <tr key={index}>
              <th scope="row">
                <BotLabel seat={bid.seat} />
              </th>
              <td>{bid.job}</td>
              <td>{bid.price}</td>
              <td>{resultOf(verdict)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

function BotsTable({ bots }: { readonly bots: readonly BotRound[] }) {
  return (
    <div className="scroll">
      <table>
        <caption>What every bot saw</caption>
        <thead>
          <tr>
            <th scope="col">Bot</th>
            <th scope="col">Credits</th>
            <th scope="col">Last clearing price</th>
            <th scope="col">Open jobs</th>
            <th scope="col">Answer</th>
            <th scope="col">Credits after the round</th>
          </tr>
        </thead>
        <tbody>
          {bots.map((bot) => (
            <BotRow key={bot.seat} bot={bot} />
          ))}
        </tbody>
      </table>
    </div>
  );
}

function BotRow({ bot }: { readonly bot: BotRound }) {
  return (
    <tr>
      <th scope="row">
        <BotLabel seat={bot.seat} />
      </th>
      {bot.kind === 'bankrupt' ? (
        <>
          <td>-</td>
          <td>-</td>
          <td>-</td>
          <td>Bankrupt</td>
        </>
      ) : (
        <>
          <td>{bot.input.credits}</td>
          <td>{bot.input.lastClearingPrice ?? 'none'}</td>
          <td>
            <OpenJobs jobs={bot.input.jobs} />
          </td>
          <td>{answerText(bot.answer)}</td>
        </>
      )}
      <td>{bot.creditsAfter}</td>
    </tr>
  );
}

function OpenJobs({ jobs }: { readonly jobs: readonly OpenJobView[] }) {
  if (jobs.length === 0) return '-';
  return (
    <ul className="bids">
      {jobs.map(({ id, slicesLeft, deadline, reward }) => (
        <li key={id}>
          Job {id}: {counted(slicesLeft, 'slice')} left, deadline round{' '}
          {deadline}, reward {reward}
        </li>
      ))}
    </ul>
  );
}

function summaryOf(record: RoundRecord, format: MatchFormat): string {
  const { cores, reservePrice } = format;
  const sale = `Round ${String(record.round)}. ${counted(cores, 'core')} ${cores === 1 ? 'was' : 'were'} for sale, the reserve price was ${String(reservePrice)}.`;
  const clearing = clearingOf(record, format);
  if (!clearing) return sale;
  return `${sale} The clearing price was ${String(clearing.price)}, ${PRICE_REASONS[clearing.setBy]}.`;
}

function sentenceOf(marker: Marker): string {
  switch (marker.kind) {
    case 'closeAuction':
      return 'Close auction: a draw decided between equal bids of different bots.';
    case 'leadChange':
      return `${botName(marker.leader)} now leads alone; the last sole leader was ${botName(marker.previous)}.`;
    case 'bankruptcy':
      return `${botName(marker.seat)} went bankrupt.`;
  }
}

function resultOf(verdict: Verdict): string {
  switch (verdict.kind) {
    case 'won': {
      const rank =
        verdict.cores === 1
          ? 'the highest bid'
          : `one of the ${String(verdict.cores)} highest bids`;
      return `Won, paid ${String(verdict.paid)}: ${rank}`;
    }
    case 'wonFreeCore':
      return `Won, paid ${String(verdict.paid)}: a core was free for it`;
    case 'wonDraw':
      return `Won the draw, paid ${String(verdict.paid)}: equal to the highest losing bid`;
    case 'belowReserve':
      return `Lost: below the reserve price of ${String(verdict.reservePrice)}`;
    case 'lostDraw':
      return `Lost the draw: equal to the lowest winning bid of ${String(verdict.lowestWinning)}`;
    case 'outbid':
      return `Lost: the lowest winning bid was ${String(verdict.lowestWinning)}`;
  }
}

function answerText(answer: Answer): string {
  switch (answer.kind) {
    case 'bids':
      return counted(answer.count, 'bid');
    case 'noBid':
      return 'No bid';
    case 'failed':
      return FAILURE_TEXTS[answer.reason];
  }
}

function counted(count: number, noun: string): string {
  return `${String(count)} ${noun}${count === 1 ? '' : 's'}`;
}
