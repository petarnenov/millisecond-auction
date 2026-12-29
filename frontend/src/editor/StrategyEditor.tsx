import { useEffect, useState } from 'react';
import { CodeEditor } from './CodeEditor';
import { PracticeForm } from './PracticeForm';
import { SaveForm } from './SaveForm';
import { SAMPLE_STRATEGY } from './sampleStrategy';
import { readDraft, writeDraft, type Draft } from './strategyDraft';
import { TournamentForm } from './TournamentForm';
import { useHouseBots } from './useHouseBots';
import { ValidationPanel } from './ValidationPanel';
import './editor.css';

interface StrategyEditorProps {
  readonly onStarted: (matchId: string) => void;
  readonly onEntered: (tournamentId: string) => void;
}

export function StrategyEditor({ onStarted, onEntered }: StrategyEditorProps) {
  const houseBots = useHouseBots();
  const [draft, setDraft] = useState<Draft>(
    () => readDraft() ?? { name: '', code: SAMPLE_STRATEGY },
  );

  useEffect(() => {
    writeDraft(draft);
  }, [draft]);

  const { name, code, saved } = draft;
  const playableVersionId =
    saved?.name === name && saved.code === code ? saved.versionId : undefined;
  const startProps = {
    houseBots,
    playableVersionId,
    savedVersionId: saved?.versionId,
    onVersionGone: (versionId: string) => {
      setDraft((before) => withoutVersion(before, versionId));
    },
  };

  return (
    <>
      <CodeEditor
        initialCode={code}
        onChange={(next) => {
          setDraft((before) => ({ ...before, code: next }));
        }}
      />
      <ValidationPanel code={code} />
      <SaveForm
        name={name}
        code={code}
        onNameChange={(next) => {
          setDraft((before) => ({ ...before, name: next }));
        }}
        savedVersionId={saved?.versionId}
        onSaved={(version) => {
          setDraft((before) => ({ ...before, saved: version }));
        }}
      />
      <PracticeForm {...startProps} onStarted={onStarted} />
      <TournamentForm {...startProps} onStarted={onEntered} />
    </>
  );
}

/** A version saved while the start was running is not the missing one, so it stays. */
function withoutVersion(draft: Draft, versionId: string): Draft {
  return draft.saved?.versionId === versionId
    ? { name: draft.name, code: draft.code }
    : draft;
}
