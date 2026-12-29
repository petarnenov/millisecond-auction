import { describe, expect, test } from 'vitest';
import { effectsAt, type Effect } from '../arena/model/effects';
import { closedRoundCount, ROUND_SECONDS } from '../arena/model/playback';
import { parseEvent, type MatchEvent } from './matchEvent';
import { applyEvent, emptyScene, type RoundRecord, type Scene } from './scene';
import { leaders, standings } from './standings';

/**
 * The first lines of the log of the engine for
 * ./gradlew -q :api:playHouseMatch --args="1 10/1"
 */
const HOUSE_MATCH = `
{"match":"00000000-0000-0000-0000-000000000001","sequence":1,"round":0,"type":"MATCH_STARTED","engineVersion":1,"bots":4,"cores":4,"rounds":500,"virtualMillisPerSlice":10,"startingCredits":1000,"reservePrice":1}
{"match":"00000000-0000-0000-0000-000000000001","sequence":2,"round":1,"type":"JOB_ARRIVED","job":1,"size":2,"deadline":8,"reward":22}
{"match":"00000000-0000-0000-0000-000000000001","sequence":3,"round":1,"type":"BID_SUBMITTED","bot":1,"job":1,"price":9}
{"match":"00000000-0000-0000-0000-000000000001","sequence":4,"round":1,"type":"BID_SUBMITTED","bot":1,"job":1,"price":9}
{"match":"00000000-0000-0000-0000-000000000001","sequence":5,"round":1,"type":"BID_SUBMITTED","bot":3,"job":1,"price":1}
{"match":"00000000-0000-0000-0000-000000000001","sequence":6,"round":1,"type":"BID_SUBMITTED","bot":4,"job":1,"price":14}
{"match":"00000000-0000-0000-0000-000000000001","sequence":7,"round":1,"type":"BID_SUBMITTED","bot":4,"job":1,"price":17}
{"match":"00000000-0000-0000-0000-000000000001","sequence":8,"round":1,"type":"CLEARING_PRICE_SET","price":1}
{"match":"00000000-0000-0000-0000-000000000001","sequence":9,"round":1,"type":"BID_WON","bot":4,"job":1,"price":17,"paid":1}
{"match":"00000000-0000-0000-0000-000000000001","sequence":10,"round":1,"type":"BID_WON","bot":4,"job":1,"price":14,"paid":1}
{"match":"00000000-0000-0000-0000-000000000001","sequence":11,"round":1,"type":"BID_WON","bot":1,"job":1,"price":9,"paid":1}
{"match":"00000000-0000-0000-0000-000000000001","sequence":12,"round":1,"type":"BID_WON","bot":1,"job":1,"price":9,"paid":1}
{"match":"00000000-0000-0000-0000-000000000001","sequence":13,"round":1,"type":"BID_LOST","bot":3,"job":1,"price":1}
{"match":"00000000-0000-0000-0000-000000000001","sequence":14,"round":1,"type":"JOB_COMPLETED","bot":1,"job":1,"reward":22}
{"match":"00000000-0000-0000-0000-000000000001","sequence":15,"round":1,"type":"THINKING_FEE_CHARGED","bot":1,"fee":210}
{"match":"00000000-0000-0000-0000-000000000001","sequence":16,"round":1,"type":"THINKING_FEE_CHARGED","bot":2,"fee":60}
{"match":"00000000-0000-0000-0000-000000000001","sequence":17,"round":1,"type":"THINKING_FEE_CHARGED","bot":3,"fee":70}
{"match":"00000000-0000-0000-0000-000000000001","sequence":18,"round":1,"type":"JOB_COMPLETED","bot":4,"job":1,"reward":22}
{"match":"00000000-0000-0000-0000-000000000001","sequence":19,"round":1,"type":"THINKING_FEE_CHARGED","bot":4,"fee":350}
{"match":"00000000-0000-0000-0000-000000000001","sequence":20,"round":2,"type":"BID_SUBMITTED","bot":3,"job":1,"price":2}
{"match":"00000000-0000-0000-0000-000000000001","sequence":21,"round":2,"type":"CLEARING_PRICE_SET","price":1}
{"match":"00000000-0000-0000-0000-000000000001","sequence":22,"round":2,"type":"BID_WON","bot":3,"job":1,"price":2,"paid":1}
{"match":"00000000-0000-0000-0000-000000000001","sequence":23,"round":2,"type":"THINKING_FEE_CHARGED","bot":1,"fee":60}
{"match":"00000000-0000-0000-0000-000000000001","sequence":24,"round":2,"type":"THINKING_FEE_CHARGED","bot":2,"fee":60}
{"match":"00000000-0000-0000-0000-000000000001","sequence":25,"round":2,"type":"THINKING_FEE_CHARGED","bot":3,"fee":70}
{"match":"00000000-0000-0000-0000-000000000001","sequence":26,"round":2,"type":"THINKING_FEE_CHARGED","bot":4,"fee":120}
{"match":"00000000-0000-0000-0000-000000000001","sequence":27,"round":3,"type":"JOB_ARRIVED","job":2,"size":5,"deadline":15,"reward":25}
{"match":"00000000-0000-0000-0000-000000000001","sequence":28,"round":3,"type":"BID_SUBMITTED","bot":1,"job":2,"price":4}
{"match":"00000000-0000-0000-0000-000000000001","sequence":29,"round":3,"type":"BID_SUBMITTED","bot":1,"job":2,"price":4}
{"match":"00000000-0000-0000-0000-000000000001","sequence":30,"round":3,"type":"BID_SUBMITTED","bot":1,"job":2,"price":4}
{"match":"00000000-0000-0000-0000-000000000001","sequence":31,"round":3,"type":"BID_SUBMITTED","bot":1,"job":2,"price":4}
{"match":"00000000-0000-0000-0000-000000000001","sequence":32,"round":3,"type":"BID_SUBMITTED","bot":3,"job":1,"price":2}
{"match":"00000000-0000-0000-0000-000000000001","sequence":33,"round":3,"type":"CLEARING_PRICE_SET","price":2}
{"match":"00000000-0000-0000-0000-000000000001","sequence":34,"round":3,"type":"BID_WON","bot":1,"job":2,"price":4,"paid":2}
{"match":"00000000-0000-0000-0000-000000000001","sequence":35,"round":3,"type":"BID_WON","bot":1,"job":2,"price":4,"paid":2}
{"match":"00000000-0000-0000-0000-000000000001","sequence":36,"round":3,"type":"BID_WON","bot":1,"job":2,"price":4,"paid":2}
{"match":"00000000-0000-0000-0000-000000000001","sequence":37,"round":3,"type":"BID_WON","bot":1,"job":2,"price":4,"paid":2}
{"match":"00000000-0000-0000-0000-000000000001","sequence":38,"round":3,"type":"BID_LOST","bot":3,"job":1,"price":2}
{"match":"00000000-0000-0000-0000-000000000001","sequence":39,"round":3,"type":"THINKING_FEE_CHARGED","bot":1,"fee":310}
{"match":"00000000-0000-0000-0000-000000000001","sequence":40,"round":3,"type":"THINKING_FEE_CHARGED","bot":2,"fee":80}
{"match":"00000000-0000-0000-0000-000000000001","sequence":41,"round":3,"type":"THINKING_FEE_CHARGED","bot":3,"fee":90}
{"match":"00000000-0000-0000-0000-000000000001","sequence":42,"round":3,"type":"THINKING_FEE_CHARGED","bot":4,"fee":120}
{"match":"00000000-0000-0000-0000-000000000001","sequence":43,"round":4,"type":"BID_SUBMITTED","bot":1,"job":2,"price":22}
{"match":"00000000-0000-0000-0000-000000000001","sequence":44,"round":4,"type":"BID_SUBMITTED","bot":3,"job":1,"price":3}
{"match":"00000000-0000-0000-0000-000000000001","sequence":45,"round":4,"type":"BID_SUBMITTED","bot":4,"job":2,"price":26}
{"match":"00000000-0000-0000-0000-000000000001","sequence":46,"round":4,"type":"BID_SUBMITTED","bot":4,"job":2,"price":19}
{"match":"00000000-0000-0000-0000-000000000001","sequence":47,"round":4,"type":"BID_SUBMITTED","bot":4,"job":2,"price":14}
{"match":"00000000-0000-0000-0000-000000000001","sequence":48,"round":4,"type":"CLEARING_PRICE_SET","price":3}
{"match":"00000000-0000-0000-0000-000000000001","sequence":49,"round":4,"type":"BID_WON","bot":4,"job":2,"price":26,"paid":3}
{"match":"00000000-0000-0000-0000-000000000001","sequence":50,"round":4,"type":"BID_WON","bot":1,"job":2,"price":22,"paid":3}
{"match":"00000000-0000-0000-0000-000000000001","sequence":51,"round":4,"type":"BID_WON","bot":4,"job":2,"price":19,"paid":3}
{"match":"00000000-0000-0000-0000-000000000001","sequence":52,"round":4,"type":"BID_WON","bot":4,"job":2,"price":14,"paid":3}
{"match":"00000000-0000-0000-0000-000000000001","sequence":53,"round":4,"type":"BID_LOST","bot":3,"job":1,"price":3}
{"match":"00000000-0000-0000-0000-000000000001","sequence":54,"round":4,"type":"JOB_COMPLETED","bot":1,"job":2,"reward":25}
{"match":"00000000-0000-0000-0000-000000000001","sequence":55,"round":4,"type":"THINKING_FEE_CHARGED","bot":1,"fee":160}
{"match":"00000000-0000-0000-0000-000000000001","sequence":56,"round":4,"type":"THINKING_FEE_CHARGED","bot":2,"fee":80}
{"match":"00000000-0000-0000-0000-000000000001","sequence":57,"round":4,"type":"THINKING_FEE_CHARGED","bot":3,"fee":90}
{"match":"00000000-0000-0000-0000-000000000001","sequence":58,"round":4,"type":"THINKING_FEE_CHARGED","bot":4,"fee":421}
{"match":"00000000-0000-0000-0000-000000000001","sequence":59,"round":4,"type":"BOT_BANKRUPT","bot":4}
{"match":"00000000-0000-0000-0000-000000000001","sequence":60,"round":5,"type":"JOB_ARRIVED","job":3,"size":6,"deadline":13,"reward":120}
{"match":"00000000-0000-0000-0000-000000000001","sequence":61,"round":5,"type":"BID_SUBMITTED","bot":1,"job":3,"price":18}
{"match":"00000000-0000-0000-0000-000000000001","sequence":62,"round":5,"type":"BID_SUBMITTED","bot":1,"job":3,"price":18}
{"match":"00000000-0000-0000-0000-000000000001","sequence":63,"round":5,"type":"BID_SUBMITTED","bot":1,"job":3,"price":18}
{"match":"00000000-0000-0000-0000-000000000001","sequence":64,"round":5,"type":"BID_SUBMITTED","bot":1,"job":3,"price":18}
{"match":"00000000-0000-0000-0000-000000000001","sequence":65,"round":5,"type":"BID_SUBMITTED","bot":3,"job":1,"price":4}
{"match":"00000000-0000-0000-0000-000000000001","sequence":66,"round":5,"type":"CLEARING_PRICE_SET","price":4}
{"match":"00000000-0000-0000-0000-000000000001","sequence":67,"round":5,"type":"BID_WON","bot":1,"job":3,"price":18,"paid":4}
{"match":"00000000-0000-0000-0000-000000000001","sequence":68,"round":5,"type":"BID_WON","bot":1,"job":3,"price":18,"paid":4}
{"match":"00000000-0000-0000-0000-000000000001","sequence":69,"round":5,"type":"BID_WON","bot":1,"job":3,"price":18,"paid":4}
{"match":"00000000-0000-0000-0000-000000000001","sequence":70,"round":5,"type":"BID_WON","bot":1,"job":3,"price":18,"paid":4}
{"match":"00000000-0000-0000-0000-000000000001","sequence":71,"round":5,"type":"BID_LOST","bot":3,"job":1,"price":4}
{"match":"00000000-0000-0000-0000-000000000001","sequence":72,"round":5,"type":"THINKING_FEE_CHARGED","bot":1,"fee":278}
{"match":"00000000-0000-0000-0000-000000000001","sequence":73,"round":5,"type":"BOT_BANKRUPT","bot":1}
{"match":"00000000-0000-0000-0000-000000000001","sequence":74,"round":5,"type":"THINKING_FEE_CHARGED","bot":2,"fee":100}
{"match":"00000000-0000-0000-0000-000000000001","sequence":75,"round":5,"type":"THINKING_FEE_CHARGED","bot":3,"fee":110}
{"match":"00000000-0000-0000-0000-000000000001","sequence":76,"round":6,"type":"BID_SUBMITTED","bot":3,"job":1,"price":5}
{"match":"00000000-0000-0000-0000-000000000001","sequence":77,"round":6,"type":"CLEARING_PRICE_SET","price":1}
{"match":"00000000-0000-0000-0000-000000000001","sequence":78,"round":6,"type":"BID_WON","bot":3,"job":1,"price":5,"paid":1}
{"match":"00000000-0000-0000-0000-000000000001","sequence":79,"round":6,"type":"THINKING_FEE_CHARGED","bot":2,"fee":100}
{"match":"00000000-0000-0000-0000-000000000001","sequence":80,"round":6,"type":"JOB_COMPLETED","bot":3,"job":1,"reward":22}
{"match":"00000000-0000-0000-0000-000000000001","sequence":81,"round":6,"type":"THINKING_FEE_CHARGED","bot":3,"fee":110}
{"match":"00000000-0000-0000-0000-000000000001","sequence":82,"round":7,"type":"JOB_ARRIVED","job":4,"size":5,"deadline":18,"reward":35}
{"match":"00000000-0000-0000-0000-000000000001","sequence":83,"round":7,"type":"BID_SUBMITTED","bot":2,"job":1,"price":11}
{"match":"00000000-0000-0000-0000-000000000001","sequence":84,"round":7,"type":"BID_SUBMITTED","bot":2,"job":1,"price":11}
{"match":"00000000-0000-0000-0000-000000000001","sequence":85,"round":7,"type":"BID_SUBMITTED","bot":3,"job":2,"price":2}
{"match":"00000000-0000-0000-0000-000000000001","sequence":86,"round":7,"type":"CLEARING_PRICE_SET","price":1}
{"match":"00000000-0000-0000-0000-000000000001","sequence":87,"round":7,"type":"BID_WON","bot":2,"job":1,"price":11,"paid":1}
{"match":"00000000-0000-0000-0000-000000000001","sequence":88,"round":7,"type":"BID_WON","bot":2,"job":1,"price":11,"paid":1}
{"match":"00000000-0000-0000-0000-000000000001","sequence":89,"round":7,"type":"BID_WON","bot":3,"job":2,"price":2,"paid":1}
{"match":"00000000-0000-0000-0000-000000000001","sequence":90,"round":7,"type":"JOB_COMPLETED","bot":2,"job":1,"reward":22}
`;

