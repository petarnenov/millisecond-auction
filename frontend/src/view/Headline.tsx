import type { FeedSnapshot } from '../feed/matchFeed';
import { leaders } from '../match/standings';
import type { Bot, Scene } from '../match/scene';
import { botName } from '../bot/BotMark';

const LOST = 'The connection was lost. Trying again.';

interface Props {
  readonly scene: Scene;
  readonly state: FeedSnapshot['state'];
}

export function Headline({ scene, state }: Props) {
  return (
    <section className="headline" aria-label="Summary">
      <p className="statement">{statement(scene, state)}</p>
      {scene.format && (
        <>
          <p>
            Round {scene.round} of {scene.format.rounds}, {scene.bots.length}{' '}
            bots
          </p>
          {state !== 'void' && (
            <p className="rule">
              The bot with the most credits after round {scene.format.rounds}{' '}
              wins.
            </p>
          )}
        </>
      )}
      {state === 'lost' && scene.format && <p className="notice">{LOST}</p>}
    </section>
  );
}

function statement(scene: Scene, state: FeedSnapshot['state']): string {
  switch (state) {
    case 'notFound':
      return 'There is no match at this address.';
    case 'unreadable':
      return 'The events of this match cannot be read.';
    case 'void':
      return 'This match has no result.';
    case 'lost':
      return scene.format ? progress(scene) : LOST;
    case 'complete':
      return scene.winners ? result(scene, scene.winners) : progress(scene);
    case 'connecting':
    case 'live':
      return progress(scene);
  }
}

function progress(scene: Scene): string {
  if (!scene.format) return 'Waiting for the first round of the match.';
  if (scene.winners) {
    return 'The last round was played. The result is not confirmed yet.';
  }
  const leading = leaders(scene.bots);
  const [first] = leading;
  if (!first) return 'Nobody is winning: every bot is bankrupt.';

  return leading.length === 1
    ? `${names(leading)} is winning with ${credits(first)}.`
    : `${names(leading)} share the lead with ${credits(first)}.`;
}

function result(scene: Scene, winners: readonly number[]): string {
  const winning = scene.bots.filter((bot) => winners.includes(bot.seat));
  const [first] = winning;
  if (!first) return 'Nobody won the match.';

  return winning.length === 1
    ? `${names(winning)} won with ${credits(first)}.`
    : `${names(winning)} share the win with ${credits(first)}.`;
}

function names(bots: readonly Bot[]): string {
  const all = bots.map((bot) => botName(bot.seat));
  const last = all.pop() ?? '';
  return all.length === 0 ? last : `${all.join(', ')} and ${last}`;
}

function credits(bot: Bot): string {
  return `${String(bot.credits)} ${bot.credits === 1 ? 'credit' : 'credits'}`;
}
