import type { DecisionFailure } from './matchEvent';
import type { Bot, Job, RoundRecord, Scene } from './scene';

export interface OpenJobView {
  readonly id: number;
  readonly slicesLeft: number;
  readonly deadline: number;
  readonly reward: number;
}

/** What the strategy of a bot got in a round, without its memory, which the log does not hold. */
export interface BotInput {
  readonly credits: number;
  readonly lastClearingPrice: number | null;
  /** In the order of their arrival. */
  readonly jobs: readonly OpenJobView[];
}

export type Answer =
  | { readonly kind: 'bids'; readonly count: number }
  | { readonly kind: 'noBid' }
  | { readonly kind: 'failed'; readonly reason: DecisionFailure };

export type BotRound = {
  readonly seat: number;
  readonly creditsAfter: number;
} & (
  | { readonly kind: 'bankrupt' }
  | {
      readonly kind: 'asked';
      readonly input: BotInput;
      readonly answer: Answer;
    }
);

/** Every bot in a round, from the scene before the round and the scene after it. */
export function botRoundsOf(before: Scene, after: Scene): readonly BotRound[] {
  const record = after.rounds.at(-1);
  if (!record) return [];
  return before.bots.map((bot, index) => {
    const { seat } = bot;
    const creditsAfter = after.bots[index]?.credits ?? bot.credits;
    if (bot.bankrupt) return { kind: 'bankrupt', seat, creditsAfter };
    return {
      kind: 'asked',
      seat,
      creditsAfter,
      input: inputOf(bot, before, after),
      answer: answerOf(record, seat),
    };
  });
}

function inputOf(
  { seat, credits }: Bot,
  before: Scene,
  after: Scene,
): BotInput {
  const carried = [...before.jobs.values()].flatMap((job) =>
    openFor(job, seat),
  );
  const arrived = [...after.jobs.values()]
    .filter((job) => !before.jobs.has(job.id))
    .map((job) => viewOf(job, job.size));
  return {
    credits,
    lastClearingPrice: before.rounds.at(-1)?.clearingPrice ?? null,
    jobs: [...carried, ...arrived],
  };
}

function openFor(job: Job, seat: number): OpenJobView[] {
  const progress = job.progress.find((each) => each.seat === seat);
  if (progress?.state !== 'open') return [];
  return [viewOf(job, job.size - progress.slicesWon)];
}

function viewOf(
  { id, deadline, reward }: Job,
  slicesLeft: number,
): OpenJobView {
  return { id, slicesLeft, deadline, reward };
}

function answerOf({ bids, failures }: RoundRecord, seat: number): Answer {
  const failure = failures.find((each) => each.seat === seat);
  if (failure) return { kind: 'failed', reason: failure.reason };
  const count = bids.filter((bid) => bid.seat === seat).length;
  return count === 0 ? { kind: 'noBid' } : { kind: 'bids', count };
}