const MATCH_ID = '00000000-0000-0000-0000-000000000001';

interface Line {
  readonly type: string;
  readonly bot?: number;
  readonly bots?: number;
  readonly startingCredits?: number;
  readonly reward?: number;
  readonly paid?: number;
  readonly fee?: number;
}

/** Adds up the log on its own, without the parser and the reducer. */
function totals(lines: readonly string[]) {
  const log = lines.map((line) => JSON.parse(line) as Line);
  const start = log[0];
  const seats = Array.from(
    { length: start?.bots ?? 0 },
    (_, index) => index + 1,
  );
  return seats.map((seat) => {
    const own = log.filter((line) => line.bot === seat);
    const change = own.reduce(
      (sum, line) =>
        sum +
        (line.type === 'JOB_COMPLETED' ? (line.reward ?? 0) : 0) -
        (line.paid ?? 0) -
        (line.fee ?? 0),
      0,
    );
    return {
      seat,
      credits: (start?.startingCredits ?? 0) + change,
      bankrupt: own.some((line) => line.type === 'BOT_BANKRUPT'),
    };
  });
}

function replay(lines: readonly string[]) {
  const events = lines.map((line) => parseEvent(line, MATCH_ID));
  expect(events).not.toContain(undefined);
  return (events as MatchEvent[]).reduce(applyEvent, emptyScene());
}

