import type { DecisionFailure, MatchEvent } from './matchEvent';

export const MAX_BOTS = 8;

export interface MatchFormat {
  readonly rounds: number;
  readonly startingCredits: number;
  readonly cores: number;
  readonly reservePrice: number;
}

export interface Bot {
  readonly seat: number;
  readonly credits: number;
  readonly bankrupt: boolean;
}

export type ProgressState = 'open' | 'completed' | 'missed' | 'abandoned';

export interface Progress {
  readonly seat: number;
  readonly slicesWon: number;
  readonly state: ProgressState;
}

export interface Job {
  readonly id: number;
  readonly size: number;
  readonly deadline: number;
  readonly reward: number;
  readonly progress: readonly Progress[];
}

export type BidOutcome =
  | { readonly kind: 'open' }
  | { readonly kind: 'won'; readonly paid: number }
  | { readonly kind: 'lost' };

export interface Bid {
  readonly seat: number;
  readonly job: number;
  readonly price: number;
  readonly outcome: BidOutcome;
}

export interface Failure {
  readonly seat: number;
  readonly reason: DecisionFailure;
}

export interface Fee {
  readonly seat: number;
  readonly amount: number;
}

export interface RoundRecord {
  readonly round: number;
  readonly clearingPrice: number | null;
  readonly bids: readonly Bid[];
  readonly failures: readonly Failure[];
  readonly fees: readonly Fee[];
  /** The seats that went bankrupt in this round. */
  readonly bankruptcies: readonly number[];
  /** By seat, the first seat first. */
  readonly credits: readonly number[];
}

export interface Scene {
  readonly format: MatchFormat | null;
  readonly round: number;
  readonly bots: readonly Bot[];
  readonly jobs: ReadonlyMap<number, Job>;
  readonly rounds: readonly RoundRecord[];
  readonly winners: readonly number[] | null;
}

export class UnfitEventError extends Error {
  constructor() {
    super('The event does not fit the scene');
    this.name = 'UnfitEventError';
  }
}

type EventOf<T extends MatchEvent['type']> = Extract<MatchEvent, { type: T }>;

export function emptyScene(): Scene {
  return {
    format: null,
    round: 0,
    bots: [],
    jobs: new Map(),
    rounds: [],
    winners: null,
  };
}

export function applyEvent(scene: Scene, event: MatchEvent): Scene {
  if (event.type === 'MATCH_STARTED') return startMatch(scene, event);
  return applyToStarted(enterRound(scene, event.round), event);
}

function applyToStarted(
  scene: Scene,
  event: Exclude<MatchEvent, { type: 'MATCH_STARTED' }>,
): Scene {
  switch (event.type) {
    case 'JOB_ARRIVED':
      return addJob(scene, event);
    case 'BID_SUBMITTED':
      return addBid(scene, event);
    case 'DECISION_FAILED':
      return addFailure(scene, event);
    case 'CLEARING_PRICE_SET':
      return updateRound(scene, (record) => ({
        ...record,
        clearingPrice: event.price,
      }));
    case 'BID_WON':
      return winBid(scene, event);
    case 'BID_LOST':
      return settleBid(scene, event, { kind: 'lost' });
    case 'JOB_COMPLETED':
      return changeCredits(
        closeProgress(scene, event, 'completed'),
        event.bot,
        event.reward,
      );
    case 'DEADLINE_MISSED':
      return closeProgress(scene, event, 'missed');
    case 'THINKING_FEE_CHARGED':
      return chargeFee(scene, event);
    case 'BOT_BANKRUPT':
      return bankrupt(scene, event.bot);
    case 'MATCH_ENDED':
      return endMatch(scene, event);
  }
}

function startMatch(scene: Scene, event: EventOf<'MATCH_STARTED'>): Scene {
  if (scene.format || event.bots < 1 || event.bots > MAX_BOTS) {
    throw new UnfitEventError();
  }
  const { rounds, startingCredits, cores, reservePrice } = event;
  const bots = Array.from({ length: event.bots }, (_, index) => ({
    seat: index + 1,
    credits: startingCredits,
    bankrupt: false,
  }));
  const format = { rounds, startingCredits, cores, reservePrice };
  return { ...scene, format, bots };
}

function enterRound(scene: Scene, round: number): Scene {
  if (!scene.format || scene.winners || round < scene.round) {
    throw new UnfitEventError();
  }
  if (round === scene.round) return scene;

  const record: RoundRecord = {
    round,
    clearingPrice: null,
    bids: [],
    failures: [],
    fees: [],
    bankruptcies: [],
    credits: scene.bots.map((bot) => bot.credits),
  };
  return { ...scene, round, rounds: [...scene.rounds, record] };
}

function updateRound(
  scene: Scene,
  change: (record: RoundRecord) => RoundRecord,
): Scene {
  const current = scene.rounds.at(-1);
  if (!current) throw new UnfitEventError();
  return { ...scene, rounds: scene.rounds.with(-1, change(current)) };
}

