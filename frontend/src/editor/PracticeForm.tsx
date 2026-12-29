import { useEffect, useState, type SubmitEvent } from 'react';
import { startMatch } from '../api/matchApi';
import { NO_THINKING_FEE, randomSeed } from '../opening/matchDefaults';
import { HouseBotPicker } from './HouseBotPicker';
import { useHouseBots } from './useHouseBots';
import { useSingleRequest } from './useSingleRequest';

interface PracticeFormProps {
  /** Nothing unless the shown name and code are exactly the saved ones. */
  readonly playableVersionId: string | undefined;
  /** The version that the draft holds as saved, also after a later edit. */
  readonly savedVersionId: string | undefined;
  readonly onVersionGone: (versionId: string) => void;
  readonly onStarted: (matchId: string) => void;
}

type Failure = 'invalid' | 'notFound' | 'unavailable';

interface FailedStart {
  readonly failure: Failure;
  readonly versionId: string;
}

const FAILURE_TEXTS: Readonly<Record<Failure, string>> = {
  invalid: 'The match was not started. Check the seed and the chosen bots.',
  notFound: 'A chosen strategy no longer exists. Save the strategy again.',
  unavailable: 'It is not known whether the match was started. Try again.',
};

export function PracticeForm({
  playableVersionId,
  savedVersionId,
  onVersionGone,
  onStarted,
}: PracticeFormProps) {
  const { bots, reload } = useHouseBots();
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
  const missing = missingText(playableVersionId, chosen.length, seed);

  function start(event: SubmitEvent) {
    event.preventDefault();
    if (playableVersionId === undefined || seed === undefined) return;
    setFailed(undefined);
    const match = {
      strategyVersionIds: [
        playableVersionId,
        ...chosen.map((bot) => bot.versionId),
      ],
      seed,
      thinkingFee: NO_THINKING_FEE,
    };
    run(
      () => startMatch(match),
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
    <form className="panel" aria-label="Practice match" onSubmit={start}>
      <p>
        Your strategy plays as Bot 1. Practice matches have no thinking fee.
      </p>
      <HouseBotPicker
        bots={bots}
        chosen={chosen}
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
        Start practice match
      </button>
      {missing && <p className="hint">{missing}</p>}
      <p role="status">
        {failed && !answered && FAILURE_TEXTS[failed.failure]}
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
  playableVersionId: string | undefined,
  chosenBots: number,
  seed: number | undefined,
): string | undefined {
  if (playableVersionId === undefined) {
    return 'Save the strategy with this name and code to start a match.';
  }
  if (chosenBots === 0) return 'Choose at least one house bot.';
  if (seed === undefined) return 'Enter a whole number as the seed.';
  return undefined;
}

function toggled(set: ReadonlySet<string>, value: string): ReadonlySet<string> {
  const next = new Set(set);
  if (!next.delete(value)) next.add(value);
  return next;
}