describe('the start of a house match', () => {
  const lines = HOUSE_MATCH.split('\n').filter((line) => line !== '');

  test('gives the credits and bankruptcies of its log', () => {
    const scene = replay(lines);
    const expected = totals(lines);

    expect(expected).toHaveLength(4);
    expect(scene.bots).toEqual(expected);
    expect(scene.bots.some((bot) => bot.bankrupt)).toBe(true);
  });

  test('leads and ranks as its log adds up', () => {
    const scene = replay(lines);
    const bots = totals(lines);
    const solvent = bots.filter((bot) => !bot.bankrupt);
    const most = Math.max(...solvent.map((bot) => bot.credits));

    expect(leaders(scene.bots)).toEqual(
      solvent.filter((bot) => bot.credits === most),
    );
    expect(standings(scene.bots).map((bot) => bot.credits)).toEqual(
      bots.map((bot) => bot.credits).toSorted((a, b) => b - a),
    );
  });

  test('settles every bid of a finished round', () => {
    const finished = replay(lines).rounds.slice(0, -1);
    const open = finished
      .flatMap((record) => record.bids)
      .filter((bid) => bid.outcome.kind === 'open');

    expect(finished.length).toBeGreaterThan(0);
    expect(open).toEqual([]);
  });
});

describe('the arena over the house match', () => {
  const lines = HOUSE_MATCH.split('\n').filter((line) => line !== '');
  const SAMPLES_PER_SECOND = 60;
  /** Long enough after the last round for every effect to end. */
  const TAIL_SECONDS = 3;

  const played = (scene: Scene) =>
    scene.rounds.slice(0, closedRoundCount(scene));

  const causeOf = ({
    kind,
    round,
    seat,
    bid,
  }: Omit<Effect, 'progress' | 'strength'>) =>
    [kind, round, seat, bid ?? '-'].join(' ');

  /** Every effect that the records of the rounds call for, written down on its own. */
  function causesIn(rounds: readonly RoundRecord[]): string[] {
    return rounds.flatMap(({ round, bids, fees, bankruptcies }) => [
      ...bids.flatMap(({ seat, outcome }, bid) => {
        const resolved = {
          won: ['dock', 'shockwave'],
          lost: ['shatter'],
          open: [],
        }[outcome.kind];
        return ['comet', ...resolved].map((kind) =>
          [kind, round, seat, bid].join(' '),
        );
      }),
      ...fees.map(({ seat }) => ['heat', round, seat, '-'].join(' ')),
      ...bankruptcies.map((seat) => ['implosion', round, seat, '-'].join(' ')),
    ]);
  }

  /** The causes of every effect seen at any sampled time of the playback. */
  function causesSeen(log: readonly string[]): string[] {
    const rounds = played(replay(log));
    const match = { rounds, startingCredits: 1000 };
    const seconds = rounds.length * ROUND_SECONDS + TAIL_SECONDS;
    const seen = new Set<string>();
    for (let sample = 0; sample <= seconds * SAMPLES_PER_SECOND; sample += 1) {
      const now = effectsAt(match, sample / SAMPLES_PER_SECOND, 'full');
      const causes = now.map(causeOf);
      expect(new Set(causes).size).toBe(causes.length);
      causes.forEach((cause) => seen.add(cause));
    }
    return [...seen].toSorted();
  }

  test('shows exactly one effect for each cause of its closed rounds', () => {
    const rounds = played(replay(lines));
    const expected = causesIn(rounds).toSorted();

    expect(new Set(expected.map((cause) => cause.split(' ')[0]))).toEqual(
      new Set(['comet', 'dock', 'shockwave', 'shatter', 'heat', 'implosion']),
    );
    expect(causesSeen(lines)).toEqual(expected);
  });

  test('shows nothing of the round that is still open', () => {
    const scene = replay(lines);
    const open = scene.rounds.at(-1);

    expect(open?.bids).not.toEqual([]);
    expect(
      causesSeen(lines).filter(
        (cause) => cause.split(' ')[1] === String(open?.round),
      ),
    ).toEqual([]);
  });

  /** The lines of round 4 that are removed, and the effects that go with them. */
  test.each<[string, readonly number[], readonly string[]]>([
    ['the fee of bot 2', [56], ['heat 4 2 -']],
    ['the bankruptcy of bot 4', [59], ['implosion 4 4 -']],
    ['the loss of bot 3', [53], ['shatter 4 3 1']],
    ['the first win of bot 4', [49], ['dock 4 4 2', 'shockwave 4 4 2']],
  ])('loses only its effects without %s', (_, removed, gone) => {
    const without = lines.filter((_, index) => !removed.includes(index + 1));
    const all = causesSeen(lines);

    expect(all).toEqual(expect.arrayContaining([...gone]));
    expect(causesSeen(without)).toEqual(
      all.filter((cause) => !gone.includes(cause)),
    );
  });

  test('loses the comet with its submitted bid', () => {
    // Lines 44 and 53 are the only bid of bot 3 in round 4 and its outcome.
    const without = lines.filter((_, index) => ![44, 53].includes(index + 1));

    const round4OfBot3 = (causes: readonly string[]) =>
      causes.filter((cause) => /^\w+ 4 3 /.test(cause));

    expect(round4OfBot3(causesSeen(lines))).toContain('comet 4 3 1');
    expect(
      round4OfBot3(causesSeen(without)).filter(
        (cause) => !cause.startsWith('heat'),
      ),
    ).toEqual([]);
  });
});
