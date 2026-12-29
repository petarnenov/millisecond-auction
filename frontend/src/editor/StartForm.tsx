import { useEffect, useState, type SubmitEvent } from 'react';
import type { Reply } from '../api/http';
import type { NewMatch } from '../api/matchApi';
import { NO_THINKING_FEE, randomSeed } from '../opening/matchDefaults';
import { HouseBotPicker } from './HouseBotPicker';
import type { useHouseBots } from './useHouseBots';
import { useSingleRequest } from './useSingleRequest';

type Failure = 'invalid' | 'notFound' | 'unavailable';

/** What a saved version is started in with the chosen house bots. */
export interface Contest {
  readonly name: string;
  readonly intro: string;
  readonly button: string;
  /** Answers with the ID of what was started. */
  readonly start: (
    setup: NewMatch,
  ) => Promise<Reply<string, 'invalid' | 'notFound'>>;
  readonly unsavedText: string;
  readonly failureTexts: Readonly<Record<Failure, string>>;
  /** What names the seat of a chosen house bot, where it has a fixed one. */
  readonly seatLabel?: (position: number) => string;
}

export interface StartProps {
  readonly houseBots: ReturnType<typeof useHouseBots>;
  /** Nothing unless the shown name and code are exactly the saved ones. */
  readonly playableVersionId: string | undefined;
  /** The version that the draft holds as saved, also after a later edit. */
  readonly savedVersionId: string | undefined;
  readonly onVersionGone: (versionId: string) => void;
  readonly onStarted: (startedId: string) => void;
}

interface FailedStart {
  readonly failure: Failure;
  readonly versionId: string;
}

export function StartForm({
  contest,
  houseBots: { bots, reload },
  playableVersionId,
  savedVersionId,
  onVersionGone,
  onStarted,
}: StartProps & { readonly contest: Contest }) {
  const [excluded, setExcluded] = useState<ReadonlySet<string>>(new Set());
  const [seedText, setSeedText] = useState(() => String(randomSeed()));
  const [failed, setFailed] = useState<FailedStart>();
  const { running, run } = useSingleRequest();
  const [started, setStarted] = useStartedUntilRestored();

  const chosen =
    typeof bots === 'object'
      ? bots.filter((bot) => !excluded.has(bot.versionId))
      : [];
  const seed = toSeed(seedText);
  const missing = missingText(
    playableVersionId === undefined ? contest.unsavedText : undefined,
    chosen.length,
    seed,
  );

  function start(event: SubmitEvent) {
    event.preventDefault();
    if (playableVersionId === undefined || seed === undefined) return;
    setFailed(undefined);
    const setup = {
      strategyVersionIds: [
        playableVersionId,
        ...chosen.map((bot) => bot.versionId),
      ],
      seed,
      thinkingFee: NO_THINKING_FEE,
    };
    run(
      () => contest.start(setup),
      (reply) => {
        if (reply.kind === 'ok') {
          setStarted(true);
          onStarted(reply.value);
          return;
        }
        setFailed({ failure: reply.kind, versionId: playableVersionId });
        if (reply.kind === 'notFound') {
          onVersionGone(playableVersionId);
          reload();
        }
      },
    );
  }

  // Saving a new version answers the advice to save again.
  const answered =
    failed?.failure === 'notFound' &&
    savedVersionId !== undefined &&
    savedVersionId !== failed.versionId;

  return (
    <form className="panel" aria-label={contest.name} onSubmit={start}>
      <p>{contest.intro}</p>
      <HouseBotPicker
        bots={bots}
        chosen={chosen}
        seatLabel={contest.seatLabel}
        onToggle={(versionId) => {
          setExcluded((before) => toggled(before, versionId));
        }}
        onReload={reload}
      />
      <label>
        Seed
        <input
          type="text"
          value={seedText}
          onChange={(event) => {
            setSeedText(event.target.value);
          }}
        />
      </label>
      <button
        type="submit"
        disabled={running || started || missing !== undefined}
      >
        {contest.button}
      </button>
      {missing && <p className="hint">{missing}</p>}
      <p role="status">
        {failed && !answered && contest.failureTexts[failed.failure]}
      </p>
    </form>
  );
}

/** A page that comes back from the back/forward cache can start again. */
function useStartedUntilRestored() {
  const [started, setStarted] = useState(false);

  useEffect(() => {
    function restore(event: PageTransitionEvent) {
      if (event.persisted) setStarted(false);
    }
    window.addEventListener('pageshow', restore);
    return () => {
      window.removeEventListener('pageshow', restore);
    };
  }, []);

  return [started, setStarted] as const;
}

/** An empty field is no seed, although Number reads it as 0. */
function toSeed(text: string): number | undefined {
  const seed = Number(text);
  return text.trim() !== '' && Number.isSafeInteger(seed) ? seed : undefined;
}

function missingText(
  unsavedText: string | undefined,
  chosenBots: number,
  seed: number | undefined,
): string | undefined {
  if (unsavedText !== undefined) return unsavedText;
  if (chosenBots === 0) return 'Choose at least one house bot.';
  if (seed === undefined) return 'Enter a whole number as the seed.';
  return undefined;
}

function toggled(set: ReadonlySet<string>, value: string): ReadonlySet<string> {
  const next = new Set(set);
  if (!next.delete(value)) next.add(value);
  return next;
}