function botAt(scene: Scene, seat: number): Bot {
  const bot = scene.bots[seat - 1];
  if (!bot) throw new UnfitEventError();
  return bot;
}

function updateBot(scene: Scene, bot: Bot): Scene {
  return { ...scene, bots: scene.bots.with(bot.seat - 1, bot) };
}

function changeCredits(scene: Scene, seat: number, amount: number): Scene {
  const bot = botAt(scene, seat);
  const credits = bot.credits + amount;
  return updateRound(updateBot(scene, { ...bot, credits }), (record) => ({
    ...record,
    credits: record.credits.with(seat - 1, credits),
  }));
}

function chargeFee(
  scene: Scene,
  { bot: seat, fee: amount }: EventOf<'THINKING_FEE_CHARGED'>,
): Scene {
  return updateRound(changeCredits(scene, seat, -amount), (record) => ({
    ...record,
    fees: [...record.fees, { seat, amount }],
  }));
}

function addJob(scene: Scene, event: EventOf<'JOB_ARRIVED'>): Scene {
  if (scene.jobs.has(event.job)) throw new UnfitEventError();
  const { job: id, size, deadline, reward } = event;
  const progress = scene.bots
    .filter((bot) => !bot.bankrupt)
    .map(({ seat }) => ({ seat, slicesWon: 0, state: 'open' as const }));
  const job = { id, size, deadline, reward, progress };
  return { ...scene, jobs: new Map(scene.jobs).set(id, job) };
}

function updateProgress(
  scene: Scene,
  { bot, job: id }: { readonly bot: number; readonly job: number },
  change: (progress: Progress) => Progress,
): Scene {
  const job = scene.jobs.get(id);
  const index =
    job?.progress.findIndex(
      ({ seat, state }) => seat === bot && state === 'open',
    ) ?? -1;
  const current = job?.progress[index];
  if (!job || !current) throw new UnfitEventError();

  const progress = job.progress.with(index, change(current));
  return { ...scene, jobs: new Map(scene.jobs).set(id, { ...job, progress }) };
}

function closeProgress(
  scene: Scene,
  event: { readonly bot: number; readonly job: number },
  state: ProgressState,
): Scene {
  return updateProgress(scene, event, (progress) => ({ ...progress, state }));
}

function addBid(scene: Scene, event: EventOf<'BID_SUBMITTED'>): Scene {
  botAt(scene, event.bot);
  if (!scene.jobs.has(event.job)) throw new UnfitEventError();
  const bid: Bid = {
    seat: event.bot,
    job: event.job,
    price: event.price,
    outcome: { kind: 'open' },
  };
  return updateRound(scene, (record) => ({
    ...record,
    bids: [...record.bids, bid],
  }));
}

function addFailure(scene: Scene, event: EventOf<'DECISION_FAILED'>): Scene {
  botAt(scene, event.bot);
  const failure = { seat: event.bot, reason: event.reason };
  return updateRound(scene, (record) => ({
    ...record,
    failures: [...record.failures, failure],
  }));
}

/** Equal bids of a round are interchangeable, so the first open one takes the outcome. */
function settleBid(
  scene: Scene,
  event: EventOf<'BID_WON' | 'BID_LOST'>,
  outcome: BidOutcome,
): Scene {
  return updateRound(scene, (record) => {
    const index = record.bids.findIndex(
      (bid) =>
        bid.outcome.kind === 'open' &&
        bid.seat === event.bot &&
        bid.job === event.job &&
        bid.price === event.price,
    );
    const open = record.bids[index];
    if (!open) throw new UnfitEventError();
    return { ...record, bids: record.bids.with(index, { ...open, outcome }) };
  });
}

function winBid(scene: Scene, event: EventOf<'BID_WON'>): Scene {
  const settled = settleBid(scene, event, { kind: 'won', paid: event.paid });
  const advanced = updateProgress(settled, event, (progress) => ({
    ...progress,
    slicesWon: progress.slicesWon + 1,
  }));
  return changeCredits(advanced, event.bot, -event.paid);
}

function bankrupt(scene: Scene, seat: number): Scene {
  const jobs = new Map(scene.jobs);
  for (const job of scene.jobs.values()) {
    if (job.progress.some((each) => isOpenOf(each, seat))) {
      const progress = job.progress.map((each) =>
        isOpenOf(each, seat) ? { ...each, state: 'abandoned' as const } : each,
      );
      jobs.set(job.id, { ...job, progress });
    }
  }
  const updated = updateBot(
    { ...scene, jobs },
    { ...botAt(scene, seat), bankrupt: true },
  );
  return updateRound(updated, (record) => ({
    ...record,
    bankruptcies: [...record.bankruptcies, seat],
  }));
}

function isOpenOf(progress: Progress, seat: number): boolean {
  return progress.seat === seat && progress.state === 'open';
}

function endMatch(scene: Scene, event: EventOf<'MATCH_ENDED'>): Scene {
  event.winners.forEach((seat) => botAt(scene, seat));
  return { ...scene, winners: event.winners };
}
